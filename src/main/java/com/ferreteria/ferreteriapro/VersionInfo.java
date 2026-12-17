package com.ferreteria.ferreteriapro;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Provee la versión única de la aplicación empaquetada desde {@code pom.xml}
 * mediante el archivo filtrado {@code version.properties}.
 */
public final class VersionInfo {

    private static final Logger log = LoggerFactory.getLogger(VersionInfo.class);
    private static final String RESOURCE_PATH = "/com/ferreteria/ferreteriapro/version.properties";
    private static final String FALLBACK_VERSION = "1.0-SNAPSHOT";

    private VersionInfo() {
    }

    public static String getVersion() {
        Properties props = new Properties();
        try (InputStream is = VersionInfo.class.getResourceAsStream(RESOURCE_PATH)) {
            if (is != null) {
                props.load(is);
                String v = props.getProperty("app.version");
                if (v != null && !v.isBlank() && !v.contains("${")) {
                    return v.trim();
                }
            }
        } catch (IOException e) {
            log.warn("No se pudo leer version.properties", e);
        }
        return FALLBACK_VERSION;
    }

    public static String getVersionEtiqueta() {
        return "v" + getVersion();
    }

    /**
     * Convierte una versión Maven (ej. {@code 1.0-SNAPSHOT}) a un formato numérico de 3 partes
     * compatible con {@code jpackage --app-version} en Windows (ej. {@code 1.0.0}).
     */
    public static String normalizarVersionInstalador(String mavenVersion) {
        if (mavenVersion == null || mavenVersion.isBlank()) {
            return "1.0.0";
        }
        String base = mavenVersion.trim().split("-")[0].replaceAll("[^0-9.]", "");
        if (base.isEmpty()) {
            return "1.0.0";
        }
        String[] parts = base.split("\\.");
        String major = parts.length > 0 && !parts[0].isEmpty() ? parts[0] : "1";
        String minor = parts.length > 1 && !parts[1].isEmpty() ? parts[1] : "0";
        String patch = parts.length > 2 && !parts[2].isEmpty() ? parts[2] : "0";
        return major + "." + minor + "." + patch;
    }
}
