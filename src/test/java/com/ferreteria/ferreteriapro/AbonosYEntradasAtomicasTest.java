package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.model.Abono;
import com.ferreteria.ferreteriapro.model.Cliente;
import com.ferreteria.ferreteriapro.model.EntradaInventario;
import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.service.InventarioService;
import com.ferreteria.ferreteriapro.service.VentaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

public class AbonosYEntradasAtomicasTest {

    @TempDir
    Path tempDir;

    private InventarioService inventarioService;
    private VentaService ventaService;

    @BeforeEach
    void setUp() {
        System.setProperty("ferreteria.app.dir", tempDir.toAbsolutePath().toString());
        System.clearProperty("ferreteria.db.path");
        DatabaseConnection.inicializarBaseDeDatos();
        inventarioService = new InventarioService();
        ventaService = new VentaService();
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("ferreteria.app.dir");
        System.clearProperty("ferreteria.db.path");
    }

    private int contar(String tabla) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tabla)) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    @Test
    void siFallaActualizacionSaldoClienteNoQuedaAbono() throws Exception {
        Cliente c = new Cliente("9001", "Cliente Prueba", "3000000000");
        c.setSaldoPendiente(50000);
        ventaService.registrarCliente(c);
        Cliente guardado = ventaService.obtenerClientes().get(0);

        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TRIGGER trg_fail_update_cliente BEFORE UPDATE ON clientes BEGIN SELECT RAISE(ABORT, 'Fallo simulado saldo'); END;");
        }

        assertThrows(Exception.class, () ->
                ventaService.registrarAbono(new Abono(guardado.getId(), 20000, "2026-12-03 11:00:00", "Efectivo", "Admin")));

        assertEquals(0, contar("abonos_credito"), "No debe quedar registro en abonos_credito si falla actualizar saldo");
        assertEquals(50000, ventaService.obtenerClientes().get(0).getSaldoPendiente(), 0.001);
    }

    @Test
    void siFallaActualizacionStockNoQuedaEntrada() throws Exception {
        inventarioService.registrarProducto(new Producto("ART-001", "Martillo", 10000, 15000, 10));

        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TRIGGER trg_fail_update_prod BEFORE UPDATE ON productos BEGIN SELECT RAISE(ABORT, 'Fallo simulado stock'); END;");
        }

        assertThrows(Exception.class, () ->
                inventarioService.registrarEntradaInventario(
                        new EntradaInventario("ART-001", 5, 10000, "2026-12-03", "Genérico", "Admin"), 15000, false));

        assertEquals(0, contar("entradas_inventario"), "No debe quedar entrada si falla actualización de stock");
        assertEquals(10, inventarioService.obtenerProductos().get(0).getStock());
    }

    @Test
    void siFallaAjusteStockAlEditarEntradaNoSeModificaLaEntrada() throws Exception {
        inventarioService.registrarProducto(new Producto("ART-001", "Martillo", 10000, 15000, 10));
        inventarioService.registrarEntradaInventario(
                new EntradaInventario("ART-001", 5, 10000, "2026-12-03", "Genérico", "Admin"), 15000, false);

        EntradaInventario original = inventarioService.obtenerEntradas().get(0);
        assertEquals(15, inventarioService.obtenerProductos().get(0).getStock());

        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TRIGGER trg_fail_update_prod_edit BEFORE UPDATE ON productos BEGIN SELECT RAISE(ABORT, 'Fallo simulado stock edit'); END;");
        }

        EntradaInventario editada = new EntradaInventario(
                original.getId(), "ART-001", 9, 11000, "2026-12-03", "Genérico", "Admin");

        assertThrows(Exception.class, () ->
                inventarioService.editarEntradaInventario(editada, original.getCantidad()));

        EntradaInventario despues = inventarioService.obtenerEntradas().get(0);
        assertEquals(5, despues.getCantidad(), "La cantidad de la entrada debe revertirse si falla el ajuste de stock");
        assertEquals(10000, despues.getCostoUnitario(), 0.001);
        assertEquals(15, inventarioService.obtenerProductos().get(0).getStock());
    }
}
