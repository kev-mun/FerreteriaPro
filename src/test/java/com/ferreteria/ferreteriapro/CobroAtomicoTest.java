package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.model.Cliente;
import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.model.Venta;
import com.ferreteria.ferreteriapro.service.InventarioService;
import com.ferreteria.ferreteriapro.service.VentaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

public class CobroAtomicoTest {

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

    private int stockDe(String codigo) throws Exception {
        return inventarioService.obtenerProductos().stream()
                .filter(p -> p.getCodigo().equals(codigo))
                .findFirst()
                .orElseThrow()
                .getStock();
    }

    @Test
    void falloEnTercerItemRevierteTodoElCarrito() throws Exception {
        inventarioService.registrarProducto(new Producto("ART-001", "Martillo", 10000, 15000, 10));
        inventarioService.registrarProducto(new Producto("ART-002", "Destornillador", 5000, 8000, 10));
        inventarioService.registrarProducto(new Producto("ART-003", "Taladro", 100000, 150000, 1));

        Cliente cliente = new Cliente("123456", "Carlos Crédito", "3001234567");
        ventaService.registrarCliente(cliente);
        Cliente clienteGuardado = ventaService.obtenerClientes().get(0);

        List<Venta> carrito = List.of(
                new Venta("2026-12-03 10:00:00", "ART-001", "Martillo", 2, 30000, "Crédito", 10000, "Admin",
                        clienteGuardado.getId(), clienteGuardado.getNombre()),
                new Venta("2026-12-03 10:00:00", "ART-002", "Destornillador", 3, 24000, "Crédito", 5000, "Admin",
                        clienteGuardado.getId(), clienteGuardado.getNombre()),
                new Venta("2026-12-03 10:00:00", "ART-003", "Taladro", 5, 750000, "Crédito", 100000, "Admin",
                        clienteGuardado.getId(), clienteGuardado.getNombre())
        );

        Exception ex = assertThrows(Exception.class, () -> ventaService.procesarCobroCarrito(carrito));
        assertTrue(ex.getMessage().toLowerCase().contains("stock insuficiente"));

        assertEquals(10, stockDe("ART-001"), "El ítem 1 no debe descontarse si falla el ítem 3");
        assertEquals(10, stockDe("ART-002"), "El ítem 2 no debe descontarse si falla el ítem 3");
        assertEquals(1, stockDe("ART-003"), "El ítem 3 no debe quedar negativo");
        assertTrue(ventaService.obtenerVentas().isEmpty(), "No deben quedar ventas guardadas tras rollback");
        assertEquals(0.0, ventaService.obtenerClientes().get(0).getSaldoPendiente(), 0.001,
                "El saldo del cliente a crédito no debe alterarse tras rollback");
    }

    @Test
    void dosCobrosQueExcedenStockNoDejanStockNegativo() throws Exception {
        inventarioService.registrarProducto(new Producto("ART-010", "Cemento", 20000, 30000, 5));

        List<Venta> cobro1 = List.of(
                new Venta("2026-12-03 10:05:00", "ART-010", "Cemento", 3, 90000, "Efectivo", 20000, "Admin"));
        List<Venta> cobro2 = List.of(
                new Venta("2026-12-03 10:05:01", "ART-010", "Cemento", 4, 120000, "Efectivo", 20000, "Admin"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> task1 = () -> {
                try {
                    ventaService.procesarCobroCarrito(cobro1);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            };
            Callable<Boolean> task2 = () -> {
                try {
                    ventaService.procesarCobroCarrito(cobro2);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            };

            Future<Boolean> f1 = pool.submit(task1);
            Future<Boolean> f2 = pool.submit(task2);
            boolean r1 = f1.get();
            boolean r2 = f2.get();

            assertTrue(r1 ^ r2, "Solo uno de los dos cobros debe poder completarse; no ambos");
            int stockFinal = stockDe("ART-010");
            assertTrue(stockFinal >= 0, "El stock nunca debe quedar negativo");
            assertEquals(r1 ? 2 : 1, stockFinal);
            assertEquals(1, ventaService.obtenerVentas().size());
        } finally {
            pool.shutdownNow();
        }
    }
}
