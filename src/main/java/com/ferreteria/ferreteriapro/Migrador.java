package com.ferreteria.ferreteriapro;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Migrador propio de esquema SQLite basado en {@code schema_version} y scripts SQL
 * numerados en {@code /db/migration/} ({@code V001__baseline.sql}, {@code V002__...}).
 *
 * <p>Se implementa un migrador propio en lugar de Flyway porque el proyecto utiliza
 * {@code module-info.java} (JPMS) y las dependencias no modulares automáticas generan
 * conflictos de empaquetado y reflexión en tiempo de ejecución.</p>
 */
public class Migrador {

    private static final Logger log = LoggerFactory.getLogger(Migrador.class);
    private static final String MIGRATION_BASE_PATH = "/db/migration/";
    private static final String MIGRATIONS_INDEX = MIGRATION_BASE_PATH + "migrations.txt";
    private static final Pattern SCRIPT_NAME_PATTERN = Pattern.compile("^V(\\d+)__(.+)\\.sql$");
    private static final Pattern IF_COL_MISSING_PATTERN = Pattern.compile("^--\\s*@if_column_missing\\s+(\\S+)\\s+(\\S+)\\s*$");
    private static final DateTimeFormatter BACKUP_TS = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS");

    public static class MigracionScript {
        private final int version;
        private final String script;
        private final String descripcion;
        private final String sql;

        public MigracionScript(int version, String script, String descripcion, String sql) {
            this.version = version;
            this.script = script;
            this.descripcion = descripcion;
            this.sql = sql;
        }

        public int getVersion() { return version; }
        public String getScript() { return script; }
        public String getDescripcion() { return descripcion; }
        public String getSql() { return sql; }
    }

    private final List<MigracionScript> scripts;

    public Migrador() {
        this(cargarScriptsDesdeRecursos());
    }

    public Migrador(List<MigracionScript> scripts) {
        this.scripts = new ArrayList<>(scripts);
        this.scripts.sort(Comparator.comparingInt(MigracionScript::getVersion));
    }

    public static List<MigracionScript> cargarScriptsDesdeRecursos() {
        List<MigracionScript> lista = new ArrayList<>();
        try (InputStream is = Migrador.class.getResourceAsStream(MIGRATIONS_INDEX)) {
            if (is == null) {
                throw new IllegalStateException("No se encontró el índice de migraciones: " + MIGRATIONS_INDEX);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }
                    Matcher m = SCRIPT_NAME_PATTERN.matcher(trimmed);
                    if (!m.matches()) {
                        throw new IllegalStateException("Nombre de script de migración inválido: " + trimmed);
                    }
                    int version = Integer.parseInt(m.group(1));
                    String desc = m.group(2).replace('_', ' ');
                    String sql = leerRecursoTexto(MIGRATION_BASE_PATH + trimmed);
                    lista.add(new MigracionScript(version, trimmed, desc, sql));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Error al cargar scripts de migración", e);
        }
        lista.sort(Comparator.comparingInt(MigracionScript::getVersion));
        return lista;
    }

    private static String leerRecursoTexto(String path) throws IOException {
        try (InputStream is = Migrador.class.getResourceAsStream(path)) {
            if (is == null) {
                throw new IOException("Recurso SQL no encontrado: " + path);
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Ejecuta el proceso completo de detección de baseline y aplicación de migraciones pendientes.
     * Si la base ya tiene datos y existen migraciones por aplicar (o baseline inicial), genera primero
     * un respaldo en {@code %APPDATA%/FerreteriaPro/backups/pre-migracion/}.
     *
     * @return lista de versiones recién registradas en {@code schema_version}
     */
    public List<Integer> migrar() throws SQLException {
        List<Integer> aplicadasAhora = new ArrayList<>();
        File respaldoPrevio = null;

        try (Connection conn = DatabaseConnection.getConnection()) {
            boolean tieneSchemaVersion = tablaExiste(conn, "schema_version");
            boolean tieneProductos = tablaExiste(conn, "productos");
            boolean conDatos = bdTieneDatos(conn);

            // Determinar si se necesita baseline (BD existente sin schema_version)
            boolean esBaselineExistente = !tieneSchemaVersion && tieneProductos;

            int versionActual = tieneSchemaVersion ? obtenerMaxVersion(conn) : 0;
            if (esBaselineExistente) {
                versionActual = Math.max(versionActual, 1);
            }

            List<MigracionScript> pendientes = new ArrayList<>();
            for (MigracionScript s : scripts) {
                if (s.getVersion() > versionActual) {
                    pendientes.add(s);
                }
            }

            if (conDatos && (esBaselineExistente || !pendientes.isEmpty())) {
                respaldoPrevio = crearRespaldoPreMigracion(conn);
            }

            if (esBaselineExistente) {
                conn.setAutoCommit(false);
                try {
                    crearTablaSchemaVersion(conn);
                    MigracionScript v1 = scripts.stream()
                            .filter(s -> s.getVersion() == 1)
                            .findFirst()
                            .orElse(new MigracionScript(1, "V001__baseline.sql", "baseline", ""));
                    registrarVersion(conn, v1);
                    conn.commit();
                    aplicadasAhora.add(1);
                    log.info("BD existente detectada sin schema_version; marcada como V001 sin reejecutar script.");
                } catch (SQLException e) {
                    conn.rollback();
                    log.error("Error al registrar baseline V001", e);
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            } else if (!tieneSchemaVersion) {
                crearTablaSchemaVersion(conn);
            }

            for (MigracionScript script : pendientes) {
                aplicarMigracion(conn, script);
                aplicadasAhora.add(script.getVersion());
            }

            if (respaldoPrevio != null && aplicadasAhora.isEmpty()) {
                log.info("Respaldo pre-migración disponible en {}", respaldoPrevio.getAbsolutePath());
            }
        }
        return aplicadasAhora;
    }

    private File crearRespaldoPreMigracion(Connection conn) throws SQLException {
        File carpeta = AppPaths.getPreMigracionBackupsDir();
        String nombre = "pre_migracion_" + LocalDateTime.now().format(BACKUP_TS) + ".db";
        File destino = new File(carpeta, nombre);
        if (destino.exists()) {
            destino.delete();
        }
        String rutaEscapada = destino.getAbsolutePath().replace("'", "''");
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("VACUUM INTO '" + rutaEscapada + "';");
        }
        log.info("Respaldo pre-migración creado en {}", destino.getAbsolutePath());
        return destino;
    }

    private void crearTablaSchemaVersion(Connection conn) throws SQLException {
        String sql = """
                CREATE TABLE IF NOT EXISTS schema_version (
                    version INTEGER PRIMARY KEY,
                    script TEXT NOT NULL,
                    descripcion TEXT,
                    fecha_aplicacion TEXT NOT NULL
                );
                """;
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        }
    }

    private void aplicarMigracion(Connection conn, MigracionScript script) throws SQLException {
        conn.setAutoCommit(false);
        try {
            ejecutarScriptSql(conn, script.getSql());
            registrarVersion(conn, script);
            conn.commit();
            log.info("Migración aplicada: {} ({})", script.getScript(), script.getDescripcion());
        } catch (SQLException e) {
            log.error("Fallo aplicando migración {} — ejecutando rollback", script.getScript(), e);
            try {
                conn.rollback();
            } catch (SQLException rollbackEx) {
                log.error("Error durante rollback de migración {}", script.getScript(), rollbackEx);
            }
            throw e;
        } finally {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }
    }

    private void ejecutarScriptSql(Connection conn, String sqlText) throws SQLException {
        String[] lines = sqlText.replace("\r\n", "\n").split("\n");
        StringBuilder currentStmt = new StringBuilder();
        String guardTabla = null;
        String guardColumna = null;

        for (String line : lines) {
            String trimmed = line.trim();
            Matcher guardMatcher = IF_COL_MISSING_PATTERN.matcher(trimmed);
            if (guardMatcher.matches()) {
                guardTabla = guardMatcher.group(1);
                guardColumna = guardMatcher.group(2);
                continue;
            }
            if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                continue;
            }

            currentStmt.append(line).append('\n');
            if (trimmed.endsWith(";")) {
                String sql = currentStmt.toString().trim();
                currentStmt.setLength(0);

                boolean ejecutar = true;
                if (guardTabla != null && guardColumna != null) {
                    ejecutar = !columnaExiste(conn, guardTabla, guardColumna);
                    guardTabla = null;
                    guardColumna = null;
                }

                if (ejecutar) {
                    try (Statement stmt = conn.createStatement()) {
                        stmt.execute(sql);
                    }
                }
            }
        }

        String restante = currentStmt.toString().trim();
        if (!restante.isEmpty()) {
            boolean ejecutar = (guardTabla == null || guardColumna == null)
                    || !columnaExiste(conn, guardTabla, guardColumna);
            if (ejecutar) {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute(restante);
                }
            }
        }
    }

    private void registrarVersion(Connection conn, MigracionScript script) throws SQLException {
        String sql = "INSERT INTO schema_version (version, script, descripcion, fecha_aplicacion) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, script.getVersion());
            ps.setString(2, script.getScript());
            ps.setString(3, script.getDescripcion());
            ps.setString(4, LocalDateTime.now().toString());
            ps.executeUpdate();
        }
    }

    private int obtenerMaxVersion(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private boolean tablaExiste(Connection conn, String tabla) throws SQLException {
        String sql = "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tabla);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean columnaExiste(Connection conn, String tabla, String columna) throws SQLException {
        if (!tablaExiste(conn, tabla)) {
            return false;
        }
        String safeTable = tabla.replace("\"", "\"\"");
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(\"" + safeTable + "\")")) {
            while (rs.next()) {
                if (columna.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean bdTieneDatos(Connection conn) throws SQLException {
        List<String> tablas = new ArrayList<>();
        String sql = "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT IN ('schema_version', 'sqlite_sequence')";
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                tablas.add(rs.getString("name"));
            }
        }
        for (String tabla : tablas) {
            String safeTable = tabla.replace("\"", "\"\"");
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT 1 FROM \"" + safeTable + "\" LIMIT 1")) {
                if (rs.next()) {
                    return true;
                }
            }
        }
        return false;
    }
}
