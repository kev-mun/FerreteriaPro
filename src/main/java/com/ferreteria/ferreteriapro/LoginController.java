package com.ferreteria.ferreteriapro;

import com.ferreteria.ferreteriapro.model.Usuario;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class LoginController {

    private static final Logger log = LoggerFactory.getLogger(LoginController.class);

    @FXML
    private TextField txtUsuario;
    @FXML
    private PasswordField txtPassword;
    @FXML
    private Label lblMensaje;
    @FXML
    private Label lblVersion;

    private final com.ferreteria.ferreteriapro.service.UsuarioService usuarioService = new com.ferreteria.ferreteriapro.service.UsuarioService();

    @FXML
    public void initialize() {
        if (lblVersion != null) {
            lblVersion.setText(VersionInfo.getVersionEtiqueta());
        }
    }

    @FXML
    protected void onLoginClick() {
        String user = txtUsuario.getText().trim();
        String pass = txtPassword.getText().trim();

        if (user.isEmpty() || pass.isEmpty()) {
            lblMensaje.setText("Por favor complete todos los campos.");
            return;
        }

        try {
            Usuario u = usuarioService.login(user, pass);
            if (u != null) {
                if (u.isDebeCambiarPassword() && !solicitarCambioPasswordObligatorio(u, pass)) {
                    lblMensaje.setText("Debe cambiar la contraseña inicial para ingresar.");
                    return;
                }
                Session.setCurrentUser(u);
                abrirVentanaPrincipal();
            } else {
                lblMensaje.setText("Usuario o contraseña incorrectos.");
            }
        } catch (Exception e) {
            lblMensaje.setText("Error al conectar con la base de datos.");
            log.error("Error durante el proceso de login para usuario={}", user, e);
        }
    }

    private boolean solicitarCambioPasswordObligatorio(Usuario u, String claveActual) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Cambio de Contraseña Obligatorio");
        dialog.setHeaderText("Por seguridad, debe cambiar su contraseña inicial antes de continuar.");

        ButtonType btnGuardar = new ButtonType("Actualizar Contraseña", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnGuardar, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 40, 10, 10));

        PasswordField txtNueva = new PasswordField();
        txtNueva.setPromptText("Nueva contraseña");
        PasswordField txtConfirmar = new PasswordField();
        txtConfirmar.setPromptText("Confirmar contraseña");
        Label lblError = new Label();
        lblError.setStyle("-fx-text-fill: #dc2626;");

        grid.add(new Label("Nueva contraseña:"), 0, 0);
        grid.add(txtNueva, 1, 0);
        grid.add(new Label("Confirmar:"), 0, 1);
        grid.add(txtConfirmar, 1, 1);
        grid.add(lblError, 0, 2, 2, 1);

        dialog.getDialogPane().setContent(grid);

        Button btOk = (Button) dialog.getDialogPane().lookupButton(btnGuardar);
        btOk.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String nueva = txtNueva.getText().trim();
            String conf = txtConfirmar.getText().trim();
            if (nueva.length() < 4) {
                lblError.setText("La contraseña debe tener al menos 4 caracteres.");
                event.consume();
            } else if (!nueva.equals(conf)) {
                lblError.setText("Las contraseñas no coinciden.");
                event.consume();
            } else if (nueva.equals(claveActual)) {
                lblError.setText("La nueva contraseña debe ser diferente a la inicial.");
                event.consume();
            }
        });

        dialog.setResultConverter(btn -> btn == btnGuardar ? txtNueva.getText().trim() : null);

        Optional<String> result = dialog.showAndWait();
        if (result.isPresent()) {
            try {
                usuarioService.cambiarPassword(u.getId(), result.get());
                u.setDebeCambiarPassword(false);
                return true;
            } catch (Exception e) {
                lblMensaje.setText("No se pudo actualizar la contraseña: " + e.getMessage());
            }
        }
        return false;
    }

    private void abrirVentanaPrincipal() {
        try {
            Stage stage = (Stage) txtUsuario.getScene().getWindow();
            FXMLLoader fxmlLoader = new FXMLLoader(HelloApplication.class.getResource("hello-view.fxml"));
            Scene scene = new Scene(fxmlLoader.load(), 1000, 750);

            stage.setTitle("Ferretería - " + Session.getCurrentUser().getNombre());
            stage.setScene(scene);
            stage.centerOnScreen();
        } catch (Exception e) {
            lblMensaje.setText("Error al cargar la interfaz principal.");
            log.error("Error al cargar la interfaz principal hello-view.fxml", e);
        }
    }
}
