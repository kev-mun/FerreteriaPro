package com.ferreteria.ferreteriapro;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MigradorTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        System.setProperty("ferreteria.app.dir", tempDir.toString());
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("ferreteria.app.dir");
    }

    @Test
    void bdVaciaCreaEsquemaCompletoYRegistraMigraciones() throws Exception {
        DatabaseConnection.inicializarBaseDeDatos();

        Set<String> tablasEsperadas = Set.of(
                "productos",
                "ventas",
                "entradas_inventario",
                "historico_compras",
                "historico_ventas",
                "proveedores",
                "usuarios",
                "clientes",
                "abonos_credito",
                "cierres_caja",
                "consumos_internos",
                "notificaciones",
                "schema_version"
        );

        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            Set<String> tablasActuales = new HashSet<>();
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")) {
                while (rs.next()) {
                    tablasActuales.add(rs.getString("name"));
                }
            }
            for (String esperada : tablasEsperadas) {
                assertTrue(tablasActuales.contains(esperada), "Falta tabla esperada: " + esperada);
            }

            List<Integer> versiones = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery("SELECT version FROM schema_version ORDER BY version")) {
                while (rs.next()) {
                    versiones.add(rs.getInt("version"));
                }
            }
            assertEquals(List.of(1, 2), versiones);

            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM usuarios")) {
                assertTrue(rs.next());
                assertTrue(rs.getInt(1) >= 2, "Deben crearse usuarios iniciales");
            }
        }

        // Segunda ejecución es idempotente
        List<Integer> aplicadasEnSegunda = new Migrador().migrar();
        assertTrue(aplicadasEnSegunda.isEmpty(), "No debe reaplicar migraciones ya registradas");
    }

    @Test
    void bdAntiguaSinColumnasAlterMigraSinPerderDatosYCreaRespaldo() throws Exception {
        // Crear BD antigua a mano sin schema_version, sin notificaciones/consumos_internos y sin columnas de ALTER TABLE
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE productos (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        codigo TEXT UNIQUE NOT NULL,
                        nombre TEXT NOT NULL,
                        precio_venta REAL NOT NULL,
                        stock INTEGER NOT NULL
                    )""");
            stmt.execute("""
                    CREATE TABLE ventas (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        fecha TEXT,
                        producto_codigo TEXT,
                        cantidad INTEGER,
                        total REAL,
                        metodo_pago TEXT
                    )""");
            stmt.execute("""
                    CREATE TABLE usuarios (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        usuario TEXT UNIQUE NOT NULL,
                        password_hash TEXT NOT NULL,
                        nombre TEXT NOT NULL,
                        rol TEXT NOT NULL
                    )""");
            stmt.execute("""
                    CREATE TABLE cierres_caja (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        fecha TEXT,
                        total_ventas REAL,
                        total_costos REAL,
                        ganancia REAL,
                        efectivo REAL,
                        transferencia REAL
                    )""");
            stmt.execute("""
                    CREATE TABLE entradas_inventario (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        producto_codigo TEXT NOT NULL,
                        cantidad INTEGER NOT NULL,
                        costo_unitario REAL NOT NULL,
                        fecha TEXT NOT NULL
                    )""");
            stmt.execute("""
                    CREATE TABLE historico_compras (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        producto_codigo TEXT NOT NULL,
                        cantidad INTEGER NOT NULL,
                        costo_unitario REAL NOT NULL,
                        fecha TEXT NOT NULL,
                        proveedor TEXT,
                        fecha_archivo TEXT DEFAULT CURRENT_TIMESTAMP
                    )""");
            stmt.execute("""
                    CREATE TABLE historico_ventas (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        fecha TEXT,
                        producto_codigo TEXT,
                        producto_nombre TEXT,
                        cantidad INTEGER,
                        total REAL,
                        metodo_pago TEXT,
                        costo_unitario REAL
                    )""");

            stmt.execute("INSERT INTO productos (codigo, nombre, precio_venta, stock) VALUES ('ART-001', 'Martillo Antiguo', 15000, 12)");
            stmt.execute("INSERT INTO ventas (fecha, producto_codigo, cantidad, total, metodo_pago) VALUES ('2025-01-10 10:00:00', 'ART-001', 2, 30000, 'Efectivo')");
            stmt.execute("INSERT INTO usuarios (usuario, password_hash, nombre, rol) VALUES ('operario', 'hash_antiguo', 'Operario Uno', 'VENDEDOR')");
            stmt.execute("INSERT INTO cierres_caja (fecha, total_ventas, total_costos, ganancia, efectivo, transferencia) VALUES ('2025-01-09', 30000, 20000, 10000, 30000, 0)");
        }

        // Ejecutar inicialización / migración
        DatabaseConnection.inicializarBaseDeDatos();

        // Verificar respaldo pre-migración
        File[] respaldos = AppPaths.getPreMigracionBackupsDir()
                .listFiles((dir, name) -> name.startsWith("pre_migracion_") && name.endsWith(".db"));
        assertNotNull(respaldos);
        assertEquals(1, respaldos.length, "Debe existir exactamente un respaldo previo a la migración");
        assertTrue(respaldos[0].length() > 0);

        // Verificar preservación de datos y presencia de nuevas columnas/tablas
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT nombre, precio_venta, stock, activo, precio_compra, proveedor_nombre FROM productos WHERE codigo = 'ART-001'")) {
                assertTrue(rs.next());
                assertEquals("Martillo Antiguo", rs.getString("nombre"));
                assertEquals(15000.0, rs.getDouble("precio_venta"));
                assertEquals(12, rs.getInt("stock"));
                assertEquals(1, rs.getInt("activo"));
            }

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT estado, costo_unitario, cliente_id, cliente_nombre, usuario_nombre FROM ventas")) {
                assertTrue(rs.next());
                assertEquals("ACTIVA", rs.getString("estado"));
            }

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT debe_cambiar_password FROM usuarios WHERE usuario = 'operario'")) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt("debe_cambiar_password"));
            }

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT estado, base_inicial, base_siguiente, fecha_cierre FROM cierres_caja")) {
                assertTrue(rs.next());
                assertEquals("CERRADO", rs.getString("estado"));
            }

            assertTrue(columnaExiste(conn, "entradas_inventario", "usuario_nombre"));
            assertTrue(columnaExiste(conn, "historico_compras", "usuario_nombre"));
            assertTrue(columnaExiste(conn, "historico_ventas", "cliente_nombre"));
            assertTrue(tablaExiste(conn, "notificaciones"));
            assertTrue(tablaExiste(conn, "consumos_internos"));

            List<Integer> versiones = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery("SELECT version FROM schema_version ORDER BY version")) {
                while (rs.next()) {
                    versiones.add(rs.getInt("version"));
                }
            }
            assertEquals(List.of(1, 2), versiones);
        }
    }

    @Test
    void migracionFallidaHaceRollbackYConservaRespaldoPrevio() throws Exception {
        DatabaseConnection.inicializarBaseDeDatos();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO productos (codigo, nombre, precio_venta, stock, activo) VALUES (?, ?, ?, ?, 1)")) {
            ps.setString(1, "ART-999");
            ps.setString(2, "Producto Previo");
            ps.setDouble(3, 5000);
            ps.setInt(4, 7);
            ps.executeUpdate();
        }

        List<Migrador.MigracionScript> scripts = new ArrayList<>(Migrador.cargarScriptsDesdeRecursos());
        scripts.add(new Migrador.MigracionScript(
                3,
                "V003__fallida.sql",
                "migracion fallida de prueba",
                """
                CREATE TABLE tabla_parcial (id INTEGER PRIMARY KEY, nota TEXT);
                INSERT INTO productos (codigo, nombre, precio_venta, stock, activo) VALUES ('ART-ERR', 'No Debe Quedar', 100, 1, 1);
                ESTO NO ES SQL VALIDO PARA PROVOCAR FALLO;
                """
        ));

        Migrador migrador = new Migrador(scripts);
        assertThrows(SQLException.class, migrador::migrar);

        // Respaldo previo creado antes de intentar V003
        File[] respaldos = AppPaths.getPreMigracionBackupsDir()
                .listFiles((dir, name) -> name.startsWith("pre_migracion_") && name.endsWith(".db"));
        assertNotNull(respaldos);
        assertTrue(respaldos.length >= 1, "Debe existir respaldo pre-migración antes de aplicar V003");

        // Rollback completo: sin tabla_parcial, sin ART-ERR, sin versión 3
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            assertFalse(tablaExiste(conn, "tabla_parcial"), "No debe quedar tabla parcial tras rollback");

            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM productos WHERE codigo = 'ART-ERR'")) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1), "No debe quedar inserción parcial tras rollback");
            }

            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM productos WHERE codigo = 'ART-999'")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1), "El producto previo debe seguir intacto");
            }

            try (ResultSet rs = stmt.executeQuery("SELECT MAX(version) FROM schema_version")) {
                assertTrue(rs.next());
                assertEquals(2, rs.getInt(1), "La versión máxima debe seguir en 2");
            }
        }
    }

    private boolean tablaExiste(Connection conn, String tabla) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name = ?")) {
            ps.setString(1, tabla);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean columnaExiste(Connection conn, String tabla, String columna) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(" + tabla + ")")) {
            while (rs.next()) {
                if (columna.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
            return false;
        }
    }
}
