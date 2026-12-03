package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.dao.CierreCajaDAO;
import com.ferreteria.ferreteriapro.model.CierreCaja;
import com.ferreteria.ferreteriapro.service.CajaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

public class TurnoHuerfanoTest {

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
    void turnoAbiertoAyerSeDetectaHoyComoAbiertoYPendienteDeCierre() throws Exception {
        String ayer = LocalDate.now().minusDays(1).toString();
        CierreCajaDAO dao = new CierreCajaDAO();

        // Insertar turno abierto con fecha de ayer
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO cierres_caja (fecha, total_ventas, total_costos, ganancia, efectivo, transferencia, estado, base_inicial, base_siguiente, fecha_cierre) " +
                             "VALUES (?, 0, 0, 0, 0, 0, 'ABIERTO', 40000, 40000, NULL)")) {
            ps.setString(1, ayer);
            ps.executeUpdate();
        }

        CierreCaja turnoAbierto = dao.obtenerTurnoAbierto();
        assertNotNull(turnoAbierto, "Un turno abierto ayer debe detectarse hoy como abierto");
        assertEquals(ayer, turnoAbierto.getFecha());
        assertEquals("ABIERTO", turnoAbierto.getEstado());

        CajaService cajaService = new CajaService();
        assertTrue(cajaService.esTurnoDeDiaAnterior(turnoAbierto),
                "Debe identificarse como turno de un día anterior pendiente de cierre");

        // No debe permitir abrir un turno nuevo hoy mientras exista el turno huérfano
        assertThrows(Exception.class, () -> dao.abrirTurno(30000),
                "No debe abrir turno nuevo mientras haya un turno huérfano sin cerrar");

        // Cerrar el turno huérfano y luego sí permitir abrir el de hoy
        cajaService.cerrarCaja(turnoAbierto.getId(), turnoAbierto.getFecha(), turnoAbierto.getBaseInicial(), 40000);
        assertNull(dao.obtenerTurnoAbierto(), "Después de cerrar el turno huérfano no debe quedar ninguno abierto");

        assertDoesNotThrow(() -> dao.abrirTurno(40000));
        CierreCaja turnoHoy = dao.obtenerTurnoAbierto();
        assertNotNull(turnoHoy);
        assertEquals(LocalDate.now().toString(), turnoHoy.getFecha());
        assertFalse(cajaService.esTurnoDeDiaAnterior(turnoHoy));
    }
}
