package com.ferreteria.ferreteriapro.service;

import com.ferreteria.ferreteriapro.AppPaths;
import com.ferreteria.ferreteriapro.DatabaseConnection;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Properties;

public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);

    private static final String NOMBRE_CARPETA_DRIVE = "drive";
    private static final String NOMBRE_CARPETA_PENDIENTES = "pendientes_usb";

    private static final String PROP_USB_RUTA = "backup.usb.ruta";
    private static final String PROP_RETENCION = "backup.retencion";
    private static final String DEFAULT_CARPETA_USB = "E:/BackupsFerreteria";
    private static final int DEFAULT_RETENCION = 30;

    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    public static class ResultadoRespaldo {
        private final boolean origenEncontrado;
        private final boolean exitoDrive;
        private final boolean exitoUsb;
        private final boolean usbConectada;
        private final File archivoDrive;
        private final File archivoUsb;
        private final File archivoPendiente;

        public ResultadoRespaldo(boolean origenEncontrado, boolean exitoDrive, boolean exitoUsb, boolean usbConectada,
                                 File archivoDrive, File archivoUsb, File archivoPendiente) {
            this.origenEncontrado = origenEncontrado;
            this.exitoDrive = exitoDrive;
            this.exitoUsb = exitoUsb;
            this.usbConectada = usbConectada;
            this.archivoDrive = archivoDrive;
            this.archivoUsb = archivoUsb;
            this.archivoPendiente = archivoPendiente;
        }

        public boolean isOrigenEncontrado() { return origenEncontrado; }
        public boolean isExitoDrive() { return exitoDrive; }
        public boolean isExitoUsb() { return exitoUsb; }
        public boolean isUsbConectada() { return usbConectada; }
        public File getArchivoDrive() { return archivoDrive; }
        public File getArchivoUsb() { return archivoUsb; }
        public File getArchivoPendiente() { return archivoPendiente; }
    }

    public static class ConfigBackup {
        private final String rutaUsb;
        private final int retencion;

        public ConfigBackup(String rutaUsb, int retencion) {
            this.rutaUsb = rutaUsb;
            this.retencion = retencion;
        }

        public String getRutaUsb() { return rutaUsb; }
        public int getRetencion() { return retencion; }
    }

    public ConfigBackup cargarConfiguracion() {
        File configFile = AppPaths.getConfigFile();
        Properties props = new Properties();

        if (configFile.exists()) {
            try (FileInputStream fis = new FileInputStream(configFile)) {
                props.load(fis);
            } catch (IOException e) {
                log.warn("No se pudo leer config.properties, usando valores por defecto", e);
            }
        } else {
            props.setProperty(PROP_USB_RUTA, DEFAULT_CARPETA_USB);
            props.setProperty(PROP_RETENCION, String.valueOf(DEFAULT_RETENCION));
            try (FileOutputStream fos = new FileOutputStream(configFile)) {
                props.store(fos, "Configuracion de FerreteriaPro");
            } catch (IOException e) {
                log.warn("No se pudo crear config.properties por defecto", e);
            }
        }

        String rutaUsb = props.getProperty(PROP_USB_RUTA, DEFAULT_CARPETA_USB);
        if (rutaUsb == null || rutaUsb.isBlank()) {
            rutaUsb = DEFAULT_CARPETA_USB;
        }

        int retencion = DEFAULT_RETENCION;
        String retStr = props.getProperty(PROP_RETENCION, String.valueOf(DEFAULT_RETENCION));
        try {
            int parsed = Integer.parseInt(retStr.trim());
            if (parsed > 0) {
                retencion = parsed;
            }
        } catch (NumberFormatException ignored) {
        }

        return new ConfigBackup(rutaUsb.trim(), retencion);
    }

    /**
     * Ejecuta el respaldo híbrido de forma asíncrona en un hilo secundario
     * para no bloquear la interfaz gráfica de JavaFX.
     */
    public void realizarRespaldoHibridoAsync() {
        Thread hiloBackup = new Thread(() -> {
            ResultadoRespaldo res = realizarRespaldoHibrido();

            Platform.runLater(() -> {
                if (!res.isOrigenEncontrado()) {
                    mostrarAlerta(Alert.AlertType.ERROR,
                            "Error de Respaldo",
                            "No se encontró el archivo de base de datos en: " + DatabaseConnection.getDatabasePath());
                } else if (res.isExitoDrive() && res.isExitoUsb() && res.isUsbConectada()) {
                    mostrarAlerta(Alert.AlertType.INFORMATION,
                            "Respaldo Completado",
                            "✅ Se realizó y verificó el respaldo correctamente en Google Drive y en la USB.");
                } else if (res.isExitoDrive() && res.isExitoUsb() && !res.isUsbConectada()) {
                    mostrarAlerta(Alert.AlertType.WARNING,
                            "Respaldo Parcial",
                            "Respaldo en Drive completado.\n\n" +
                                    "⚠️ La USB no estaba conectada, por lo que se guardó una copia temporal " +
                                    "en la carpeta de pendientes del sistema ('" + NOMBRE_CARPETA_PENDIENTES + "/').\n\n" +
                                    "Recuerde conectar la USB y copiar manualmente los respaldos pendientes.");
                } else if (res.isExitoDrive() && !res.isExitoUsb()) {
                    mostrarAlerta(Alert.AlertType.WARNING,
                            "Respaldo Parcial",
                            "✅ Respaldo en Drive completado.\n\n" +
                                    "❌ No se pudo completar o verificar el respaldo en la USB ni en la carpeta de pendientes.");
                } else {
                    mostrarAlerta(Alert.AlertType.ERROR,
                            "Error de Respaldo",
                            "❌ No se pudo completar ningún respaldo válido (VACUUM INTO / integrity_check).");
                }
            });
        });

        hiloBackup.setDaemon(true);
        hiloBackup.setName("Hilo-Backup-Hibrido");
        hiloBackup.start();
    }

    public ResultadoRespaldo realizarRespaldoHibrido() {
        String fechaHora = LocalDateTime.now().format(TIMESTAMP_FORMATTER);
        return realizarRespaldoHibrido("ferreteria_backup_" + fechaHora + ".db");
    }

    public ResultadoRespaldo realizarRespaldoHibrido(String nombreArchivo) {
        ConfigBackup config = cargarConfiguracion();

        File carpetaBackups = AppPaths.getBackupsDir();
        File carpetaDrive = new File(carpetaBackups, NOMBRE_CARPETA_DRIVE);
        if (!carpetaDrive.exists()) {
            carpetaDrive.mkdirs();
        }

        File carpetaPendientes = new File(carpetaBackups, NOMBRE_CARPETA_PENDIENTES);
        if (!carpetaPendientes.exists()) {
            carpetaPendientes.mkdirs();
        }

        File archivoOrigen = new File(DatabaseConnection.getDatabasePath());
        if (!archivoOrigen.exists()) {
            log.error("No se encontró el archivo de base de datos origen para respaldo: {}", archivoOrigen.getAbsolutePath());
            return new ResultadoRespaldo(false, false, false, false, null, null, null);
        }

        boolean exitoDrive = false;
        boolean exitoUsb = false;
        boolean usbConectada = true;
        File archivoDrive = new File(carpetaDrive, nombreArchivo);
        File archivoUsb = null;
        File archivoPendiente = null;

        // 1. RESPALDO EN CARPETA DE GOOGLE DRIVE (VACUUM INTO + integrity_check + rotación)
        if (ejecutarVacuumYVerificar(archivoDrive)) {
            exitoDrive = true;
            rotarRespaldos(carpetaDrive, config.getRetencion());
            log.info("Respaldo en Drive completado y verificado: {}", archivoDrive.getAbsolutePath());
        } else {
            archivoDrive = null;
        }

        // 2. RESPALDO EN USB O CARPETA DE CONTINGENCIA
        File unidadUsb = new File(config.getRutaUsb());
        if (unidadUsb.exists() || (unidadUsb.getParentFile() != null && unidadUsb.getParentFile().exists())) {
            if (!unidadUsb.exists()) {
                unidadUsb.mkdirs();
            }
            File destinoUsb = new File(unidadUsb, nombreArchivo);
            if (ejecutarVacuumYVerificar(destinoUsb)) {
                exitoUsb = true;
                archivoUsb = destinoUsb;
                rotarRespaldos(unidadUsb, config.getRetencion());
                log.info("Respaldo en USB completado y verificado: {}", destinoUsb.getAbsolutePath());
            }
        } else {
            usbConectada = false;
            File destinoPendiente = new File(carpetaPendientes, nombreArchivo);
            if (ejecutarVacuumYVerificar(destinoPendiente)) {
                exitoUsb = true;
                archivoPendiente = destinoPendiente;
                rotarRespaldos(carpetaPendientes, config.getRetencion());
                log.info("USB no conectada. Respaldo guardado y verificado en pendientes: {}", destinoPendiente.getAbsolutePath());
            }
        }

        return new ResultadoRespaldo(true, exitoDrive, exitoUsb, usbConectada, archivoDrive, archivoUsb, archivoPendiente);
    }

    private boolean ejecutarVacuumYVerificar(File destino) {
        if (destino.exists() && !destino.delete()) {
            log.error("No se pudo reemplazar respaldo previo: {}", destino.getAbsolutePath());
            return false;
        }

        String rutaEscapada = destino.getAbsolutePath().replace("'", "''");
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("VACUUM INTO '" + rutaEscapada + "';");
        } catch (SQLException e) {
            log.error("Error ejecutando VACUUM INTO hacia {}", destino.getAbsolutePath(), e);
            destino.delete();
            return false;
        }

        if (!verificarIntegridad(destino)) {
            log.error("Falló PRAGMA integrity_check en respaldo {}", destino.getAbsolutePath());
            destino.delete();
            return false;
        }

        return true;
    }

    public boolean verificarIntegridad(File archivoBackup) {
        if (archivoBackup == null || !archivoBackup.exists() || archivoBackup.length() == 0) {
            return false;
        }
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + archivoBackup.getAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA integrity_check;")) {
            if (!rs.next()) {
                return false;
            }
            String resultado = rs.getString(1);
            return "ok".equalsIgnoreCase(resultado) && !rs.next();
        } catch (SQLException e) {
            return false;
        }
    }

    public void rotarRespaldos(File carpeta, int maxConservar) {
        if (carpeta == null || !carpeta.isDirectory() || maxConservar <= 0) {
            return;
        }
        File[] archivos = carpeta.listFiles((dir, name) -> name.endsWith(".db"));
        if (archivos == null || archivos.length <= maxConservar) {
            return;
        }
        Arrays.sort(archivos, Comparator
                .comparingLong(File::lastModified)
                .thenComparing(File::getName)
                .reversed());
        for (int i = maxConservar; i < archivos.length; i++) {
            archivos[i].delete();
        }
    }

    /**
     * Verifica si la USB configurada está conectada actualmente.
     */
    public boolean isUsbConectada() {
        File unidad = new File(cargarConfiguracion().getRutaUsb());
        return unidad.exists() || (unidad.getParentFile() != null && unidad.getParentFile().exists());
    }

    private void mostrarAlerta(Alert.AlertType tipo, String titulo, String contenido) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(contenido);
        alert.showAndWait();
    }
}
