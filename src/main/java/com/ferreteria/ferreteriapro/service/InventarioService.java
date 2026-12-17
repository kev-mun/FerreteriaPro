package com.ferreteria.ferreteriapro.service;

import com.ferreteria.ferreteriapro.DatabaseConnection;
import com.ferreteria.ferreteriapro.dao.ProductoDAO;
import com.ferreteria.ferreteriapro.dao.EntradaDAO;
import com.ferreteria.ferreteriapro.dao.ProveedorDAO;
import com.ferreteria.ferreteriapro.model.Producto;
import com.ferreteria.ferreteriapro.model.Venta;
import com.ferreteria.ferreteriapro.model.EntradaInventario;
import com.ferreteria.ferreteriapro.model.Proveedor;
import com.ferreteria.ferreteriapro.model.CierreCaja;
import com.ferreteria.ferreteriapro.model.Cliente;
import com.ferreteria.ferreteriapro.model.Abono;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

public class InventarioService {
    private static final Logger log = LoggerFactory.getLogger(InventarioService.class);
    private final ProductoDAO productoDAO = new ProductoDAO();
    private final EntradaDAO entradaDAO = new EntradaDAO();
    private final ProveedorDAO proveedorDAO = new ProveedorDAO();

    // Delegación a servicios especializados
    private final VentaService ventaService = new VentaService();
    private final ReporteService reporteService = new ReporteService();

    // --- LOGICA DE INVENTARIO Y CATALOGO ---

    public void registrarEntradaInventario(EntradaInventario e, double nuevoPrecio, boolean actualizarPrecio)
            throws Exception {
        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            entradaDAO.guardar(conn, e);

            int filas;
            if (actualizarPrecio) {
                String sql = "UPDATE productos SET stock = stock + ?, precio_venta = ? WHERE codigo = ? AND activo = 1";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, e.getCantidad());
                    ps.setDouble(2, nuevoPrecio);
                    ps.setString(3, e.getProductoCodigo());
                    filas = ps.executeUpdate();
                }
            } else {
                String sql = "UPDATE productos SET stock = stock + ? WHERE codigo = ? AND activo = 1";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, e.getCantidad());
                    ps.setString(2, e.getProductoCodigo());
                    filas = ps.executeUpdate();
                }
            }

            if (filas == 0) {
                throw new Exception("Producto no encontrado");
            }

            conn.commit();
            log.info("Entrada de inventario registrada: producto={} cant={} costo={} proveedor={}",
                    e.getProductoCodigo(), e.getCantidad(), e.getCostoUnitario(), e.getProveedor());
        } catch (Exception ex) {
            log.error("Error al registrar entrada de inventario para producto {}", e.getProductoCodigo(), ex);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    log.error("Error durante rollback de entrada de inventario", rollbackEx);
                }
            }
            throw ex;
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

    public void editarEntradaInventario(EntradaInventario nueva, int cantidadAnterior) throws Exception {
        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            int filasEntrada = entradaDAO.actualizar(conn, nueva);
            if (filasEntrada == 0) {
                throw new Exception("Registro de entrada no encontrado");
            }

            int diferencia = nueva.getCantidad() - cantidadAnterior;
            String sql = "UPDATE productos SET stock = stock + ? WHERE codigo = ? AND activo = 1";
            int filasProd;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, diferencia);
                ps.setString(2, nueva.getProductoCodigo());
                filasProd = ps.executeUpdate();
            }

            if (filasProd == 0) {
                throw new Exception("Producto no encontrado");
            }

            conn.commit();
            log.info("Entrada de inventario editada: id={} producto={} cantAnterior={} cantNueva={}",
                    nueva.getId(), nueva.getProductoCodigo(), cantidadAnterior, nueva.getCantidad());
        } catch (Exception ex) {
            log.error("Error al editar entrada de inventario id={}", nueva.getId(), ex);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    log.error("Error durante rollback de edición de entrada", rollbackEx);
                }
            }
            throw ex;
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

    public List<EntradaInventario> obtenerEntradas() throws Exception {
        return entradaDAO.listarTodo();
    }

    public List<Producto> obtenerProductos() throws Exception {
        return productoDAO.listarTodo();
    }

    public String generarSiguienteCodigo() throws Exception {
        int ultimoId = productoDAO.obtenerUltimoCodigoNumeric();
        return String.format("ART-%03d", ultimoId + 1);
    }

    public void registrarProducto(Producto p) throws Exception {
        validarProducto(p);
        productoDAO.guardar(p);
    }

    public void editarProducto(Producto p) throws Exception {
        validarProducto(p);
        productoDAO.actualizar(p);
    }

    public void eliminarProducto(String codigo) throws Exception {
        productoDAO.eliminar(codigo);
    }

    public List<Proveedor> obtenerProveedores() throws Exception {
        return proveedorDAO.listarTodo();
    }

    public void registrarProveedor(Proveedor p) throws Exception {
        proveedorDAO.guardar(p);
    }

    public void editarProveedor(Proveedor p) throws Exception {
        proveedorDAO.actualizar(p);
    }

    public void eliminarProveedor(int id) throws Exception {
        proveedorDAO.eliminar(id);
    }

    private void validarProducto(Producto p) throws Exception {
        if (p.getNombre() == null || p.getNombre().trim().isEmpty()) {
            throw new Exception("El nombre es obligatorio.");
        }
        if (p.getPrecioVenta() <= 0) {
            throw new Exception("El precio debe ser mayor a 0.");
        }
    }

    // --- DELEGADOS A VENTASERVICE ---

    public void registrarVenta(Venta v) throws Exception {
        ventaService.registrarVenta(v);
    }

    public void procesarCobroCarrito(List<Venta> ventas) throws Exception {
        ventaService.procesarCobroCarrito(ventas);
    }

    public List<Venta> obtenerVentas() throws Exception {
        return ventaService.obtenerVentas();
    }

    public List<Venta> obtenerVentasPorMes(String mesAno) throws Exception {
        return ventaService.obtenerVentasPorMes(mesAno);
    }

    public boolean revertirVenta(Venta v) throws Exception {
        return ventaService.revertirVenta(v);
    }

    public void archivarVentasYReiniciar(List<Venta> ventas) throws Exception {
        ventaService.archivarVentasYReiniciar(ventas);
    }

    public void registrarCliente(Cliente c) throws Exception {
        ventaService.registrarCliente(c);
    }

    public void editarCliente(Cliente c) throws Exception {
        ventaService.editarCliente(c);
    }

    public List<Cliente> obtenerClientes() throws Exception {
        return ventaService.obtenerClientes();
    }

    public List<Cliente> buscarClientes(String termino) throws Exception {
        return ventaService.buscarClientes(termino);
    }

    public void registrarAbono(Abono a) throws Exception {
        ventaService.registrarAbono(a);
    }

    public List<Abono> obtenerAbonosPorCliente(int clienteId) throws Exception {
        return ventaService.obtenerAbonosPorCliente(clienteId);
    }

    public List<Abono> obtenerAbonosPorFecha(String fechaInicio, String fechaFin) throws Exception {
        return ventaService.obtenerAbonosPorFecha(fechaInicio, fechaFin);
    }

    // --- DELEGADOS A REPORTESERVICE ---

    public String procesarCierreMensual() throws Exception {
        return reporteService.procesarCierreMensual();
    }

    public void registrarCierreCaja(CierreCaja c) throws Exception {
        reporteService.registrarCierreCaja(c);
    }

    public List<CierreCaja> obtenerCierres() throws Exception {
        return reporteService.obtenerCierres();
    }

    public CierreCaja obtenerUltimoCierre() throws Exception {
        return reporteService.obtenerUltimoCierre();
    }

    public CierreCaja obtenerTurnoAbierto() throws Exception {
        return reporteService.obtenerTurnoAbierto();
    }

    public CierreCaja obtenerUltimoCierreCerrado() throws Exception {
        return reporteService.obtenerUltimoCierreCerrado();
    }

    public void abrirTurno(double baseInicial) throws Exception {
        reporteService.abrirTurno(baseInicial);
    }
}
