package com.ferreteria.ferreteriapro.service;

import com.ferreteria.ferreteriapro.DatabaseConnection;
import com.ferreteria.ferreteriapro.dao.VentaDAO;
import com.ferreteria.ferreteriapro.dao.ClienteDAO;
import com.ferreteria.ferreteriapro.dao.AbonoDAO;
import com.ferreteria.ferreteriapro.model.Venta;
import com.ferreteria.ferreteriapro.model.Cliente;
import com.ferreteria.ferreteriapro.model.Abono;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

public class VentaService {
    private static final Logger log = LoggerFactory.getLogger(VentaService.class);
    private final VentaDAO ventaDAO = new VentaDAO();
    private final ClienteDAO clienteDAO = new ClienteDAO();
    private final AbonoDAO abonoDAO = new AbonoDAO();

    public void registrarVenta(Venta v) throws Exception {
        ventaDAO.guardar(v);
        // Sumar al saldo del cliente si es a crédito
        if ("Crédito".equalsIgnoreCase(v.getMetodoPago()) && v.getClienteId() != null) {
            clienteDAO.actualizarSaldo(v.getClienteId(), v.getTotal());
        }
        log.info("Venta registrada: producto={} cant={} total={} metodo={} usuario={}",
                v.getProductoCodigo(), v.getCantidad(), v.getTotal(), v.getMetodoPago(), v.getUsuarioNombre());
    }

    public void procesarCobroCarrito(List<Venta> ventas) throws Exception {
        if (ventas == null || ventas.isEmpty()) {
            throw new IllegalArgumentException("El carrito no puede estar vacío.");
        }

        String sqlDescontarStock = "UPDATE productos SET stock = stock - ? WHERE codigo = ? AND stock >= ?";
        String sqlSaldoCliente = "UPDATE clientes SET saldo_pendiente = saldo_pendiente + ? WHERE id = ?";

        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement psStock = conn.prepareStatement(sqlDescontarStock);
                 PreparedStatement psSaldo = conn.prepareStatement(sqlSaldoCliente)) {

                for (Venta v : ventas) {
                    if (v.getCantidad() <= 0) {
                        throw new IllegalArgumentException("La cantidad debe ser mayor a 0.");
                    }

                    psStock.setInt(1, v.getCantidad());
                    psStock.setString(2, v.getProductoCodigo());
                    psStock.setInt(3, v.getCantidad());
                    int filasStock = psStock.executeUpdate();
                    if (filasStock == 0) {
                        throw new Exception("Stock insuficiente para el producto: " + v.getProductoNombre());
                    }

                    ventaDAO.guardar(conn, v);

                    if ("Crédito".equalsIgnoreCase(v.getMetodoPago()) && v.getClienteId() != null) {
                        psSaldo.setDouble(1, v.getTotal());
                        psSaldo.setInt(2, v.getClienteId());
                        int filasCliente = psSaldo.executeUpdate();
                        if (filasCliente == 0) {
                            throw new Exception("Cliente no encontrado con ID: " + v.getClienteId());
                        }
                    }
                }
            }

            conn.commit();
            double totalCobro = ventas.stream().mapToDouble(Venta::getTotal).sum();
            Venta primera = ventas.get(0);
            log.info("Venta registrada en lote: items={} total={} metodo={} usuario={}",
                    ventas.size(), totalCobro, primera.getMetodoPago(), primera.getUsuarioNombre());
        } catch (Exception e) {
            log.error("Error procesando cobro del carrito ({} items)", ventas.size(), e);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    log.error("Error durante rollback de cobro", rollbackEx);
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

    public List<Venta> obtenerVentas() throws Exception {
        return ventaDAO.listarTodo();
    }

    public List<Venta> obtenerVentasPorMes(String mesAno) throws Exception {
        return ventaDAO.obtenerVentasPorMes(mesAno);
    }

    public boolean revertirVenta(Venta v) throws Exception {
        boolean exito = ventaDAO.revertirVenta(v);
        if (exito) {
            log.info("Anulación de venta completada: id={} producto={} cant={} total={}",
                    v.getId(), v.getProductoCodigo(), v.getCantidad(), v.getTotal());
        } else {
            log.warn("No se pudo anular la venta id={}", v.getId());
        }
        return exito;
    }

    public void archivarVentasYReiniciar(List<Venta> ventas) throws Exception {
        ventaDAO.archivarVentas(ventas);
        ventaDAO.limpiarVentas();
    }

    // --- GESTIÓN DE CARTERA (CLIENTES Y ABONOS) ---

    public void registrarCliente(Cliente c) throws Exception {
        if (c.getNombre() == null || c.getNombre().trim().isEmpty()) {
            throw new Exception("El nombre del cliente es obligatorio.");
        }
        clienteDAO.insertar(c);
    }

    public void editarCliente(Cliente c) throws Exception {
        if (c.getNombre() == null || c.getNombre().trim().isEmpty()) {
            throw new Exception("El nombre del cliente es obligatorio.");
        }
        clienteDAO.actualizar(c);
    }

    public List<Cliente> obtenerClientes() throws Exception {
        return clienteDAO.listarTodo();
    }

    public List<Cliente> buscarClientes(String termino) throws Exception {
        return clienteDAO.buscar(termino);
    }

    public void registrarAbono(Abono a) throws Exception {
        if (a.getMonto() <= 0) {
            throw new Exception("El abono debe ser mayor a 0.");
        }
        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            abonoDAO.insertar(conn, a);
            int filas = clienteDAO.actualizarSaldo(conn, a.getClienteId(), -a.getMonto());
            if (filas == 0) {
                throw new Exception("Cliente no encontrado con ID: " + a.getClienteId());
            }

            conn.commit();
            log.info("Abono registrado: clienteId={} monto={} metodo={} usuario={}",
                    a.getClienteId(), a.getMonto(), a.getMetodoPago(), a.getUsuarioNombre());
        } catch (Exception e) {
            log.error("Error al registrar abono para clienteId={}", a.getClienteId(), e);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    log.error("Error durante rollback de abono", rollbackEx);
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

    public List<Abono> obtenerAbonosPorCliente(int clienteId) throws Exception {
        return abonoDAO.listarPorCliente(clienteId);
    }

    public List<Abono> obtenerAbonosPorFecha(String fechaInicio, String fechaFin) throws Exception {
        return abonoDAO.listarPorFecha(fechaInicio, fechaFin);
    }
}
