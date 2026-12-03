package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.dao.CierreCajaDAO;
import com.ferreteria.ferreteriapro.dao.VentaDAO;
import com.ferreteria.ferreteriapro.model.CierreCaja;
import com.ferreteria.ferreteriapro.model.EntradaInventario;
import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.model.Venta;
import com.ferreteria.ferreteriapro.service.CajaService;
import com.ferreteria.ferreteriapro.service.InventarioService;
import com.ferreteria.ferreteriapro.service.ReporteService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CierreAtomicoTest {

    @TempDir
    Path tempDir;

    private InventarioService inventarioService;
    private CajaService cajaService;
    private ReporteService reporteService;

    @BeforeEach
    void setUp() {
        System.setProperty("ferreteria.app.dir", tempDir.toAbsolutePath().toString());
        System.clearProperty("ferreteria.db.path");
        DatabaseConnection.inicializarBaseDeDatos();
        inventarioService = new InventarioService();
        cajaService = new CajaService();
        reporteService = new ReporteService();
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
    void siFallaBorradoDeVentasEnCierreCajaNoDuplicaHistoricoNiCierraTurno() throws Exception {
        String hoy = LocalDate.now().toString();
        inventarioService.registrarProducto(new Producto("ART-001", "Martillo", 10000, 15000, 10));
        inventarioService.abrirTurno(30000);

        VentaDAO ventaDAO = new VentaDAO();
        ventaDAO.guardar(new Venta(hoy + " 09:00:00", "ART-001", "Martillo", 2, 30000, "Efectivo", 10000, "Admin"));
        ventaDAO.guardar(new Venta(hoy + " 10:00:00", "ART-001", "Martillo", 1, 15000, "Transferencia", 10000, "Admin"));

        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TRIGGER trg_fail_delete_ventas BEFORE DELETE ON ventas BEGIN SELECT RAISE(ABORT, 'Fallo simulado al borrar ventas'); END;");
        }

        assertThrows(Exception.class, () -> cajaService.cerrarCaja(hoy, 30000, 30000));

        assertEquals(2, contar("ventas"), "Las ventas deben seguir en la tabla ventas tras rollback");
        assertEquals(0, contar("historico_ventas"), "No deben quedar ventas archivadas si falló el borrado");

        CierreCaja turno = new CierreCajaDAO().obtenerTurnoAbierto();
        assertNotNull(turno, "El turno debe seguir ABIERTO si falló el cierre");
        assertEquals("ABIERTO", turno.getEstado());

        // Quitar trigger y reintentar cierre exitoso
        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("DROP TRIGGER trg_fail_delete_ventas;");
        }

        CajaService.ResumenCierre resumen = cajaService.cerrarCaja(hoy, 30000, 35000);
        assertEquals(0, contar("ventas"), "ventas debe quedar vacía tras cierre exitoso");
        assertEquals(2, contar("historico_ventas"), "historico_ventas debe tener exactamente las 2 ventas sin duplicados");
        assertNull(new CierreCajaDAO().obtenerTurnoAbierto(), "El turno ya debe estar CERRADO");
        assertEquals(45000, resumen.getTotalVentas(), 0.001);
        assertEquals(25000, resumen.getEfectivoRetirado(), 0.001);
    }

    @Test
    void siFallaBorradoDeEntradasEnCierreMensualNoDuplicaHistoricoCompras() throws Exception {
        String hoy = LocalDate.now().toString();
        inventarioService.registrarProducto(new Producto("ART-001", "Martillo", 10000, 15000, 10));
        inventarioService.registrarEntradaInventario(
                new EntradaInventario("ART-001", 5, 9500, hoy, "Aceros S.A.", "Admin"), 15000, false);

        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TRIGGER trg_fail_delete_entradas BEFORE DELETE ON entradas_inventario BEGIN SELECT RAISE(ABORT, 'Fallo simulado al borrar entradas'); END;");
        }

        assertThrows(Exception.class, () -> reporteService.procesarCierreMensual());

        assertEquals(1, contar("entradas_inventario"), "La entrada debe seguir en entradas_inventario tras rollback");
        assertEquals(0, contar("historico_compras"), "No debe archivarse si falló el borrado");

        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("DROP TRIGGER trg_fail_delete_entradas;");
        }

        String pdfPath = reporteService.procesarCierreMensual();
        assertTrue(new File(pdfPath).exists());
        assertEquals(0, contar("entradas_inventario"));
        assertEquals(1, contar("historico_compras"));
    }
}
