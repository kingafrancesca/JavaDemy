package pl.javademy.client.app;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import pl.javademy.client.persistence.Database;
import pl.javademy.client.ui.LoginView;

import java.sql.SQLException;
import java.util.Objects;

/**
 * Punkt wejściowy aplikacji JavaDemy.
 * Otwiera lokalną bazę danych, inicjalizuje okno główne, ładuje czcionki
 * i przechodzi do widoku logowania.
 */
public class Main extends Application
{
    private Database database;

    /** Tworzy instancję aplikacji JavaDemy. */
    public Main() {}

    /**
     * Uruchamia aplikację JavaDemy.
     * Otwiera bazę danych, ładuje czcionki i wyświetla widok logowania.
     * Gdy bazy nie da się otworzyć, pokazuje komunikat i kończy działanie.
     *
     * @param stage główne okno
     */
    @Override
    public void start(Stage stage)
    {
        if (!openDatabase()) return;
        loadCustomFonts();

        stage.setTitle("JavaDemy");
        stage.setOnCloseRequest(_ -> { closeDatabase(); Platform.exit(); System.exit(0); });

        var iconUrl = getClass().getResourceAsStream("/images/logo.png");
        if (iconUrl != null) stage.getIcons().add(new javafx.scene.image.Image(iconUrl));

        showLoginView(stage);
        stage.show();
    }

    /**
     * Zamyka bazę danych przy zamykaniu aplikacji.
     */
    @Override
    public void stop()
    {
        closeDatabase();
    }

    private boolean openDatabase()
    {
        try {
            database = Database.openDefault();
            return true;
        }
        catch (SQLException | RuntimeException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("JavaDemy");
            alert.setHeaderText("Nie można otworzyć lokalnej bazy danych");
            alert.setContentText(e.getMessage());
            alert.showAndWait();
            Platform.exit();
            return false;
        }
    }

    private void closeDatabase()
    {
        if (database == null) return;
        try {
            database.close();
        }
        catch (SQLException e) {
            System.err.println("Błąd zamykania bazy danych: " + e.getMessage());
        }
    }

    private void showLoginView(Stage stage)
    {
        LoginView loginView = new LoginView(stage);
        Scene scene = new Scene(loginView.getView());
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/styles/styles.css")).toExternalForm()
        );

        stage.setResizable(true);
        stage.setMinWidth(800);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.setMaximized(true);
    }

    private void loadCustomFonts()
    {
        String[] fonts = {
                "/fonts/JetBrainsMono-Regular.ttf",
                "/fonts/JetBrainsMono-Bold.ttf",
                "/fonts/PlayfairDisplay-Regular.ttf",
                "/fonts/PlayfairDisplay-Bold.ttf"
        };
        for (String path : fonts) {
            try (var stream = getClass().getResourceAsStream(path)) {
                if (stream != null) {
                    javafx.scene.text.Font.loadFont(stream, 14);
                    System.out.println("Załadowano font: " + path);
                }
            }
            catch (Exception e) {
                System.out.println("Błąd ładowania " + path);
            }
        }
    }

    /** Główna metoda uruchamiająca aplikację.*/
    public static void main(String[] args) {
        launch(args);
    }
}
