# Deuda Técnica y Diagnóstico Monetario (I7)

Este documento registra la deuda técnica identificada durante la **Fase 0** en la rama `fase0-blindaje`, con foco principal en el diagnóstico completo de campos monetarios representados con punto flotante (`double` / `Double` en Java y `REAL` en SQLite) para planificar su migración a enteros (`long` / `INTEGER`) en la **Fase 1**.

---

## 1. Inventario Completo de Campos Monetarios (`double` / `Double` / `REAL`)

### 1.1. Esquema SQLite (`REAL`)

| Tabla SQLite | Columna | Definición DDL | Origen |
|---|---|---|---|
| `productos` | `precio_compra` | `REAL DEFAULT 0` | `DatabaseConnection.java` |
| `productos` | `precio_venta` | `REAL NOT NULL` | `DatabaseConnection.java` |
| `ventas` | `total` | `REAL NOT NULL` | `DatabaseConnection.java` |
| `ventas` | `costo_unitario` | `REAL DEFAULT 0` | `VentaDAO.java` (migración `ALTER TABLE`) |
| `historico_ventas` | `total` | `REAL` | `DatabaseConnection.java` |
| `historico_ventas` | `costo_unitario` | `REAL` | `DatabaseConnection.java` |
| `entradas_inventario` | `costo_unitario` | `REAL NOT NULL` | `DatabaseConnection.java` |
| `historico_compras` | `costo_unitario` | `REAL NOT NULL` | `DatabaseConnection.java` |
| `clientes` | `saldo_pendiente` | `REAL DEFAULT 0` | `DatabaseConnection.java` |
| `abonos_credito` | `monto` | `REAL NOT NULL` | `DatabaseConnection.java` |
| `cierres_caja` | `total_ventas` | `REAL` | `CierreCajaDAO.java` |
| `cierres_caja` | `total_costos` | `REAL` | `CierreCajaDAO.java` |
| `cierres_caja` | `ganancia` | `REAL` | `CierreCajaDAO.java` |
| `cierres_caja` | `efectivo` | `REAL` | `CierreCajaDAO.java` |
| `cierres_caja` | `transferencia` | `REAL` | `CierreCajaDAO.java` |
| `cierres_caja` | `base_inicial` | `REAL` / `REAL DEFAULT 0` | `CierreCajaDAO.java` |
| `cierres_caja` | `base_siguiente` | `REAL` / `REAL DEFAULT 0` | `CierreCajaDAO.java` |

---

### 1.2. Modelos de Dominio / Entidades (`model/*.java`)

| Clase | Campo | Tipo Java | Tabla / Columna Asociada |
|---|---|---|---|
| `model.Producto` | `precioCompra` | `double` | `productos.precio_compra` |
| `model.Producto` | `precioVenta` | `double` | `productos.precio_venta` |
| `model.Venta` | `total` | `double` | `ventas.total` / `historico_ventas.total` |
| `model.Venta` | `costoUnitario` | `double` | `ventas.costo_unitario` / `historico_ventas.costo_unitario` |
| `model.EntradaInventario` | `costoUnitario` | `double` | `entradas_inventario.costo_unitario` / `historico_compras.costo_unitario` |
| `model.Cliente` | `saldoPendiente` | `double` | `clientes.saldo_pendiente` |
| `model.Abono` | `monto` | `double` | `abonos_credito.monto` |
| `model.CierreCaja` | `totalVentas` | `double` | `cierres_caja.total_ventas` |
| `model.CierreCaja` | `totalCostos` | `double` | `cierres_caja.total_costos` |
| `model.CierreCaja` | `ganancia` | `double` | `cierres_caja.ganancia` |
| `model.CierreCaja` | `efectivo` | `double` | `cierres_caja.efectivo` |
| `model.CierreCaja` | `transferencia` | `double` | `cierres_caja.transferencia` |
| `model.CierreCaja` | `baseInicial` | `double` | `cierres_caja.base_inicial` |
| `model.CierreCaja` | `baseSiguiente` | `double` | `cierres_caja.base_siguiente` |

---

### 1.3. Capa de Acceso a Datos (`dao/*.java`)

| Clase DAO | Método(s) | Lectura / Escritura | Tabla / Columna |
|---|---|---|---|
| `AbonoDAO` | `insertar`, `listarPorCliente`, `listarPorFecha` | `setDouble`, `rs.getDouble("monto")` | `abonos_credito.monto` |
| `CierreCajaDAO` | `guardar`, `abrirTurno`, `mapRow` | `setDouble`, `rs.getDouble(...)` para 7 columnas | `cierres_caja` (`total_ventas`, `total_costos`, `ganancia`, `efectivo`, `transferencia`, `base_inicial`, `base_siguiente`) |
| `ClienteDAO` | `insertar`, `actualizar`, `actualizarSaldo`, `listarTodo`, `buscar` | `setDouble`, `rs.getDouble("saldo_pendiente")` | `clientes.saldo_pendiente` |
| `EntradaDAO` | `guardar`, `actualizar`, `listarTodo`, `archivarHistorico` | `setDouble`, `rs.getDouble("costo_unitario")` | `entradas_inventario.costo_unitario`, `historico_compras.costo_unitario` |
| `KardexDAO` | `MovimientoKardex.valor`, `obtenerMovimientos` | `rs.getDouble("costo_unitario")`, `rs.getDouble("total") / rs.getInt("cantidad")` | `entradas_inventario`, `historico_compras`, `ventas`, `historico_ventas` |
| `ProductoDAO` | `guardar`, `actualizar`, `listarTodo` | `rs.getDouble("precio_compra")`, `rs.getDouble("precio_venta")` | `productos` (`precio_compra`, `precio_venta`) |
| `ReporteDAO` | `obtenerResumenVentasMensuales`, `obtenerCostoMercanciaMes` | `Map<String, Double>`, `rs.getDouble("total_ventas")`, `rs.getDouble("total_costo")` | `ventas`, `historico_ventas` |
| `VentaDAO` | `guardar`, `listarTodo`, `archivarVentas`, `obtenerVentasPorMes`, `revertirVenta` | `setDouble`, `rs.getDouble("total")`, `rs.getDouble("costo_unitario")` | `ventas`, `historico_ventas`, `clientes.saldo_pendiente` |

---

### 1.4. Capa de Servicios (`service/*.java`)

| Clase Servicio | Campo / Parámetro / Variable | Tipo Java | Propósito |
|---|---|---|---|
| `CajaService.ResumenCierre` | `totalVentas`, `totalCostos`, `ganancia`, `efectivo`, `transferencia`, `credito`, `totalAbonosEfectivo`, `totalAbonosTransferencia`, `baseInicial`, `efectivoEsperado`, `baseSiguiente`, `getEfectivoRetirado()` | `double` | Arqueo, cálculo de utilidad y retiro físico de caja |
| `CajaService` | `calcularResumen`, `cerrarCaja`, `totalPorProducto` (`Map<String, Double>`) | `double` / `Double` | Totales por producto y persistencia de `CierreCaja` |
| `InventarioService` | `registrarEntradaInventario(..., double nuevoPrecio, ...)`, `abrirTurno(double baseInicial)` | `double` | Actualización opcional de `precio_venta` y apertura de caja |
| `ReporteService` | `procesarCierreMensual()` (`totalInvertido`), `abrirTurno(double baseInicial)` | `double` | Sumatoria `cantidad * costoUnitario` en PDF de compras |
| `VentaService` | `procesarCobroCarrito`, `registrarAbono`, `registrarVenta` | `double` (`v.getTotal()`, `a.getMonto()`) | Actualización de `clientes.saldo_pendiente` |

---

### 1.5. Controladores y Capa UI (`*.java`)

| Controlador | Campo / Columna / Método | Tipo Java | Uso |
|---|---|---|---|
| `HelloController` | `colPrecio`, `colVentaTotal`, `colEntradaCosto`, `colClienteSaldo` | `TableColumn<..., Double>` | Renderizado monetario en tablas JavaFX |
| `HelloController` | `baseInicial` | `double` | Base inicial del turno en memoria |
| `HelloController` | `parseMoney(String)`, `calcularPrecioVenta()`, `onGuardarClick()`, `onNuevoProductoClick()`, `onEntradaClick()`, `onEditarEntradaClick()`, `cerrarCajaParaTurno(...)`, `verificarBaseInicial()`, `onReporteGananciasClick()`, `onRegistrarAbonoClick()`, `generarTicketAbono(...)` | `double` | Parseo, cálculo de margen/IVA (`costo * (1 + g/100) * (1 + iva/100)`), abonos, retiro y reportes |
| `VentaFlotanteController` | `CarritoItem.getPrecioUnitario()`, `CarritoItem.getSubtotal()`, `actualizarTotal()`, `procesarCobro()` (`total`, `pago`, `cambio`), `generarFactura(...)` | `double` | Cálculos del carrito POS, validación 5 UVT (`235325`) y cambio en efectivo |
| `ReporteMensualController` | `colT` (`TableColumn<Venta, Double>`), `crearTabResumen()` (`ingresos`, `costos`), `crearTabVentasDiarias()`, `crearTabGraficos()` (`Map<String, Double>`) | `double` / `Double` | Reporte mensual y gráficos JavaFX |

---

### 1.6. Plan Recomendado para la Migración a Enteros (Fase 1)

1. **Unidad base:** Definir si se almacena en **pesos enteros COP** (`long`, dado que el formato actual `%,.0f` no muestra centavos) o en **centavos** (`long`, multiplicando por 100) si se requiere precisión decimal en costos unitarios o porcentajes de IVA.
2. **Esquema SQLite:** Migrar columnas `REAL` a `INTEGER` mediante tablas nuevas + copia `CAST(ROUND(col * factor) AS INTEGER)` dentro de una migración versionada (`PRAGMA user_version`), conservando respaldo automático previo.
3. **Cálculos de porcentajes (IVA y margen):** Usar `BigDecimal` únicamente para el cálculo intermedio de porcentajes y redondear explícitamente con `RoundingMode.HALF_UP` al entero (`long`) antes de persistir.
4. **Formateo y parseo UI:** Reemplazar `parseMoney()` por un parser que devuelva `long` y formateadores `NumberFormat` / `String.format` sin aritmética flotante.

---

## 2. Deuda Técnica Adicional Detectada en Fase 0

### 2.1. Aviso de módulo automático `jbcrypt` en `module-info.java`
- **Archivo:** `src/main/java/module-info.java` (`requires jbcrypt;`) y `pom.xml` (`org.mindrot:jbcrypt:0.4`).
- **Aviso del compilador (`javac`):**
  > `Required filename-based automodules detected: [jbcrypt-0.4.jar]. Please don't publish this project to a public artifact repository!`
- **Causa:** `org.mindrot:jbcrypt:0.4` no incluye `Automatic-Module-Name` en su `MANIFEST.MF` ni `module-info.class`, por lo que Java JPMS lo resuelve por nombre de archivo.
- **Acción sugerida para Fase 1:** Evaluar migrar a `at.favre.lib:bcrypt` (o `org.springframework.security:spring-security-crypto` / wrapper modular) si se requiere eliminar el warning de automódulo o usar `jlink` estricto sin Fat JAR.

### 2.2. Imports sin usar en clases de prueba
- `src/test/java/com/ferreteria/ferreteriapro/CierreAtomicoTest.java` (línea 23): `import java.util.List;` no se utiliza.
- `src/test/java/com/ferreteria/ferreteriapro/UsuarioInicioTest.java` (línea 3): `import com.ferreteria.ferreteriapro.dao.UsuarioDAO;` no se utiliza.

### 2.3. Otros hallazgos técnicos observados
- **Reversión de ventas (`VentaDAO.revertirVenta`):** Ya es transaccional, pero sigue manejando `double` para devolver el saldo de clientes a crédito (`clientes.saldo_pendiente - ?`).
- **Módulos backend sin interfaz en UI:** `ConsumoService` (Arquitectura Hexagonal), `KardexDAO` y `ReporteDAO` están implementados y compilados, pero aún no están enlazados en `HelloController` / `hello-view.fxml`.
- **Semilla de usuarios iniciales (`DatabaseConnection.inicializarBaseDeDatos`):** Ahora usa `INSERT OR IGNORE`, aunque conserva los hashes SHA-256 originales para el primer arranque (que migran automáticamente a bcrypt en el primer login exitoso mediante `UsuarioDAO.login`). En Fase 1 conviene sembrar directamente en formato bcrypt solo cuando la tabla `usuarios` esté vacía.
