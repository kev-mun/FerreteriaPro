package com.ferreteria.ferreteriapro.dao;

import com.ferreteria.ferreteriapro.DatabaseConnection;
import com.ferreteria.ferreteriapro.model.Venta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class VentaDAO {

    private static final Logger log = LoggerFactory.getLogger(VentaDAO.class);

    public VentaDAO() {
        try (Connection conn = DatabaseConnection.getConnection();
                Statement stmt = conn.createStatement()) {

            // Verificación y creación de columnas necesarias
            try {
                stmt.execute("ALTER TABLE ventas ADD COLUMN costo_unitario REAL DEFAULT 0");
            } catch (SQLException ignored) {
            }
            try {
                stmt.execute("ALTER TABLE ventas ADD COLUMN estado TEXT DEFAULT 'ACTIVA'");
            } catch (SQLException ignored) {
            }
            try {
                stmt.execute("ALTER TABLE historico_ventas ADD COLUMN estado TEXT DEFAULT 'ACTIVA'");
            } catch (SQLException ignored) {
            }

            // Tabla de notificaciones para auditoría
            stmt.execute("CREATE TABLE IF NOT EXISTS notificaciones (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "mensaje TEXT, " +
                    "fecha DATETIME DEFAULT CURRENT_TIMESTAMP)");

        } catch (SQLException e) {
            log.error("Error al inicializar/migrar tabla ventas", e);
        }
    }

    public void guardar(Venta v) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            guardar(conn, v);
        }
    }

    public void guardar(Connection conn, Venta v) throws SQLException {
        String sql = "INSERT INTO ventas (fecha, producto_codigo, producto_nombre, cantidad, total, metodo_pago, costo_unitario, usuario_nombre, estado, cliente_id, cliente_nombre) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVA', ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, v.getFecha());
            pstmt.setString(2, v.getProductoCodigo());
            pstmt.setString(3, v.getProductoNombre());
            pstmt.setInt(4, v.getCantidad());
            pstmt.setDouble(5, v.getTotal());
            pstmt.setString(6, v.getMetodoPago());
            pstmt.setDouble(7, v.getCostoUnitario());
            pstmt.setString(8, v.getUsuarioNombre());
            if (v.getClienteId() != null) {
                pstmt.setInt(9, v.getClienteId());
                pstmt.setString(10, v.getClienteNombre());
            } else {
                pstmt.setNull(9, Types.INTEGER);
                pstmt.setNull(10, Types.VARCHAR);
            }
            pstmt.executeUpdate();
        }
    }

    private void ejecutarUpdate(String sql, Object... params) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                pstmt.setObject(i + 1, params[i]);
            }
            pstmt.executeUpdate();
        }
    }

    public List<Venta> listarTodo() throws SQLException {
        List<Venta> lista = new ArrayList<>();
        String sql = "SELECT * FROM ventas ORDER BY id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                lista.add(new Venta(
                        rs.getInt("id"),
                        rs.getString("fecha"),
                        rs.getString("producto_codigo"),
                        rs.getString("producto_nombre"),
                        rs.getInt("cantidad"),
                        rs.getDouble("total"),
                        rs.getString("metodo_pago"),
                        rs.getDouble("costo_unitario"),
                        rs.getString("usuario_nombre"),
                        rs.getString("estado"),
                        rs.getObject("cliente_id") != null ? rs.getInt("cliente_id") : null,
                        rs.getString("cliente_nombre")));
            }
        }
        return lista;
    }

    // --- MÉTODOS REQUERIDOS POR INVENTARIOSERVICE ---

    public void archivarVentas(List<Venta> ventas) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                archivarVentas(conn, ventas);
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    public void archivarVentas(Connection conn, List<Venta> ventas) throws SQLException {
        if (ventas == null || ventas.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO historico_ventas (fecha, producto_codigo, producto_nombre, cantidad, total, metodo_pago, costo_unitario, usuario_nombre, estado, cliente_id, cliente_nombre) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            for (Venta v : ventas) {
                pstmt.setString(1, v.getFecha());
                pstmt.setString(2, v.getProductoCodigo());
                pstmt.setString(3, v.getProductoNombre());
                pstmt.setInt(4, v.getCantidad());
                pstmt.setDouble(5, v.getTotal());
                pstmt.setString(6, v.getMetodoPago());
                pstmt.setDouble(7, v.getCostoUnitario());
                pstmt.setString(8, v.getUsuarioNombre());
                pstmt.setString(9, v.getEstado() != null ? v.getEstado() : "ACTIVA");
                if (v.getClienteId() != null) {
                    pstmt.setInt(10, v.getClienteId());
                    pstmt.setString(11, v.getClienteNombre());
                } else {
                    pstmt.setNull(10, Types.INTEGER);
                    pstmt.setNull(11, Types.VARCHAR);
                }
                pstmt.addBatch();
            }
            pstmt.executeBatch();
        }
    }

    public void limpiarVentas() throws SQLException {
        ejecutarUpdate("DELETE FROM ventas");
    }

    public void limpiarVentas(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM ventas");
        }
    }

    public List<Venta> obtenerVentasPorMes(String mesAno) throws SQLException {
        List<Venta> lista = new ArrayList<>();
        String sql = "SELECT * FROM (" +
                "  SELECT id, fecha, producto_codigo, producto_nombre, cantidad, total, metodo_pago, costo_unitario, usuario_nombre, estado, cliente_id, cliente_nombre FROM ventas "
                +
                "  UNION ALL " +
                "  SELECT id, fecha, producto_codigo, producto_nombre, cantidad, total, metodo_pago, costo_unitario, usuario_nombre, estado, cliente_id, cliente_nombre FROM historico_ventas "
                +
                ") AS combinadas " +
                "WHERE fecha LIKE ? " +
                "ORDER BY fecha DESC";

        try (Connection conn = DatabaseConnection.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, mesAno + "%");
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    lista.add(new Venta(
                            rs.getInt("id"),
                            rs.getString("fecha"),
                            rs.getString("producto_codigo"),
                            rs.getString("producto_nombre"),
                            rs.getInt("cantidad"),
                            rs.getDouble("total"),
                            rs.getString("metodo_pago"),
                            rs.getDouble("costo_unitario"),
                            rs.getString("usuario_nombre"),
                            rs.getString("estado"),
                            rs.getObject("cliente_id") != null ? rs.getInt("cliente_id") : null,
                            rs.getString("cliente_nombre")));
                }
            }
        }
        return lista;
    }

    public boolean revertirVenta(Venta v) {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Marcar como ANULADA
                String sqlAnular = "UPDATE ventas SET estado = 'ANULADA' WHERE id = ?";
                try (PreparedStatement psAnular = conn.prepareStatement(sqlAnular)) {
                    psAnular.setInt(1, v.getId());
                    psAnular.executeUpdate();
                }

                // 2. Devolver stock
                String sqlStock = "UPDATE productos SET stock = stock + ? WHERE codigo = ?";
                try (PreparedStatement psStock = conn.prepareStatement(sqlStock)) {
                    psStock.setInt(1, v.getCantidad());
                    psStock.setString(2, v.getProductoCodigo());
                    psStock.executeUpdate();
                }

                // 3. Notificación
                String sqlNotif = "INSERT INTO notificaciones (mensaje) VALUES (?)";
                try (PreparedStatement psNotif = conn.prepareStatement(sqlNotif)) {
                    psNotif.setString(1,
                            "Venta #" + v.getId() + " (" + v.getProductoNombre() + ") anulada. Stock devuelto.");
                    psNotif.executeUpdate();
                }

                // 4. Si fue a crédito, restar del saldo del cliente
                if ("Crédito".equalsIgnoreCase(v.getMetodoPago()) && v.getClienteId() != null) {
                    String sqlSaldo = "UPDATE clientes SET saldo_pendiente = saldo_pendiente - ? WHERE id = ?";
                    try (PreparedStatement psSaldo = conn.prepareStatement(sqlSaldo)) {
                        psSaldo.setDouble(1, v.getTotal());
                        psSaldo.setInt(2, v.getClienteId());
                        psSaldo.executeUpdate();
                    }
                }

                conn.commit();
                return true;
            } catch (SQLException e) {
                log.error("Error al revertir venta id={}", v.getId(), e);
                conn.rollback();
                return false;
            }
        } catch (SQLException e) {
            log.error("Error de conexión al revertir venta id={}", v.getId(), e);
            return false;
        }
    }
}