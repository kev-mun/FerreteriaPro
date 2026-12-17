-- V002: Asegura tablas auxiliares y columnas historicas en bases de datos antiguas (reemplaza los ALTER TABLE en try/catch)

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

-- @if_column_missing usuarios debe_cambiar_password
ALTER TABLE usuarios ADD COLUMN debe_cambiar_password INTEGER DEFAULT 0;

-- @if_column_missing productos precio_compra
ALTER TABLE productos ADD COLUMN precio_compra REAL DEFAULT 0;

-- @if_column_missing productos activo
ALTER TABLE productos ADD COLUMN activo INTEGER DEFAULT 1;

-- @if_column_missing productos proveedor_nombre
ALTER TABLE productos ADD COLUMN proveedor_nombre TEXT;

-- @if_column_missing ventas producto_nombre
ALTER TABLE ventas ADD COLUMN producto_nombre TEXT;

-- @if_column_missing ventas usuario_nombre
ALTER TABLE ventas ADD COLUMN usuario_nombre TEXT;

-- @if_column_missing ventas cliente_id
ALTER TABLE ventas ADD COLUMN cliente_id INTEGER;

-- @if_column_missing ventas cliente_nombre
ALTER TABLE ventas ADD COLUMN cliente_nombre TEXT;

-- @if_column_missing ventas costo_unitario
ALTER TABLE ventas ADD COLUMN costo_unitario REAL DEFAULT 0;

-- @if_column_missing ventas estado
ALTER TABLE ventas ADD COLUMN estado TEXT DEFAULT 'ACTIVA';

-- @if_column_missing entradas_inventario proveedor
ALTER TABLE entradas_inventario ADD COLUMN proveedor TEXT;

-- @if_column_missing entradas_inventario usuario_nombre
ALTER TABLE entradas_inventario ADD COLUMN usuario_nombre TEXT;

-- @if_column_missing historico_compras usuario_nombre
ALTER TABLE historico_compras ADD COLUMN usuario_nombre TEXT;

-- @if_column_missing historico_ventas usuario_nombre
ALTER TABLE historico_ventas ADD COLUMN usuario_nombre TEXT;

-- @if_column_missing historico_ventas estado
ALTER TABLE historico_ventas ADD COLUMN estado TEXT DEFAULT 'ACTIVA';

-- @if_column_missing historico_ventas cliente_id
ALTER TABLE historico_ventas ADD COLUMN cliente_id INTEGER;

-- @if_column_missing historico_ventas cliente_nombre
ALTER TABLE historico_ventas ADD COLUMN cliente_nombre TEXT;

-- @if_column_missing cierres_caja estado
ALTER TABLE cierres_caja ADD COLUMN estado TEXT DEFAULT 'CERRADO';

-- @if_column_missing cierres_caja base_inicial
ALTER TABLE cierres_caja ADD COLUMN base_inicial REAL DEFAULT 0;

-- @if_column_missing cierres_caja base_siguiente
ALTER TABLE cierres_caja ADD COLUMN base_siguiente REAL DEFAULT 0;

-- @if_column_missing cierres_caja fecha_cierre
ALTER TABLE cierres_caja ADD COLUMN fecha_cierre TEXT;
