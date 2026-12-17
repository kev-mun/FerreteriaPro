package com.ferreteria.ferreteriapro.service;

import com.ferreteria.ferreteriapro.dao.UsuarioDAO;
import com.ferreteria.ferreteriapro.model.Usuario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.List;

public class UsuarioService {
    private static final Logger log = LoggerFactory.getLogger(UsuarioService.class);
    private final UsuarioDAO usuarioDAO = new UsuarioDAO();

    public Usuario login(String username, String password) throws Exception {
        if (username == null || username.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            return null;
        }
        try {
            Usuario u = usuarioDAO.login(username, password);
            if (u != null) {
                log.info("Login exitoso: usuario={} rol={}", u.getUsuario(), u.getRol());
            } else {
                log.warn("Intento de login fallido para usuario={}", username);
            }
            return u;
        } catch (Exception e) {
            log.error("Error durante login del usuario={}", username, e);
            throw e;
        }
    }

    public List<Usuario> obtenerUsuarios() throws Exception {
        return usuarioDAO.listarTodo();
    }

    public void registrarUsuario(Usuario u, String passwordPlana) throws Exception {
        if (u.getUsuario() == null || u.getUsuario().trim().isEmpty()) {
            throw new Exception("El login de usuario es obligatorio.");
        }
        if (passwordPlana == null || passwordPlana.trim().isEmpty()) {
            throw new Exception("La contraseña es obligatoria.");
        }
        usuarioDAO.guardar(u, passwordPlana);
        log.info("Usuario registrado: usuario={} rol={}", u.getUsuario(), u.getRol());
    }

    public void editarUsuario(Usuario u, String nuevaPasswordPlana) throws Exception {
        if (u.getUsuario() == null || u.getUsuario().trim().isEmpty()) {
            throw new Exception("El login de usuario es obligatorio.");
        }
        usuarioDAO.actualizar(u, nuevaPasswordPlana);
        log.info("Usuario actualizado: id={} usuario={} rol={}", u.getId(), u.getUsuario(), u.getRol());
    }

    public void cambiarPassword(int usuarioId, String nuevaPasswordPlana) throws Exception {
        if (nuevaPasswordPlana == null || nuevaPasswordPlana.trim().isEmpty()) {
            throw new Exception("La nueva contraseña es obligatoria.");
        }
        usuarioDAO.cambiarPassword(usuarioId, nuevaPasswordPlana);
        log.info("Contraseña actualizada para usuarioId={}", usuarioId);
    }

    public void eliminarUsuario(int id) throws Exception {
        usuarioDAO.eliminar(id);
        log.info("Usuario eliminado: id={}", id);
    }
}
