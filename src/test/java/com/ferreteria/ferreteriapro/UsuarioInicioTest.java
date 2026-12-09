package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.dao.UsuarioDAO;
import com.ferreteria.ferreteriapro.model.Usuario;
import com.ferreteria.ferreteriapro.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class UsuarioInicioTest {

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
    void cambioClaveAdminPersisteTrasReinicializarBD() throws Exception {
        DatabaseConnection.inicializarBaseDeDatos();

        UsuarioService usuarioService = new UsuarioService();
        Usuario adminInicial = usuarioService.login("admin", "admin123");
        assertNotNull(adminInicial, "El usuario admin inicial debe poder autenticarse con admin123");
        assertTrue(adminInicial.isDebeCambiarPassword(), "El usuario inicial debe requerir cambio de contraseña en el primer login");

        // Cambiar contraseña de admin
        usuarioService.cambiarPassword(adminInicial.getId(), "NuevaClaveSegura#2026");

        // Reinicializar BD (simula reinicio de la aplicación)
        DatabaseConnection.inicializarBaseDeDatos();

        // La clave por defecto NO debe volver a funcionar
        assertNull(usuarioService.login("admin", "admin123"),
                "Reiniciar la BD no debe restablecer la contraseña de admin a admin123");

        Usuario adminActualizado = usuarioService.login("admin", "NuevaClaveSegura#2026");
        assertNotNull(adminActualizado, "El admin debe poder autenticarse con su nueva contraseña tras reiniciar");
        assertFalse(adminActualizado.isDebeCambiarPassword(),
                "Después de cambiar la contraseña, debe_cambiar_password debe quedar en false");
    }
}
