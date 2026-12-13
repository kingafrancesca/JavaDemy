package pl.javademy.client.auth;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.model.Student;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/**
 * Zarządza zapisem i odczytem profili użytkowników na dysku.
 * Każdy użytkownik przechowywany jest w osobnym pliku JSON w katalogu {@link AppPaths#usersDir()}.
 */
public class ProfileManager
{
    private final Gson gson;
    private final Path usersDir;

    /** Tworzy instancję ProfileManager i inicjalizuje folder na profile użytkowników. */
    public ProfileManager()
    {
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.usersDir = AppPaths.usersDir();
        createDirectoryIfNotExists();
    }

    private void createDirectoryIfNotExists()
    {
        try {
            Files.createDirectories(usersDir);
        }
        catch (IOException e) {
            throw new RuntimeException("Nie można utworzyć folderu na profile użytkowników", e);
        }
    }

    /**
     * Zapisuje profil użytkownika do pliku JSON.
     * Plik nazwany jest loginem użytkownika.
     *
     * @param student użytkownik do zapisania
     */
    public void saveStudent(Student student)
    {
        Path filePath = userFile(student.getLogin());
        try (Writer writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
            gson.toJson(student, writer);
        }
        catch (IOException e) {
            throw new RuntimeException("Nie można zapisać profilu użytkownika: " + student.getLogin(), e);
        }
    }

    /**
     * Wczytuje profil użytkownika z pliku JSON
     *
     * @param login login użytkownika do wczytania
     * @return obiekt Student lub null, jeśli profil nie istnieje
     */
    public Student loadStudent(String login) {
        Path filePath = userFile(login);
        if (!Files.exists(filePath)) return null;
        try (Reader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
            return gson.fromJson(reader, Student.class);
        }
        catch (IOException e) {
            throw new RuntimeException("Nie można wczytać profilu użytkownika: " + login, e);
        }
    }

    /**
     * Sprawdza, czy użytkownik o podanym loginie już istnieje
     *
     * @param login login do sprawdzenia
     * @return true, jeśli użytkownik istnieje
     */
    public boolean studentExists(String login) {
        return Files.exists(userFile(login));
    }

    private Path userFile(String login)
    {
        return usersDir.resolve(login + ".json");
    }
}