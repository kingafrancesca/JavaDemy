package pl.javademy.client.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.app.TempAppHome;
import pl.javademy.client.model.Student;

import java.nio.file.Files;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Testy zapisu i odczytu profili użytkowników przez {@link ProfileManager}. */
@ExtendWith(TempAppHome.class)
class ProfileManagerTest
{
    private ProfileManager profiles;

    @BeforeEach
    void create()
    {
        profiles = new ProfileManager();
    }

    @Test
    @DisplayName("Konstruktor tworzy katalog profili w AppPaths")
    void constructorCreatesUsersDirectory()
    {
        assertTrue(Files.isDirectory(AppPaths.usersDir()));
    }

    @Test
    @DisplayName("Nieistniejący użytkownik: studentExists=false, loadStudent=null")
    void unknownUser()
    {
        assertFalse(profiles.studentExists("nikt"));
        assertNull(profiles.loadStudent("nikt"));
    }

    @Test
    @DisplayName("Po zapisie użytkownik istnieje, a plik leży w usersDir")
    void saveCreatesFile()
    {
        profiles.saveStudent(new Student("kinga", "hash", "Kinga"));
        assertTrue(profiles.studentExists("kinga"));
        assertTrue(Files.isRegularFile(AppPaths.usersDir().resolve("kinga.json")));
    }

    @Test
    @DisplayName("Zapis i odczyt zachowują wszystkie pola profilu")
    void studentRoundTrip()
    {
        Student s = new Student("kinga", "abc123", "Kinga Kinowska");
        s.completeStep("loops-4.1");
        s.completeStep("loops-4.2");
        s.updateQuizScore("loops-4.1", 0.75);
        s.addWeakExercise("q-loops-3");
        s.updateLoginStreak();
        profiles.saveStudent(s);

        Student loaded = profiles.loadStudent("kinga");
        assertNotNull(loaded);
        assertEquals("kinga", loaded.getLogin());
        assertEquals("abc123", loaded.getPasswordHash());
        assertEquals("Kinga Kinowska", loaded.getDisplayName());
        assertEquals(1, loaded.getLoginStreak());
        assertTrue(loaded.isStepCompleted("loops-4.1"));
        assertTrue(loaded.isStepCompleted("loops-4.2"));
        assertFalse(loaded.isStepCompleted("loops-4.3"));
        assertEquals(0.75, loaded.getQuizScore("loops-4.1"), 1e-9);
        assertEquals(Set.of("q-loops-3"), loaded.getWeakExerciseIds());
    }

    @Test
    @DisplayName("Polskie znaki w nazwie wyświetlanej przetrwają zapis")
    void polishDisplayName()
    {
        profiles.saveStudent(new Student("zosia", "h", "Zośka Żółć"));
        assertEquals("Zośka Żółć", profiles.loadStudent("zosia").getDisplayName());
    }

    @Test
    @DisplayName("Ponowny zapis nadpisuje profil")
    void saveOverwrites()
    {
        Student s = new Student("kinga", "h1", "Kinga");
        profiles.saveStudent(s);
        s.setDisplayName("K.");
        s.setPasswordHash("h2");
        profiles.saveStudent(s);
        Student loaded = profiles.loadStudent("kinga");
        assertEquals("K.", loaded.getDisplayName());
        assertEquals("h2", loaded.getPasswordHash());
    }

    @Test
    @DisplayName("Nowa instancja ProfileManager widzi profile zapisane wcześniej")
    void dataSurvivesNewInstance()
    {
        profiles.saveStudent(new Student("kinga", "h", "Kinga"));
        assertTrue(new ProfileManager().studentExists("kinga"));
    }

    @Test
    @DisplayName("Profile różnych użytkowników są niezależne")
    void usersAreIsolated()
    {
        profiles.saveStudent(new Student("ala", "h1", "Ala"));
        profiles.saveStudent(new Student("ola", "h2", "Ola"));
        assertEquals("Ala", profiles.loadStudent("ala").getDisplayName());
        assertEquals("Ola", profiles.loadStudent("ola").getDisplayName());
    }
}
