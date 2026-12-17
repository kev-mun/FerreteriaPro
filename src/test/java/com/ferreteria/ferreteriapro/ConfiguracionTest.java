package com.ferreteria.ferreteriapro;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class ConfiguracionTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        System.setProperty("ferreteria.app.dir", tempDir.toAbsolutePath().toString());
        System.clearProperty("ferreteria.db.path");
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("ferreteria.app.dir");
        System.clearProperty("ferreteria.db.path");
    }

    @Test
    void sinArchivoCreaConfigPorDefectoYCargaValores() throws Exception {
        assertFalse(AppPaths.getConfigFile().exists());

        Configuracion cfg = Configuracion.cargar();

        assertTrue(AppPaths.getConfigFile().exists(), "Debe crearse config.properties por defecto");
        assertEquals(5, cfg.getUmbralStockBajo());
        assertEquals(19.0, cfg.getIvaDefecto(), 0.001);
        assertEquals(30.0, cfg.getGananciaDefecto(), 0.001);
        assertEquals("E:/BackupsFerreteria", cfg.getRutaUsb());
        assertEquals(30, cfg.getRetencionRespaldos());

        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(AppPaths.getConfigFile())) {
            props.load(fis);
        }
        assertFalse(props.containsKey("dian.uvt.valor"), "config.properties no debe contener clave UVT");
        assertFalse(props.containsKey("dian.uvt.tope"), "config.properties no debe contener clave tope UVT");
    }

    @Test
    void conArchivoValidoLeeValoresPersonalizados() throws Exception {
        Properties props = new Properties();
        props.setProperty(Configuracion.KEY_UMBRAL_STOCK_BAJO, "10");
        props.setProperty(Configuracion.KEY_IVA_DEFECTO, "16");
        props.setProperty(Configuracion.KEY_GANANCIA_DEFECTO, "25");
        props.setProperty(Configuracion.KEY_USB_RUTA, "D:/MisBackups");
        props.setProperty(Configuracion.KEY_RETENCION, "15");

        try (FileOutputStream fos = new FileOutputStream(AppPaths.getConfigFile())) {
            props.store(fos, "Custom config");
        }

        Configuracion cfg = Configuracion.cargar();
        assertEquals(10, cfg.getUmbralStockBajo());
        assertEquals(16.0, cfg.getIvaDefecto(), 0.001);
        assertEquals(25.0, cfg.getGananciaDefecto(), 0.001);
        assertEquals("D:/MisBackups", cfg.getRutaUsb());
        assertEquals(15, cfg.getRetencionRespaldos());
    }

    @Test
    void valoresInvalidosUsanLosValoresPorDefecto() throws Exception {
        Properties props = new Properties();
        props.setProperty(Configuracion.KEY_UMBRAL_STOCK_BAJO, "abc");
        props.setProperty(Configuracion.KEY_IVA_DEFECTO, "-5");
        props.setProperty(Configuracion.KEY_GANANCIA_DEFECTO, "no-numero");
        props.setProperty(Configuracion.KEY_USB_RUTA, "   ");
        props.setProperty(Configuracion.KEY_RETENCION, "0");

        try (FileOutputStream fos = new FileOutputStream(AppPaths.getConfigFile())) {
            props.store(fos, "Invalid config");
        }

        Configuracion cfg = Configuracion.cargar();
        assertEquals(5, cfg.getUmbralStockBajo());
        assertEquals(19.0, cfg.getIvaDefecto(), 0.001);
        assertEquals(30.0, cfg.getGananciaDefecto(), 0.001);
        assertEquals("E:/BackupsFerreteria", cfg.getRutaUsb());
        assertEquals(30, cfg.getRetencionRespaldos());
    }
}
