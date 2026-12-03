package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.model.Venta;
import com.ferreteria.ferreteriapro.service.BackupService;
import com.ferreteria.ferreteriapro.service.InventarioService;
import com.ferreteria.ferreteriapro.service.VentaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class BackupServiceTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        System.setProperty("ferreteria.app.dir", tempDir.toAbsolutePath().toString());
        System.clearProperty("ferreteria.db.path");
        DatabaseConnection.inicializarBaseDeDatos();
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("ferreteria.app.dir");
        System.clearProperty("ferreteria.db.path");
    }

    @Test
    void creaConfigPorDefectoConRutaUsbYRetencion30() {
        BackupService backupService = new BackupService();
        BackupService.ConfigBackup cfg = backupService.cargarConfiguracion();

        assertTrue(AppPaths.getConfigFile().exists(), "Debe crearse config.properties por defecto");
        assertEquals("E:/BackupsFerreteria", cfg.getRutaUsb());
        assertEquals(30, cfg.getRetencion());
    }

    @Test
    void respaldoConVacuumIntoPasaIntegrityCheckYContieneMismosDatos() throws Exception {
        InventarioService inv = new InventarioService();
        VentaService ventaService = new VentaService();
        inv.registrarProducto(new Producto("ART-001", "Martillo Pro", 12000, 18000, 15));
        ventaService.procesarCobroCarrito(List.of(
                new Venta("2026-12-03 12:00:00", "ART-001", "Martillo Pro", 2, 36000, "Efectivo", 12000, "Admin")));

        // Configurar ruta USB simulada dentro de tempDir
        Path usbMount = tempDir.resolve("usb_drive");
        Files.createDirectories(usbMount);
        Path usbFolder = usbMount.resolve("BackupsFerreteria");

        Properties props = new Properties();
        props.setProperty("backup.usb.ruta", usbFolder.toAbsolutePath().toString());
        props.setProperty("backup.retencion", "30");
        try (FileOutputStream fos = new FileOutputStream(AppPaths.getConfigFile())) {
            props.store(fos, "Test config");
        }

        BackupService backupService = new BackupService();
        BackupService.ResultadoRespaldo res = backupService.realizarRespaldoHibrido();

        assertTrue(res.isOrigenEncontrado());
        assertTrue(res.isExitoDrive(), "Debe completarse el respaldo en Drive");
        assertTrue(res.isExitoUsb(), "Debe completarse el respaldo en USB");
        assertTrue(res.isUsbConectada());

        File[] copias = { res.getArchivoDrive(), res.getArchivoUsb() };
        for (File copia : copias) {
            assertNotNull(copia);
            assertTrue(copia.exists());
            assertTrue(backupService.verificarIntegridad(copia), "El respaldo debe pasar PRAGMA integrity_check");

            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + copia.getAbsolutePath());
                 Statement st = conn.createStatement()) {
                try (ResultSet rs = st.executeQuery("SELECT nombre, stock FROM productos WHERE codigo = 'ART-001'")) {
                    assertTrue(rs.next());
                    assertEquals("Martillo Pro", rs.getString("nombre"));
                    assertEquals(13, rs.getInt("stock"));
                }
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM ventas")) {
                    assertTrue(rs.next());
                    assertEquals(1, rs.getInt(1));
                }
            }
        }
    }

    @Test
    void archivoCorruptoNoPasaIntegrityCheck() throws Exception {
        File corrupto = tempDir.resolve("corrupto.db").toFile();
        Files.writeString(corrupto.toPath(), "esto no es una base de datos sqlite valida", StandardCharsets.UTF_8);

        BackupService backupService = new BackupService();
        assertFalse(backupService.verificarIntegridad(corrupto),
                "Un archivo inválido/corrupto debe fallar PRAGMA integrity_check");
    }

    @Test
    void rotacionConservaSoloUltimosRespaldosConfigurados() throws Exception {
        Path usbMount = tempDir.resolve("usb_rot");
        Files.createDirectories(usbMount);
        Path usbFolder = usbMount.resolve("BackupsFerreteria");

        Properties props = new Properties();
        props.setProperty("backup.usb.ruta", usbFolder.toAbsolutePath().toString());
        props.setProperty("backup.retencion", "3");
        try (FileOutputStream fos = new FileOutputStream(AppPaths.getConfigFile())) {
            props.store(fos, "Retencion 3");
        }

        BackupService backupService = new BackupService();
        for (int i = 1; i <= 5; i++) {
            backupService.realizarRespaldoHibrido("ferreteria_backup_2026-12-03_10-00-0" + i + ".db");
        }

        File driveDir = new File(AppPaths.getBackupsDir(), "drive");
        File[] driveFiles = driveDir.listFiles((d, n) -> n.endsWith(".db"));
        File[] usbFiles = usbFolder.toFile().listFiles((d, n) -> n.endsWith(".db"));

        assertNotNull(driveFiles);
        assertNotNull(usbFiles);
        assertEquals(3, driveFiles.length, "Debe conservar solo los últimos 3 respaldos en Drive");
        assertEquals(3, usbFiles.length, "Debe conservar solo los últimos 3 respaldos en USB");
    }

    @Test
    void sinUsbConectadaGuardaEnPendientesUsb() throws Exception {
        Properties props = new Properties();
        props.setProperty("backup.usb.ruta", tempDir.resolve("unidad_inexistente").resolve("Backups").toString());
        props.setProperty("backup.retencion", "30");
        try (FileOutputStream fos = new FileOutputStream(AppPaths.getConfigFile())) {
            props.store(fos, "Sin USB");
        }

        BackupService backupService = new BackupService();
        BackupService.ResultadoRespaldo res = backupService.realizarRespaldoHibrido("ferreteria_backup_test_nousb.db");

        assertTrue(res.isExitoDrive());
        assertTrue(res.isExitoUsb());
        assertFalse(res.isUsbConectada());
        assertNotNull(res.getArchivoPendiente());
        assertTrue(res.getArchivoPendiente().exists());
        assertTrue(backupService.verificarIntegridad(res.getArchivoPendiente()));
    }
}
