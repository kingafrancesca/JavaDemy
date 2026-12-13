package pl.javademy.client.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.app.TempAppHome;
import pl.javademy.client.model.AttemptLog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Testy zapisu i odczytu historii prób przez {@link DataStorage}. */
@ExtendWith(TempAppHome.class)
class AttemptStorageTest
{
    private DataStorage storage;

    @BeforeEach
    void create()
    {
        storage = new DataStorage();
    }

    private static void assertSameAttempt(AttemptLog expected, AttemptLog actual)
    {
        assertEquals(expected.exerciseId(), actual.exerciseId());
        assertEquals(expected.correct(), actual.correct());
        assertArrayEquals(expected.detectedErrorTags(), actual.detectedErrorTags());
        assertEquals(expected.errorMessage(), actual.errorMessage());
    }

    @Test
    @DisplayName("Konstruktor tworzy katalog historii prób w AppPaths")
    void constructorCreatesAttemptsDirectory()
    {
        assertTrue(Files.isDirectory(AppPaths.attemptsDir()));
    }

    @Test
    @DisplayName("Brak historii zwraca pustą listę, nie null")
    void unknownLoginReturnsEmptyList()
    {
        List<AttemptLog> attempts = storage.loadAttempts("nikt");
        assertNotNull(attempts);
        assertTrue(attempts.isEmpty());
    }

    @Test
    @DisplayName("Zapisane próby wczytują się bez zmian")
    void attemptsRoundTrip()
    {
        List<AttemptLog> attempts = List.of(
                new AttemptLog("q-intro-1", true, new String[0], null),
                new AttemptLog("c-loops-2", false, new String[]{"syntax", "null-pointer"}, "Linia 3: ';' expected"));
        storage.saveAttempts("kinga", attempts);

        List<AttemptLog> loaded = storage.loadAttempts("kinga");
        assertEquals(attempts.size(), loaded.size());
        for (int i = 0; i < attempts.size(); i++) assertSameAttempt(attempts.get(i), loaded.get(i));
    }

    @Test
    @DisplayName("Polskie znaki w komunikacie błędu przetrwają zapis w UTF-8")
    void polishCharactersSurvive() throws IOException
    {
        String message = "Zażółć gęślą jaźń – błąd w linii 5";
        storage.saveAttempts("kinga", List.of(new AttemptLog("q-1", false, new String[0], message)));
        assertEquals(message, storage.loadAttempts("kinga").getFirst().errorMessage());
        String file = Files.readString(AppPaths.attemptsDir().resolve("kinga_attempts.json"), StandardCharsets.UTF_8);
        assertTrue(file.contains("Zażółć"));
    }

    @Test
    @DisplayName("Plik prób ma nazwę <login>_attempts.json w katalogu AppPaths")
    void attemptsFileLocation()
    {
        storage.saveAttempts("ala", List.of(new AttemptLog("q-1", true, new String[0], null)));
        assertTrue(Files.isRegularFile(AppPaths.attemptsDir().resolve("ala_attempts.json")));
    }

    @Test
    @DisplayName("Ponowny zapis nadpisuje poprzednią historię")
    void saveOverwrites()
    {
        storage.saveAttempts("kinga", List.of(
                new AttemptLog("a", true, new String[0], null),
                new AttemptLog("b", false, new String[0], null)));
        storage.saveAttempts("kinga", List.of(new AttemptLog("c", true, new String[0], null)));
        List<AttemptLog> loaded = storage.loadAttempts("kinga");
        assertEquals(1, loaded.size());
        assertEquals("c", loaded.getFirst().exerciseId());
    }

    @Test
    @DisplayName("Historie różnych użytkowników są od siebie niezależne")
    void usersAreIsolated()
    {
        storage.saveAttempts("ala", List.of(new AttemptLog("a", true, new String[0], null)));
        storage.saveAttempts("ola", List.of(new AttemptLog("b", false, new String[0], null)));
        assertEquals("a", storage.loadAttempts("ala").getFirst().exerciseId());
        assertEquals("b", storage.loadAttempts("ola").getFirst().exerciseId());
    }

    @Test
    @DisplayName("Pusta lista zapisuje się i wczytuje jako pusta lista")
    void emptyListRoundTrip()
    {
        storage.saveAttempts("kinga", List.of());
        assertTrue(storage.loadAttempts("kinga").isEmpty());
    }

    @Test
    @DisplayName("Nowa instancja DataStorage widzi dane zapisane przez poprzednią")
    void dataSurvivesNewInstance()
    {
        storage.saveAttempts("kinga", List.of(new AttemptLog("q-9", true, new String[0], null)));
        assertEquals("q-9", new DataStorage().loadAttempts("kinga").getFirst().exerciseId());
    }
}
