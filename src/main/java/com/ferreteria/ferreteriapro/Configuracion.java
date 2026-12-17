package com.ferreteria.ferreteriapro;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

/**
 * Carga y valida la configuración centralizada de la aplicación desde
 * {@code %APPDATA%/FerreteriaPro/config.properties} (o el directorio configurado en {@link AppPaths}).
 */
public class Configuracion {

    private static final Logger log = LoggerFactory.getLogger(Configuracion.class);

    public static final String KEY_UMBRAL_STOCK_BAJO = "inventario.stock_bajo.umbral";
    public static final String KEY_IVA_DEFECTO = "productos.iva.defecto";
    public static final String KEY_GANANCIA_DEFECTO = "productos.ganancia.defecto";
    public static final String KEY_USB_RUTA = "backup.usb.ruta";
    public static final String KEY_RETENCION = "backup.retencion";

    public static final int DEFAULT_UMBRAL_STOCK_BAJO = 5;
    public static final double DEFAULT_IVA_DEFECTO = 19.0;
    public static final double DEFAULT_GANANCIA_DEFECTO = 30.0;
    public static final String DEFAULT_RUTA_USB = "E:/BackupsFerreteria";
    public static final int DEFAULT_RETENCION = 30;

    private final int umbralStockBajo;
    private final double ivaDefecto;
    private final double gananciaDefecto;
    private final String rutaUsb;
    private final int retencionRespaldos;

    private Configuracion(int umbralStockBajo, double ivaDefecto, double gananciaDefecto,
                          String rutaUsb, int retencionRespaldos) {
        this.umbralStockBajo = umbralStockBajo;
        this.ivaDefecto = ivaDefecto;
        this.gananciaDefecto = gananciaDefecto;
        this.rutaUsb = rutaUsb;
        this.retencionRespaldos = retencionRespaldos;
    }

    public static Configuracion cargar() {
        File configFile = AppPaths.getConfigFile();
        Properties props = new Properties();

        if (configFile.exists()) {
            try (FileInputStream fis = new FileInputStream(configFile)) {
                props.load(fis);
            } catch (IOException e) {
                log.warn("No se pudo leer config.properties, usando valores por defecto", e);
            }
        } else {
            props.setProperty(KEY_UMBRAL_STOCK_BAJO, String.valueOf(DEFAULT_UMBRAL_STOCK_BAJO));
            props.setProperty(KEY_IVA_DEFECTO, formatNumber(DEFAULT_IVA_DEFECTO));
            props.setProperty(KEY_GANANCIA_DEFECTO, formatNumber(DEFAULT_GANANCIA_DEFECTO));
            props.setProperty(KEY_USB_RUTA, DEFAULT_RUTA_USB);
            props.setProperty(KEY_RETENCION, String.valueOf(DEFAULT_RETENCION));
            try (FileOutputStream fos = new FileOutputStream(configFile)) {
                props.store(fos, "Configuracion de FerreteriaPro");
            } catch (IOException e) {
                log.warn("No se pudo crear config.properties por defecto", e);
            }
        }

        int umbral = parsePositiveInt(props, KEY_UMBRAL_STOCK_BAJO, DEFAULT_UMBRAL_STOCK_BAJO);
        double iva = parseNonNegativeDouble(props, KEY_IVA_DEFECTO, DEFAULT_IVA_DEFECTO);
        double ganancia = parseNonNegativeDouble(props, KEY_GANANCIA_DEFECTO, DEFAULT_GANANCIA_DEFECTO);
        String rutaUsb = parseNonBlankString(props, KEY_USB_RUTA, DEFAULT_RUTA_USB);
        int retencion = parsePositiveInt(props, KEY_RETENCION, DEFAULT_RETENCION);

        return new Configuracion(umbral, iva, ganancia, rutaUsb, retencion);
    }

    private static String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return String.format("%.0f", value);
        }
        return String.valueOf(value);
    }

    private static int parsePositiveInt(Properties props, String key, int defaultValue) {
        String raw = props.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            if (parsed > 0) {
                return parsed;
            }
            log.warn("Valor no positivo para '{}' ('{}'); usando defecto {}", key, raw, defaultValue);
        } catch (NumberFormatException e) {
            log.warn("Valor numérico entero inválido para '{}' ('{}'); usando defecto {}", key, raw, defaultValue);
        }
        return defaultValue;
    }

    private static double parseNonNegativeDouble(Properties props, String key, double defaultValue) {
        String raw = props.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            double parsed = Double.parseDouble(raw.trim().replace(",", "."));
            if (!Double.isNaN(parsed) && !Double.isInfinite(parsed) && parsed >= 0) {
                return parsed;
            }
            log.warn("Valor negativo o inválido para '{}' ('{}'); usando defecto {}", key, raw, defaultValue);
        } catch (NumberFormatException e) {
            log.warn("Valor numérico inválido para '{}' ('{}'); usando defecto {}", key, raw, defaultValue);
        }
        return defaultValue;
    }

    private static String parseNonBlankString(Properties props, String key, String defaultValue) {
        String raw = props.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return raw.trim();
    }

    public int getUmbralStockBajo() {
        return umbralStockBajo;
    }

    public double getIvaDefecto() {
        return ivaDefecto;
    }

    public double getGananciaDefecto() {
        return gananciaDefecto;
    }

    public String getRutaUsb() {
        return rutaUsb;
    }

    public int getRetencionRespaldos() {
        return retencionRespaldos;
    }
}
