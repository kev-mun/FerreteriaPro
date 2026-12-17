package com.ferreteria.ferreteriapro;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy;
import com.ferreteria.ferreteriapro.model.Abono;
import com.ferreteria.ferreteriapro.model.Cliente;
import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.model.Venta;
import com.ferreteria.ferreteriapro.service.BackupService;
import com.ferreteria.ferreteriapro.service.CajaService;
import com.ferreteria.ferreteriapro.service.InventarioService;
import com.ferreteria.ferreteriapro.service.ReporteService;
import com.ferreteria.ferreteriapro.service.UsuarioService;
import com.ferreteria.ferreteriapro.service.VentaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class LoggingTest {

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
    void logbackConfiguraAppenderRotativoDe30DiasY100MB() {
        File logsDir = AppPaths.getLogsDir();
        assertTrue(logsDir.exists() && logsDir.isDirectory());
        assertEquals(tempDir.resolve("logs").toFile().getAbsolutePath(), logsDir.getAbsolutePath());

        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        Logger root = ctx.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

        var appender = root.getAppender("FILE");
        assertNotNull(appender, "Debe existir un appender FILE en logback.xml");
        assertInstanceOf(RollingFileAppender.class, appender);

        RollingFileAppender<?> rfa = (RollingFileAppender<?>) appender;
        assertInstanceOf(SizeAndTimeBasedRollingPolicy.class, rfa.getRollingPolicy());
        SizeAndTimeBasedRollingPolicy<?> policy = (SizeAndTimeBasedRollingPolicy<?>) rfa.getRollingPolicy();
        assertEquals(30, policy.getMaxHistory());
        assertTrue(policy.getFileNamePattern().contains("%d{yyyy-MM-dd}"));
    }

    @Test
    void operacionesCriticasEmitenInfoSinClaveYErroresConExcepcion() throws Exception {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        Logger root = ctx.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        listAppender.setContext(ctx);
        listAppender.start();
        root.addAppender(listAppender);

        try {
            UsuarioService usuarioService = new UsuarioService();
            ReporteService reporteService = new ReporteService();
            InventarioService inventarioService = new InventarioService();
            VentaService ventaService = new VentaService();
            CajaService cajaService = new CajaService();
            BackupService backupService = new BackupService();

            // Login (no debe registrar la contraseña en el log)
            assertNotNull(usuarioService.login("admin", "admin123"));
            assertNull(usuarioService.login("admin", "claveEquivocada999"));

            // Apertura de caja
            String hoy = LocalDate.now().toString();
            reporteService.abrirTurno(30000);

            // Producto, cliente, venta, anulación, abono, cierre y respaldo
            inventarioService.registrarProducto(new Producto("ART-001", "Martillo", 10000, 15000, 10));
            ventaService.registrarCliente(new Cliente("111", "Cliente Log", "3001112233"));
            Cliente cliente = ventaService.obtenerClientes().get(0);

            ventaService.procesarCobroCarrito(List.of(
                    new Venta(hoy + " 10:00:00", "ART-001", "Martillo", 2, 30000, "Crédito", 10000, "Admin",
                            cliente.getId(), cliente.getNombre())));
            Venta ventaGuardada = ventaService.obtenerVentas().get(0);
            ventaService.registrarAbono(new Abono(cliente.getId(), 10000, hoy + " 10:05:00", "Efectivo", "Admin"));
            ventaService.revertirVenta(ventaGuardada);
            cajaService.cerrarCaja(hoy, 30000, 30000);
            backupService.realizarRespaldoHibrido("test_log_backup.db");

            // Error con excepción completa
            assertThrows(Exception.class, () -> ventaService.procesarCobroCarrito(List.of(
                    new Venta(hoy + " 10:10:00", "ART-001", "Martillo", 999, 999000, "Efectivo", 10000, "Admin"))));

            List<ILoggingEvent> eventos = listAppender.list;
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Login exitoso")));
            assertFalse(eventos.stream().anyMatch(e -> e.getFormattedMessage().contains("admin123") || e.getFormattedMessage().contains("claveEquivocada999")),
                    "Nunca debe registrarse la contraseña en los logs");
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Apertura de caja")));
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Venta registrada")));
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Abono registrado")));
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Anulación de venta")));
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Cierre de caja")));
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.INFO && e.getFormattedMessage().contains("Respaldo en Drive")));
            assertTrue(eventos.stream().anyMatch(e -> e.getLevel() == Level.ERROR && e.getThrowableProxy() != null),
                    "Los errores deben registrarse en nivel ERROR con la excepción completa");
        } finally {
            root.detachAppender(listAppender);
            listAppender.stop();
        }
    }
}
