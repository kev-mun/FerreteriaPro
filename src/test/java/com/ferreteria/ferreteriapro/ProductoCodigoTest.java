package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.service.InventarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class ProductoCodigoTest {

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
    void siguienteCodigoNoReutilizaUltimoEliminadoLogicamente() throws Exception {
        InventarioService service = new InventarioService();

        service.registrarProducto(new Producto(service.generarSiguienteCodigo(), "Prod 1", 1000, 1500, 5));
        service.registrarProducto(new Producto(service.generarSiguienteCodigo(), "Prod 2", 1000, 1500, 5));
        String cod3 = service.generarSiguienteCodigo();
        assertEquals("ART-003", cod3);
        service.registrarProducto(new Producto(cod3, "Prod 3", 1000, 1500, 5));

        // Soft-delete del último producto
        service.eliminarProducto("ART-003");

        String siguiente = service.generarSiguienteCodigo();
        assertEquals("ART-004", siguiente,
                "El siguiente código debe ser ART-004 aunque ART-003 haya sido eliminado lógicamente");

        assertDoesNotThrow(() ->
                service.registrarProducto(new Producto(siguiente, "Prod 4", 1000, 1500, 5)));
    }
}
