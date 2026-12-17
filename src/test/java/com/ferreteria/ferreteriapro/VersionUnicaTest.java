package com.ferreteria.ferreteriapro;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class VersionUnicaTest {

    @Test
    void versionPropertiesCoincideConPomXml() throws Exception {
        Document doc = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(new File("pom.xml"));
        String pomVersion = doc.getDocumentElement()
                .getElementsByTagName("version")
                .item(0)
                .getTextContent()
                .trim();

        Properties props = new Properties();
        try (InputStream is = VersionInfo.class.getResourceAsStream("/com/ferreteria/ferreteriapro/version.properties")) {
            assertNotNull(is, "Debe existir version.properties en el classpath");
            props.load(is);
        }

        String filteredVersion = props.getProperty("app.version");
        assertNotNull(filteredVersion);
        assertFalse(filteredVersion.contains("${"), "Maven debe haber filtrado ${project.version}");
        assertEquals(pomVersion, filteredVersion, "La versión filtrada debe coincidir con pom.xml");
        assertEquals(pomVersion, VersionInfo.getVersion());
        assertEquals("v" + pomVersion, VersionInfo.getVersionEtiqueta());
    }

    @Test
    void normalizaVersionParaInstaladorJpackage() {
        assertEquals("1.0.0", VersionInfo.normalizarVersionInstalador("1.0-SNAPSHOT"));
        assertEquals("2.3.4", VersionInfo.normalizarVersionInstalador("2.3.4-SNAPSHOT"));
        assertEquals("1.2.0", VersionInfo.normalizarVersionInstalador("1.2"));
    }
}
