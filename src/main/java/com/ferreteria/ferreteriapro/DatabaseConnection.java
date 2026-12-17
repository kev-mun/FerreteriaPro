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
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement()) {

            // Crear tabla de productos
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS productos (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        codigo TEXT UNIQUE NOT NULL,
                        nombre TEXT NOT NULL,
                        precio_compra REAL DEFAULT 0,
                        precio_venta REAL NOT NULL,
                        stock INTEGER NOT NULL,
                        activo INTEGER DEFAULT 1,
                        proveedor_nombre TEXT
                    );
                    """);

            // Crear tabla de ventas
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS ventas (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        fecha TEXT NOT NULL,
                        producto_codigo TEXT NOT NULL,
                        producto_nombre TEXT,
                        cantidad INTEGER NOT NULL,
                        total REAL NOT NULL,
                        metodo_pago TEXT NOT NULL,
                        usuario_nombre TEXT,
                        FOREIGN KEY (producto_codigo) REFERENCES productos(codigo)
                    );
                    """);

            // Crear tabla de entradas_inventario
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS entradas_inventario (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        producto_codigo TEXT NOT NULL,
                        cantidad INTEGER NOT NULL,
                        costo_unitario REAL NOT NULL,
                        fecha TEXT NOT NULL,
                        proveedor TEXT,
                        usuario_nombre TEXT,
                        FOREIGN KEY (producto_codigo) REFERENCES productos(codigo)
                    );
                    """);

            // Crear tabla de historico_compras
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS historico_compras (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        producto_codigo TEXT NOT NULL,
                        cantidad INTEGER NOT NULL,
                        costo_unitario REAL NOT NULL,
                        fecha TEXT NOT NULL,
                        proveedor TEXT,
                        usuario_nombre TEXT,
                        fecha_archivo TEXT DEFAULT CURRENT_TIMESTAMP
                    );
                    """);

            // Crear tabla de histórico de ventas
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS historico_ventas (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        fecha TEXT,
                        producto_codigo TEXT,
                        producto_nombre TEXT,
                        cantidad INTEGER,
                        total REAL,
                        metodo_pago TEXT,
                        costo_unitario REAL,
                        usuario_nombre TEXT
                    );
                    """);

            // Crear tabla de proveedores
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS proveedores (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        nombre TEXT UNIQUE NOT NULL
                    );
                    """);
            stmt.execute(
                    "INSERT OR IGNORE INTO proveedores (nombre) VALUES ('Genérico'), ('Aceros S.A.'), ('FerreExpress'), ('Herramientas Pro');");

            // Crear tabla de usuarios
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS usuarios (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        usuario TEXT UNIQUE NOT NULL,
                        password_hash TEXT NOT NULL,
                        nombre TEXT NOT NULL,
                        rol TEXT NOT NULL,
                        debe_cambiar_password INTEGER DEFAULT 0
                    );
                    """);

            // Crear tabla de clientes
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clientes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        documento TEXT UNIQUE,
                        nombre TEXT NOT NULL,
                        telefono TEXT,
                        saldo_pendiente REAL DEFAULT 0
                    );
                    """);

            // Crear tabla de abonos_credito
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS abonos_credito (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        cliente_id INTEGER NOT NULL,
                        monto REAL NOT NULL,
                        fecha TEXT NOT NULL,
                        metodo_pago TEXT NOT NULL,
                        usuario_nombre TEXT,
                        FOREIGN KEY (cliente_id) REFERENCES clientes(id)
                    );
                    """);

            // Migración idempotente para cambio obligatorio de contraseña
            try {
                stmt.execute("ALTER TABLE usuarios ADD COLUMN debe_cambiar_password INTEGER DEFAULT 0;");
            } catch (SQLException e) {
            }

            // Sembrar usuarios iniciales solo si no existen (no sobrescribir contraseñas cambiadas)
            String adminHash = "240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9";
            stmt.executeUpdate("INSERT OR IGNORE INTO usuarios (id, usuario, password_hash, nombre, rol, debe_cambiar_password) " +
                    "VALUES (1, 'admin', '" + adminHash + "', 'Administrador', 'Administrador', 1);");

            String vendedorHash = "56976bf24998ca63e35fe4f1e2469b5751d1856003e8d16fef0aafef496ed044";
            stmt.executeUpdate("INSERT OR IGNORE INTO usuarios (id, usuario, password_hash, nombre, rol, debe_cambiar_password) " +
                    "VALUES (2, 'vendedor', '" + vendedorHash + "', 'Vendedor Test', 'Vendedor', 1);");

            // Migraciones adicionales
            try {
                stmt.execute("ALTER TABLE productos ADD COLUMN precio_compra REAL DEFAULT 0;");
            } catch (SQLException e) {
            }

            try {
                stmt.execute("ALTER TABLE productos ADD COLUMN activo INTEGER DEFAULT 1;");
            } catch (SQLException e) {
            }

            try {
                stmt.execute("ALTER TABLE ventas ADD COLUMN producto_nombre TEXT;");
            } catch (SQLException e) {
            }

            try {
                stmt.execute("ALTER TABLE productos ADD COLUMN proveedor_nombre TEXT;");
            } catch (SQLException e) {
            }

            try {
                stmt.execute("ALTER TABLE entradas_inventario ADD COLUMN proveedor TEXT;");
            } catch (SQLException e) {
            }

            // Columnas de Auditoría
            try {
                stmt.execute("ALTER TABLE ventas ADD COLUMN usuario_nombre TEXT;");
            } catch (SQLException e) {
            }
            try {
                stmt.execute("ALTER TABLE entradas_inventario ADD COLUMN usuario_nombre TEXT;");
            } catch (SQLException e) {
            }
            try {
                stmt.execute("ALTER TABLE historico_compras ADD COLUMN usuario_nombre TEXT;");
            } catch (SQLException e) {
            }
            try {
                stmt.execute("ALTER TABLE historico_ventas ADD COLUMN usuario_nombre TEXT;");
            } catch (SQLException e) {
            }

            // Migraciones de Cartera (Créditos)
            try {
                stmt.execute("ALTER TABLE ventas ADD COLUMN cliente_id INTEGER;");
            } catch (SQLException e) {
            }
            try {
                stmt.execute("ALTER TABLE ventas ADD COLUMN cliente_nombre TEXT;");
            } catch (SQLException e) {
            }
            try {
                stmt.execute("ALTER TABLE historico_ventas ADD COLUMN cliente_id INTEGER;");
            } catch (SQLException e) {
            }
            try {
                stmt.execute("ALTER TABLE historico_ventas ADD COLUMN cliente_nombre TEXT;");
            } catch (SQLException e) {
            }

            stmt.execute("PRAGMA journal_mode = WAL;");
            stmt.execute("PRAGMA synchronous = NORMAL;");

            // Crear tabla de consumos internos (salidas por uso propio, muestras, daños)
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS consumos_internos (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        producto_codigo TEXT NOT NULL,
                        cantidad INTEGER NOT NULL,
                        motivo TEXT NOT NULL,
                        usuario_id TEXT,
                        fecha DATETIME DEFAULT CURRENT_TIMESTAMP
                    );
                    """);

            log.info("Base de datos configurada correctamente en {}", getDatabasePath());

        } catch (SQLException e) {
            log.error("Error al configurar la base de datos", e);
        }
    }
}
