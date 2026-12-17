package com.ferreteria.ferreteriapro.service;

import com.ferreteria.ferreteriapro.AppPaths;
import com.ferreteria.ferreteriapro.DatabaseConnection;
import com.ferreteria.ferreteriapro.dao.AbonoDAO;
import com.ferreteria.ferreteriapro.dao.CierreCajaDAO;
import com.ferreteria.ferreteriapro.dao.VentaDAO;
import com.ferreteria.ferreteriapro.model.Abono;
import com.ferreteria.ferreteriapro.model.CierreCaja;
import com.ferreteria.ferreteriapro.model.Venta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CajaService {

    private static final Logger log = LoggerFactory.getLogger(CajaService.class);

    private final VentaDAO ventaDAO = new VentaDAO();
    private final AbonoDAO abonoDAO = new AbonoDAO();
    private final CierreCajaDAO cierreCajaDAO = new CierreCajaDAO();

    public static class ResumenCierre {
        private final String fecha;
        private final List<Venta> ventas;
        private final double totalVentas;
        private final double totalCostos;
        private final double ganancia;
        private final double efectivo;
        private final double transferencia;
        private final double credito;
        private final double totalAbonosEfectivo;
        private final double totalAbonosTransferencia;
        private final double baseInicial;
        private final double efectivoEsperado;
        private final double baseSiguiente;

        public ResumenCierre(String fecha, List<Venta> ventas, double totalVentas, double totalCostos,
                             double efectivo, double transferencia, double credito,
                             double totalAbonosEfectivo, double totalAbonosTransferencia,
                             double baseInicial, double baseSiguiente) {
            this.fecha = fecha;
            this.ventas = ventas;
            this.totalVentas = totalVentas;
            this.totalCostos = totalCostos;
            this.ganancia = totalVentas - totalCostos;
            this.efectivo = efectivo;
            this.transferencia = transferencia;
            this.credito = credito;
            this.totalAbonosEfectivo = totalAbonosEfectivo;
            this.totalAbonosTransferencia = totalAbonosTransferencia;
            this.baseInicial = baseInicial;
            this.efectivoEsperado = baseInicial + efectivo;
            this.baseSiguiente = baseSiguiente;
        }

        public String getFecha() { return fecha; }
        public List<Venta> getVentas() { return ventas; }
        public double getTotalVentas() { return totalVentas; }
        public double getTotalCostos() { return totalCostos; }
        public double getGanancia() { return ganancia; }
        public double getEfectivo() { return efectivo; }
        public double getTransferencia() { return transferencia; }
        public double getCredito() { return credito; }
        public double getTotalAbonosEfectivo() { return totalAbonosEfectivo; }
        public double getTotalAbonosTransferencia() { return totalAbonosTransferencia; }
        public double getBaseInicial() { return baseInicial; }
        public double getEfectivoEsperado() { return efectivoEsperado; }
        public double getBaseSiguiente() { return baseSiguiente; }
        public double getEfectivoRetirado() { return efectivoEsperado - baseSiguiente; }
    }

    public boolean esTurnoDeDiaAnterior(CierreCaja turno) {
        if (turno == null || turno.getFecha() == null || turno.getFecha().isBlank()) {
            return false;
        }
        String hoy = LocalDate.now().toString();
        return !turno.getFecha().startsWith(hoy);
    }

    public ResumenCierre calcularResumen(String fechaTurno, double baseInicial) throws Exception {
        List<Venta> todas = ventaDAO.listarTodo();
        double totalV = 0, totalC = 0, efectivo = 0, transferencia = 0, credito = 0;

        for (Venta v : todas) {
            if ("ANULADA".equals(v.getEstado())) {
                continue;
            }
            totalV += v.getTotal();
            totalC += (v.getCostoUnitario() * v.getCantidad());
            if ("Efectivo".equalsIgnoreCase(v.getMetodoPago())) {
                efectivo += v.getTotal();
            } else if ("Transferencia".equalsIgnoreCase(v.getMetodoPago())) {
                transferencia += v.getTotal();
            } else if ("Crédito".equalsIgnoreCase(v.getMetodoPago())) {
                credito += v.getTotal();
            }
        }

        List<Abono> abonosDia = abonoDAO.listarPorFecha(fechaTurno, fechaTurno);
        double totalAbonosEf = 0;
        double totalAbonosTr = 0;
        for (Abono a : abonosDia) {
            if ("Efectivo".equalsIgnoreCase(a.getMetodoPago())) {
                totalAbonosEf += a.getMonto();
                efectivo += a.getMonto();
            } else {
                totalAbonosTr += a.getMonto();
                transferencia += a.getMonto();
            }
        }

        return new ResumenCierre(fechaTurno, todas, totalV, totalC, efectivo, transferencia, credito,
                totalAbonosEf, totalAbonosTr, baseInicial, baseInicial);
    }

    public ResumenCierre cerrarCaja(String fechaTurno, double baseInicial, double baseSiguiente) throws Exception {
        return cerrarCaja(null, fechaTurno, baseInicial, baseSiguiente);
    }

    public ResumenCierre cerrarCaja(Integer turnoId, String fechaTurno, double baseInicial, double baseSiguiente)
            throws Exception {
        if (baseSiguiente < 0) {
            throw new IllegalArgumentException("La base siguiente no puede ser negativa.");
        }

        ResumenCierre calculado = calcularResumen(fechaTurno, baseInicial);
        ResumenCierre resumenFinal = new ResumenCierre(
                fechaTurno,
                calculado.getVentas(),
                calculado.getTotalVentas(),
                calculado.getTotalCostos(),
                calculado.getEfectivo(),
                calculado.getTransferencia(),
                calculado.getCredito(),
                calculado.getTotalAbonosEfectivo(),
                calculado.getTotalAbonosTransferencia(),
                baseInicial,
                baseSiguiente
        );

        CierreCaja cierre = new CierreCaja(
                turnoId != null ? turnoId : 0,
                fechaTurno,
                resumenFinal.getTotalVentas(),
                resumenFinal.getTotalCostos(),
                resumenFinal.getGanancia(),
                resumenFinal.getEfectivo(),
                resumenFinal.getTransferencia(),
                "CERRADO",
                baseInicial,
                baseSiguiente
        );

        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            ventaDAO.archivarVentas(conn, resumenFinal.getVentas());
            ventaDAO.limpiarVentas(conn);
            cierreCajaDAO.guardar(conn, cierre);

            conn.commit();
            log.info("Cierre de caja completado para fecha {}. Ventas: {}, BaseInicial: {}, BaseSiguiente: {}, Retiro: {}",
                    fechaTurno, resumenFinal.getTotalVentas(), baseInicial, baseSiguiente, resumenFinal.getEfectivoRetirado());
            return resumenFinal;
        } catch (Exception e) {
            log.error("Error al cerrar caja para fecha {}", fechaTurno, e);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    log.error("Error durante rollback de cierre de caja", rollbackEx);
                }
            }
            throw e;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {
                }
            }
        }
    }

    public File generarArchivoCierre(ResumenCierre resumen) throws IOException {
        File carpeta = AppPaths.getReportesDir("cierres_diarios");
        File archivo = new File(carpeta, "cierre_" + resumen.getFecha() + ".txt");

        Map<String, Integer> cantPorProducto = new HashMap<>();
        Map<String, Double> totalPorProducto = new HashMap<>();

        for (Venta v : resumen.getVentas()) {
            if ("ANULADA".equals(v.getEstado())) {
                continue;
            }
            String nom = v.getProductoNombre() != null
                    ? v.getProductoNombre()
                    : "Desconocido (" + v.getProductoCodigo() + ")";
            cantPorProducto.put(nom, cantPorProducto.getOrDefault(nom, 0) + v.getCantidad());
            totalPorProducto.put(nom, totalPorProducto.getOrDefault(nom, 0.0) + v.getTotal());
        }

        try (PrintWriter out = new PrintWriter(new FileWriter(archivo))) {
            out.println("==================================================");
            out.println("          FERRETERÍA - CIERRE DE CAJA             ");
            out.println("==================================================");
            out.println("Fecha y Hora: "
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            out.println("Transacciones: " + resumen.getVentas().size());
            out.println("--------------------------------------------------");
            out.println(String.format("%-28s %6s %13s", "PRODUCTO", "CANT.", "TOTAL ($)"));
            out.println("--------------------------------------------------");

            for (String pNom : cantPorProducto.keySet()) {
                out.println(String.format("%-28.28s %6d %13s",
                        pNom,
                        cantPorProducto.get(pNom),
                        String.format("%,.0f", totalPorProducto.get(pNom))));
            }

            out.println("==================================================");
            out.println("               RESUMEN FINANCIERO                 ");
            out.println("--------------------------------------------------");
            out.println(String.format("%-25s %24s", "Ventas Totales (Bruto):", "$ " + String.format("%,.0f", resumen.getTotalVentas())));
            out.println(String.format("%-25s %24s", "Ventas a Crédito (Fiado):", "$ " + String.format("%,.0f", resumen.getCredito())));
            out.println(String.format("%-25s %24s", "Costo de Mercancía:", "$ " + String.format("%,.0f", resumen.getTotalCostos())));
            out.println(String.format("%-25s %24s", "UTILIDAD NETA:", "$ " + String.format("%,.0f", resumen.getGanancia())));
            out.println("--------------------------------------------------");
            out.println("           DESGLOSE POR MÉTODO DE PAGO            ");
            out.println("          (Incluye Ventas Contado y Abonos)       ");
            out.println("--------------------------------------------------");
            out.println(String.format("%-25s %24s", "Total Abonos Recaudados:",
                    "$ " + String.format("%,.0f", (resumen.getTotalAbonosEfectivo() + resumen.getTotalAbonosTransferencia()))));
            out.println("--------------------------------------------------");
            out.println("               CUENTAS DE EFECTIVO                ");
            out.println("--------------------------------------------------");
            out.println(String.format("%-25s %24s", "Base Inicial (Mañana):", "$ " + String.format("%,.0f", resumen.getBaseInicial())));
            out.println(String.format("%-25s %24s", "Efectivo Recaudado Hoy:", "$ " + String.format("%,.0f", resumen.getEfectivo())));
            out.println(String.format("%-25s %24s", "Efectivo Esperado Total:", "$ " + String.format("%,.0f", resumen.getEfectivoEsperado())));
            out.println(String.format("%-25s %24s", "Base Dejada (Mañana):", "$ " + String.format("%,.0f", resumen.getBaseSiguiente())));
            out.println(String.format("%-25s %24s", "EFECTIVO RETIRADO:", "$ " + String.format("%,.0f", resumen.getEfectivoRetirado())));
            out.println("--------------------------------------------------");
            out.println(String.format("%-25s %24s", "Total en Bancos (Trans.):", "$ " + String.format("%,.0f", resumen.getTransferencia())));
            out.println("==================================================");
            out.println("        Cierre generado correctamente             ");
            out.println("==================================================");
        }

        return archivo;
    }
}
