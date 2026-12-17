# Resultado de Fase 1 — Base Sólida (`fase1-base-solida`)

Este documento registra el avance por tramos en la rama `fase1-base-solida` a partir de `main` (con Fase 0 integrada).

---

## Tramo 1A — Completado

| Cambio | Estado | Commit | Descripción | Prueba JUnit 5 |
|---|---|---|---|---|
| **Logging SLF4J + Logback** | Hecho | `d1c3d9c` | Dependencias `slf4j-api:2.0.16` y `logback-classic:1.5.12` en `pom.xml` y `module-info.java`. Archivo rotativo diario en `%APPDATA%\FerreteriaPro\logs\ferreteria.log` (`maxHistory = 30`, `totalSizeCap = 100MB`, `AppPaths.getLogsDir()`). Reemplazados `System.out`/`System.err`/`printStackTrace` de servicios, DAOs, aplicación y controladores por logger SLF4J: `INFO` en apertura/cierre de caja, ventas, anulaciones, abonos, respaldos y login (sin contraseña); `ERROR` con excepción completa ante fallos. En pruebas se aísla la salida de logs en `target/test-logs`. | `LoggingTest` (2 pruebas) |
| **Configuración centralizada** | Hecho | `db5f661` | Nueva clase `Configuracion` que lee/crea `config.properties` (vía `AppPaths.getConfigFile()`) con valores por defecto y validación ante valores faltantes o inválidos: umbral stock bajo (`5`), IVA por defecto (`19`), ganancia por defecto (`30`), ruta USB (`E:/BackupsFerreteria`) y retención de respaldos (`30`). Reemplazados los valores fijos en `BackupService` y `HelloController`. (UVT retirada en corrección posterior; alerta de 5 UVT en `VentaFlotanteController` restaurada a su comportamiento original). | `ConfiguracionTest` (3 pruebas: sin archivo, con archivo válido, valores inválidos) |
| **Versión única desde `pom.xml`** | Hecho | `249caff` | Recurso filtrado `version.properties` (`${project.version}`), clase `VersionInfo` y enlace en `LoginController` (`lblVersion` en `login-view.fxml` reemplaza `v2.4.0 (Build 2026)`). `build_installer.bat` lee la versión directamente desde `pom.xml` para `--app-version` y `--main-jar`. | `VersionUnicaTest` (2 pruebas) |
| **Silenciar `native-access`** | Hecho | `be5308e` | Configurado `--enable-native-access=ALL-UNNAMED,org.xerial.sqlitejdbc` en `maven-surefire-plugin` (silenciando los avisos de `sqlite-jdbc` al correr modularmente) y `--java-options "--enable-native-access=ALL-UNNAMED"` en `jpackage` dentro de `build_installer.bat`. | `NativeAccessConfigTest` (1 prueba) |

### Verificación del Tramo 1A
- Ejecutado `$env:JAVA_HOME = "C:\Program Files\Java\jdk-26"; .\mvnw.cmd clean test`: **`BUILD SUCCESS`** (**27 pruebas ejecutadas**, **0 fallos**, **0 errores**, **0 omitidas**).
- Nota: en corrección posterior (`fea2d28`) se retiró UVT de `Configuracion`/`config.properties` y se restauró la alerta de 5 UVT en `VentaFlotanteController`.
- La base de datos `ferreteria_nueva.db` de la raíz y `%APPDATA%` no fueron modificadas por las pruebas.

---

## Tramo 1B — Completado

| Cambio | Estado | Commit | Descripción | Prueba JUnit 5 |
|---|---|---|---|---|
| **Migrador versionado de esquema** | Hecho | `36bf75b` | Clase `Migrador` propia (en lugar de Flyway por compatibilidad JPMS con `module-info.java`) con tabla `schema_version` y scripts en `src/main/resources/db/migration/` (`migrations.txt`, `V001__baseline.sql` con las 12 tablas actuales y `V002__columnas_legacy.sql` con tablas auxiliares y columnas históricas mediante `-- @if_column_missing`). Detecta BD existente (`productos` sin `schema_version`) y registra `V001` sin reejecutarla; en BD nueva ejecuta `V001` y `V002`. Crea respaldo automático con `VACUUM INTO` en `%APPDATA%\FerreteriaPro\backups\pre-migracion\` (`AppPaths.getPreMigracionBackupsDir()`) cuando la BD tiene datos, ejecuta cada migración en transacción única con rollback ante fallo y muestra alerta crítica al usuario desde `HelloApplication`. Eliminados los bloques `ALTER TABLE` en `try/catch` de `DatabaseConnection`, `VentaDAO` y `CierreCajaDAO`, manteniendo semillas `INSERT OR IGNORE` de `proveedores` y `usuarios`. | `MigradorTest` (3 pruebas: BD vacía, BD antigua con datos sin columnas `ALTER`, migración fallida con rollback y respaldo previo) |

### Verificación del Tramo 1B
- Ejecutado `$env:JAVA_HOME = "C:\Program Files\Java\jdk-26"; .\mvnw.cmd clean test`: **`BUILD SUCCESS`** (**30 pruebas ejecutadas**, **0 fallos**, **0 errores**, **0 omitidas**).
- La base de datos `ferreteria_nueva.db` de la raíz y `%APPDATA%` no fueron modificadas por las pruebas.

---

## Pendiente en Fase 1 (siguientes tramos)
- Migración de campos monetarios `double`/`REAL` a enteros (`long`/`INTEGER`) según inventario en `docs/deuda-tecnica.md`.
- Resolución del warning de automódulo `jbcrypt-0.4.jar` y limpieza de imports sin usar reportados en `docs/deuda-tecnica.md`.
- Cualquier tramo funcional o de interfaz adicional que se defina para Fase 1.
