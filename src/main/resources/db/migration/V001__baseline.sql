-- V001: Esquema completo baseline (12 tablas)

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

CREATE TABLE IF NOT EXISTS ventas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    fecha TEXT NOT NULL,
    producto_codigo TEXT NOT NULL,
    producto_nombre TEXT,
    cantidad INTEGER NOT NULL,
    total REAL NOT NULL,
    metodo_pago TEXT NOT NULL,
    costo_unitario REAL DEFAULT 0,
    usuario_nombre TEXT,
    estado TEXT DEFAULT 'ACTIVA',
    cliente_id INTEGER,
    cliente_nombre TEXT,
    FOREIGN KEY (producto_codigo) REFERENCES productos(codigo)
);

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

CREATE TABLE IF NOT EXISTS historico_ventas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    fecha TEXT,
    producto_codigo TEXT,
    producto_nombre TEXT,
    cantidad INTEGER,
    total REAL,
    metodo_pago TEXT,
    costo_unitario REAL,
    usuario_nombre TEXT,
    estado TEXT DEFAULT 'ACTIVA',
    cliente_id INTEGER,
    cliente_nombre TEXT
);

CREATE TABLE IF NOT EXISTS proveedores (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT UNIQUE NOT NULL
);

CREATE TABLE IF NOT EXISTS usuarios (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    usuario TEXT UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    nombre TEXT NOT NULL,
    rol TEXT NOT NULL,
    debe_cambiar_password INTEGER DEFAULT 0
);

CREATE TABLE IF NOT EXISTS clientes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    documento TEXT UNIQUE,
    nombre TEXT NOT NULL,
    telefono TEXT,
    saldo_pendiente REAL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS abonos_credito (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    cliente_id INTEGER NOT NULL,
    monto REAL NOT NULL,
    fecha TEXT NOT NULL,
    metodo_pago TEXT NOT NULL,
    usuario_nombre TEXT,
    FOREIGN KEY (cliente_id) REFERENCES clientes(id)
);

CREATE TABLE IF NOT EXISTS cierres_caja (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    fecha TEXT,
    total_ventas REAL,
    total_costos REAL,
    ganancia REAL,
    efectivo REAL,
    transferencia REAL,
    estado TEXT DEFAULT 'CERRADO',
    base_inicial REAL DEFAULT 0,
    base_siguiente REAL DEFAULT 0,
    fecha_cierre TEXT
);

CREATE TABLE IF NOT EXISTS consumos_internos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    producto_codigo TEXT NOT NULL,
    cantidad INTEGER NOT NULL,
    motivo TEXT NOT NULL,
    usuario_id TEXT,
    fecha DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notificaciones (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    mensaje TEXT,
    fecha DATETIME DEFAULT CURRENT_TIMESTAMP
);
