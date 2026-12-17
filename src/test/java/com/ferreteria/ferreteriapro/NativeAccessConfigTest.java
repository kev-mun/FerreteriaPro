package com.ferreteria.ferreteriapro;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class NativeAccessConfigTest {

    @Test
    void surefireYJpackageConfiguranEnableNativeAccess() throws Exception {
        String pom = Files.readString(Path.of("pom.xml"), StandardCharsets.UTF_8);
        assertTrue(pom.contains("--enable-native-access=ALL-UNNAMED"),
                "maven-surefire-plugin debe incluir --enable-native-access=ALL-UNNAMED");

        String bat = Files.readString(Path.of("build_installer.bat"), StandardCharsets.UTF_8);
        assertTrue(bat.contains("--enable-native-access=ALL-UNNAMED"),
                "jpackage en build_installer.bat debe incluir --enable-native-access=ALL-UNNAMED");
    }
}
