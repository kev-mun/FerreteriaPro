package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.dao.UsuarioDAO;
import com.ferreteria.ferreteriapro.model.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

public class UsuarioPasswordHashTest {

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

    private String sha256(String input) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] encoded = digest.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : encoded) {
            String h = Integer.toHexString(0xff & b);
            if (h.length() == 1) hex.append('0');
            hex.append(h);
        }
        return hex.toString();
    }

    private String obtenerHashEnBD(String username) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT password_hash FROM usuarios WHERE usuario = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getString("password_hash");
            }
        }
    }

    @Test
    void loginConHashSha256AntiguoMigraABcrypt() throws Exception {
        String hashAntiguo = sha256("clave123");
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO usuarios (usuario, password_hash, nombre, rol) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, "legacy");
            ps.setString(2, hashAntiguo);
            ps.setString(3, "Usuario Legacy");
            ps.setString(4, "Vendedor");
            ps.executeUpdate();
        }

        UsuarioDAO dao = new UsuarioDAO();
        Usuario u = dao.login("legacy", "clave123");
        assertNotNull(u, "El login con hash SHA-256 heredado debe funcionar");

        String hashMigrado = obtenerHashEnBD("legacy");
        assertTrue(hashMigrado.startsWith("$2"), "El hash en BD debe migrar a formato bcrypt ($2a$/$2b$/$2y$)");
        assertNotEquals(hashAntiguo, hashMigrado);

        Usuario u2 = dao.login("legacy", "clave123");
        assertNotNull(u2, "El login posterior con el hash migrado a bcrypt debe funcionar");
    }

    @Test
    void loginConHashNuevoBcryptFuncionaYUsaSaltUnico() throws Exception {
        UsuarioDAO dao = new UsuarioDAO();
        dao.guardar(new Usuario(0, "nuevo1", "", "Nuevo 1", "Vendedor"), "secreto99");
        dao.guardar(new Usuario(0, "nuevo2", "", "Nuevo 2", "Vendedor"), "secreto99");

        String hash1 = obtenerHashEnBD("nuevo1");
        String hash2 = obtenerHashEnBD("nuevo2");

        assertTrue(hash1.startsWith("$2"), "El hash nuevo debe ser bcrypt");
        assertTrue(hash2.startsWith("$2"), "El hash nuevo debe ser bcrypt");
        assertNotEquals(hash1, hash2, "Cada contraseña debe usar un salt aleatorio distinto");

        assertNotNull(dao.login("nuevo1", "secreto99"));
        assertNotNull(dao.login("nuevo2", "secreto99"));
    }

    @Test
    void loginConClaveIncorrectaFalla() throws Exception {
        String hashAntiguo = sha256("claveCorrecta");
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO usuarios (usuario, password_hash, nombre, rol) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, "legacyFail");
            ps.setString(2, hashAntiguo);
            ps.setString(3, "Legacy Fail");
            ps.setString(4, "Vendedor");
            ps.executeUpdate();
        }

        UsuarioDAO dao = new UsuarioDAO();
        dao.guardar(new Usuario(0, "bcryptFail", "", "Bcrypt Fail", "Vendedor"), "otraClave");

        assertNull(dao.login("legacyFail", "incorrecta"), "Clave incorrecta en SHA-256 debe fallar");
        assertEquals(hashAntiguo, obtenerHashEnBD("legacyFail"), "Clave incorrecta no debe migrar el hash");
        assertNull(dao.login("bcryptFail", "incorrecta"), "Clave incorrecta en bcrypt debe fallar");
    }
}
