package com.ferreteria.ferreteriapro;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;

public class HelloApplication extends Application {
    private static final Logger log = LoggerFactory.getLogger(HelloApplication.class);

    @Override
    public void start(Stage stage) throws Exception {
        try {
            // 1. Inicializamos la base de datos primero
            // Si esto falla, el programa no debería intentar abrir la ventana
            DatabaseConnection.inicializarBaseDeDatos();

            // 2. Cargamos el archivo FXML del LOGIN primero
            FXMLLoader fxmlLoader = new FXMLLoader(HelloApplication.class.getResource("login-view.fxml"));

            // 3. Configuramos la escena con un tamaño adecuado para login
            Scene scene = new Scene(fxmlLoader.load(), 850, 650);

            // 4. Configuración visual de la ventana
            stage.setTitle("Sistema de Inventario - Ferretería");
            stage.setScene(scene);
            stage.setMinWidth(800); // Evitamos que la ventana se encoja demasiado
            stage.setMinHeight(600);

            // Cargar icono de la aplicación
            Image icon = new Image(getClass().getResourceAsStream("/com/ferreteria/ferreteriapro/icon.png"));
            stage.getIcons().add(icon);

            stage.show();

            log.info("Aplicación iniciada con éxito.");

        } catch (IllegalStateException e) {
            log.error("Error de migración o inicialización de base de datos", e);
            mostrarErrorCritico("Error de Base de Datos",
                    "No se pudo actualizar la base de datos. Se revirtieron los cambios para proteger sus datos.\n"
                            + "Si existía información previa, se guardó un respaldo en: "
                            + AppPaths.getPreMigracionBackupsDir().getAbsolutePath()
                            + "\n\nDetalle: " + e.getMessage());
        } catch (IOException e) {
            log.error("Error crítico: No se pudo cargar la interfaz inicial FXML", e);
            mostrarErrorCritico("Error de Interfaz", "No se pudo cargar la pantalla de inicio: " + e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al iniciar la aplicación", e);
            mostrarErrorCritico("Error Inesperado", "Ocurrió un error al iniciar la aplicación: " + e.getMessage());
        }
    }

    private void mostrarErrorCritico(String titulo, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    public static void main(String[] args) {
        launch();
    }
}