# Resultado de Fase 0 — Blindaje de Datos y Dinero (`fase0-blindaje`)

Este documento resume los cambios ejecutados en la rama `fase0-blindaje` para corregir los fallos críticos e importantes detectados en la auditoría de **FerreteríaPro**, preservando el comportamiento visible para el usuario y aislando la ejecución de pruebas de la base de datos de producción (`%APPDATA%`).

---

## 1. Resumen de Puntos Ejecutados

Todos los puntos solicitados (**C1–C6, I1, I3, I7**) aplicaban al código fuente real; ninguno estaba resuelto previamente.

| Punto | Estado | Commit | Descripción del Cambio | Prueba JUnit 5 que lo Cubre |
|---|---|---|---|---|
| **Infraestructura de Tests** | Corregido | `1cf7beb` | Inyección dinámica de rutas vía propiedades de sistema (`ferreteria.app.dir` y `ferreteria.db.path`) en `AppPaths` y `DatabaseConnection`; aislamiento de `CajaTest` con `@TempDir`. | `CajaTest` (`testPersistenciaCajaTrasLogout`) |
| **C1. Usuarios por defecto** | Corregido | `9ca1d84` | Cambio de `REPLACE INTO` a `INSERT OR IGNORE` en `DatabaseConnection.inicializarBaseDeDatos()`. Migración idempotente `debe_cambiar_password` (`1` para `admin` y `vendedor` iniciales) y diálogo obligatorio de cambio de contraseña en `LoginController`. | `UsuarioInicioTest` (`cambioClaveAdminPersisteTrasReinicializarBD`) |
| **C2. Hash de contraseñas** | Corregido | `9d7a629` | Incorporación de `org.mindrot:jbcrypt:0.4` en `pom.xml` y `module-info.java`. `UsuarioDAO.hashPassword()` usa bcrypt con salt único; `UsuarioDAO.login()` valida bcrypt y migra automáticamente hashes SHA-256 heredados en el primer inicio de sesión válido. | `UsuarioPasswordHashTest` (3 pruebas: migración SHA-256 → bcrypt, salt único, rechazo de clave incorrecta) |
| **C3. Cobro POS atómico** | Corregido | `a15a321` | Nuevo método `VentaService.procesarCobroCarrito(List<Venta>)` (expuesto vía `InventarioService`) en una sola transacción JDBC (`setAutoCommit(false)`): descuenta stock con `UPDATE productos SET stock = stock - ? WHERE codigo = ? AND stock >= ?`, inserta en `ventas` y actualiza `clientes.saldo_pendiente` si es `Crédito`. `VentaFlotanteController.procesarCobro()` delega todo el carrito en una sola llamada. | `CobroAtomicoTest` (2 pruebas: rollback total al fallar el 3er ítem; concurrencia de dos cobros sin stock negativo) |
| **C4. Cierre de caja y mensual atómicos** | Corregido | `18574de` | Creación de `CajaService` con lógica de cálculo y `cerrarCaja(...)` unificando archivado (`historico_ventas`), borrado (`ventas`) y actualización de `cierres_caja` en una sola transacción; `HelloController` queda solo para diálogos y apertura de ticket. En `EntradaDAO.archivarYLimpiar()` / `ReporteService.procesarCierreMensual()`, archivado y borrado de compras corren también en una sola transacción. | `CierreAtomicoTest` (2 pruebas con triggers de fallo en `DELETE` para cierre de caja y cierre mensual) |
| **C5. Abonos y entradas atómicos** | Corregido | `ae50c3a` | `VentaService.registrarAbono()`, `InventarioService.registrarEntradaInventario()` y `InventarioService.editarEntradaInventario()` ejecutan inserción/actualización y ajuste de saldo/stock en una sola conexión transaccional (`commit`/`rollback`). | `AbonosYEntradasAtomicasTest` (3 pruebas con triggers de fallo en actualización de saldo y stock) |
| **C6. Respaldos seguros** | Corregido | `d33375c` | `BackupService` reemplaza `Files.copy` por `VACUUM INTO`, valida cada copia abriéndola con SQLite y ejecutando `PRAGMA integrity_check` (`ok`), rota respaldos conservando los últimos `N` (`30` por defecto), y lee `backup.usb.ruta` y `backup.retencion` desde `config.properties` vía `AppPaths.getConfigFile()`. | `BackupServiceTest` (5 pruebas: config por defecto, `VACUUM INTO` + `integrity_check` + datos idénticos, archivo corrupto, rotación, contingencia sin USB) |
| **I1. Código de producto único** | Corregido | `87ae7a7` | `ProductoDAO.obtenerUltimoCodigoNumeric()` calcula el máximo sobre todos los productos (`ART-%`) sin filtrar por `activo = 1`, evitando colisiones `UNIQUE` al eliminar el último código. | `ProductoCodigoTest` (`siguienteCodigoNoReutilizaUltimoEliminadoLogicamente`) |
| **I3. Turno huérfano** | Corregido | `f6d2ea7` | `CierreCajaDAO.obtenerTurnoAbierto()` busca el último turno `ABIERTO` de cualquier fecha; `abrirTurno()` impide abrir nuevo turno si hay uno pendiente de un día anterior; `HelloController` detecta turnos anteriores mediante `CajaService.esTurnoDeDiaAnterior()`, advierte y obliga a cerrarlos antes de permitir ventas. | `TurnoHuerfanoTest` (`turnoAbiertoAyerSeDetectaHoyComoAbiertoYPendienteDeCierre`) |
| **I7. Diagnóstico monetario** | Diagnosticado | `1343daa` | Inventario completo de campos `double` / `Double` / `REAL` en tablas, modelos, DAOs, servicios y controladores documentado en `docs/deuda-tecnica.md` para migración a enteros en Fase 1. | N/A (fase de solo diagnóstico) |

*(Nota: el commit `ecabe0a` añadió `*.docx` y `~$*` al `.gitignore` para evitar subir documentos Word temporales al repositorio.)*

---

## 2. Nuevos Hallazgos Detectados Durante la Ejecución

1. **Aviso de automódulo JPMS por `jbcrypt-0.4.jar`:** `javac` emite el warning `Required filename-based automodules detected: [jbcrypt-0.4.jar]` por usar `requires jbcrypt;` en `module-info.java`. Documentado en `docs/deuda-tecnica.md`.
2. **Imports sin usar en pruebas:** `java.util.List` en `CierreAtomicoTest.java` y `com.ferreteria.ferreteriapro.dao.UsuarioDAO` en `UsuarioInicioTest.java` quedaron documentados en `docs/deuda-tecnica.md`.
3. **Semilla inicial en SHA-256:** `DatabaseConnection.inicializarBaseDeDatos()` aún inserta (solo si no existen, vía `INSERT OR IGNORE`) los hashes SHA-256 iniciales para `admin` y `vendedor`, los cuales migran automáticamente a bcrypt en su primer login exitoso.
4. **Cierre de caja de turno huérfano y `CajaTest`:** Si queda un turno abierto de días anteriores, `HelloController` exige cerrarlo antes de operar (`permitirSinVentas = true` para permitir cerrar turnos de días previos sin ventas registradas).
5. **Módulos sin interfaz gráfica conectada:** `ConsumoService` (Arquitectura Hexagonal), `KardexDAO` y `ReporteDAO` permanecen implementados en backend sin vista conectada en `HelloController`.

---

## 3. Verificación Final

- Suite ejecutada con `.\mvnw.cmd test` sobre Java 21 (`JAVA_HOME` JDK 26): **19 pruebas ejecutadas, 0 fallos, 0 errores, 0 omitidas**.
- Rama `fase0-blindaje` lista para revisión (sin merge ni push a `main`).
