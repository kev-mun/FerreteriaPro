package com.ferreteria.ferreteriapro;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DatabaseConnection {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConnection.class);

    public static String getDatabasePath() {
        String override = System.getProperty("ferreteria.db.path");
        if (override != null && !override.isBlank()) {
            File f = new File(override);
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            return f.getAbsolutePath();
        }
        return AppPaths.getDatabaseFile().getAbsolutePath();
    }

    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + getDatabasePath());
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA busy_timeout = 5000;");
            stmt.execute("PRAGMA foreign_keys = ON;");
            return conn;
        } catch (SQLException e) {
            if (conn != null)
                conn.close();
            throw e;
        }
    }

    public static void inicializarBaseDeDatos() {
        try {
            new Migrador().migrar();
        } catch (SQLException e) {
            log.error("Error crítico al ejecutar migraciones de base de datos", e);
            throw new IllegalStateException("No se pudo migrar la base de datos: " + e.getMessage(), e);
        }

        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement()) {

            stmt.execute("PRAGMA journal_mode = WAL;");
            stmt.execute("PRAGMA synchronous = NORMAL;");

            stmt.execute(
                    "INSERT OR IGNORE INTO proveedores (nombre) VALUES ('Genérico'), ('Aceros S.A.'), ('FerreExpress'), ('Herramientas Pro');");

            // Sembrar usuarios iniciales solo si no existen (no sobrescribir contraseñas cambiadas)
            String adminHash = "240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9";
            stmt.executeUpdate("INSERT OR IGNORE INTO usuarios (id, usuario, password_hash, nombre, rol, debe_cambiar_password) " +
                    "VALUES (1, 'admin', '" + adminHash + "', 'Administrador', 'Administrador', 1);");

            String vendedorHash = "56976bf24998ca63e35fe4f1e2469b5751d1856003e8d16fef0aafef496ed044";
            stmt.executeUpdate("INSERT OR IGNORE INTO usuarios (id, usuario, password_hash, nombre, rol, debe_cambiar_password) " +
                    "VALUES (2, 'vendedor', '" + vendedorHash + "', 'Vendedor Test', 'Vendedor', 1);");

            log.info("Base de datos configurada correctamente en {}", getDatabasePath());

        } catch (SQLException e) {
            log.error("Error al configurar la base de datos", e);
        }
    }
}
