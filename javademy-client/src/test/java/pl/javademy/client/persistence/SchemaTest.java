package pl.javademy.client.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.sql.*;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testy schematu V1: zapis i odczyt w każdej tabeli, ograniczenia CHECK i UNIQUE,
 * klucze obce z kaskadowym usuwaniem oraz wspólne kolumny synchronizacji.
 */
class SchemaTest
{
    private static final List<String> SYNCED = List.of("attempt", "lesson_progress", "flashcard_state", "note", "favorite", "setting");
    private static final String USER = "u-1";
    private static final String DEVICE = "d-1";

    @TempDir
    Path dir;

    private Database db;
    private Connection c;

    @BeforeEach
    void open() throws SQLException
    {
        db = Database.open(dir.resolve("schema.db"));
        c = db.connection();
        insertAccount(USER, "kinga@example.com");
    }

    @AfterEach
    void close() throws SQLException
    {
        db.close();
    }

    private void insertAccount(String userId, String email) throws SQLException
    {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO local_account (user_id, email, display_name, created_at) VALUES (?, ?, 'Kinga', 1)")) {
            ps.setString(1, userId);
            ps.setString(2, email);
            ps.executeUpdate();
        }
    }

    private void exec(String sql, Object... params) throws SQLException
    {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
        }
    }

    private long count(String sql, Object... params) throws SQLException
    {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static String id()
    {
        return UUID.randomUUID().toString();
    }

    private void insertAttempt(String userId, String kind, int correct, Long duration) throws SQLException
    {
        exec("INSERT INTO attempt (id, user_id, updated_at, device_id, exercise_id, kind, correct, duration_ms, created_at) VALUES (?, ?, 1, ?, 'q-1', ?, ?, ?, 1)",
                id(), userId, DEVICE, kind, correct, duration);
    }

    private void insertSyncedRow(String table, String userId) throws SQLException
    {
        switch (table) {
            case "attempt" -> insertAttempt(userId, "QUIZ", 1, 100L);
            case "lesson_progress" -> exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id) VALUES (?, ?, 1, ?, ?)", id(), userId, DEVICE, id());
            case "flashcard_state" -> exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, due_date) VALUES (?, ?, 1, ?, ?, '2026-12-14')", id(), userId, DEVICE, id());
            case "note" -> exec("INSERT INTO note (id, user_id, updated_at, device_id, title) VALUES (?, ?, 1, ?, 'T')", id(), userId, DEVICE);
            case "favorite" -> exec("INSERT INTO favorite (id, user_id, updated_at, device_id, exercise_id) VALUES (?, ?, 1, ?, ?)", id(), userId, DEVICE, id());
            case "setting" -> exec("INSERT INTO setting (id, user_id, updated_at, device_id, key, value) VALUES (?, ?, 1, ?, ?, 'v')", id(), userId, DEVICE, id());
            default -> fail(table);
        }
    }

    private Set<String> columns(String table) throws SQLException
    {
        Set<String> result = new HashSet<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) result.add(rs.getString("name"));
        }
        return result;
    }

    @ParameterizedTest
    @ValueSource(strings = {"attempt", "lesson_progress", "flashcard_state", "note", "favorite", "setting"})
    @DisplayName("Tabela synchronizowana ma kolumny id, user_id, updated_at, device_id, deleted, dirty")
    void syncedTablesHaveSyncColumns(String table) throws SQLException
    {
        assertTrue(columns(table).containsAll(Set.of("id", "user_id", "updated_at", "device_id", "deleted", "dirty")), table);
    }

    @ParameterizedTest
    @ValueSource(strings = {"attempt", "lesson_progress", "flashcard_state", "note", "favorite", "setting"})
    @DisplayName("Nowy wiersz synchronizowany ma domyślnie deleted = 0 i dirty = 1")
    void syncedDefaults(String table) throws SQLException
    {
        insertSyncedRow(table, USER);
        assertEquals(1, count("SELECT COUNT(*) FROM " + table + " WHERE deleted = 0 AND dirty = 1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"attempt", "lesson_progress", "flashcard_state", "note", "favorite", "setting"})
    @DisplayName("Kolumny deleted i dirty przyjmują tylko 0 albo 1")
    void syncedFlagsAreBoolean(String table) throws SQLException
    {
        insertSyncedRow(table, USER);
        assertThrows(SQLException.class, () -> exec("UPDATE " + table + " SET deleted = 2"));
        assertThrows(SQLException.class, () -> exec("UPDATE " + table + " SET dirty = -1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"attempt", "lesson_progress", "flashcard_state", "note", "favorite", "setting"})
    @DisplayName("Wiersz dla nieistniejącego konta jest odrzucany (klucz obcy)")
    void foreignKeyIsEnforced(String table)
    {
        assertThrows(SQLException.class, () -> insertSyncedRow(table, "nie-ma-konta"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"attempt", "lesson_progress", "flashcard_state", "note", "favorite", "setting"})
    @DisplayName("Tabela synchronizowana ma częściowy indeks na wierszach dirty (outbox)")
    void dirtyIndexExists(String table) throws SQLException
    {
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = ? AND sql LIKE '%WHERE dirty = 1%'",
                "idx_" + table + "_dirty"));
    }

    @Test
    @DisplayName("Usunięcie konta usuwa kaskadowo jego wiersze ze wszystkich tabel synchronizowanych")
    void deletingAccountCascades() throws SQLException
    {
        insertAccount("u-2", "inny@example.com");
        for (String table : SYNCED) {
            insertSyncedRow(table, USER);
            insertSyncedRow(table, "u-2");
        }
        exec("DELETE FROM local_account WHERE user_id = ?", USER);
        for (String table : SYNCED) {
            assertEquals(0, count("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?", USER), table);
            assertEquals(1, count("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?", "u-2"), table);
        }
    }

    @Test
    @DisplayName("local_account: zapis i odczyt wszystkich pól, kursor domyślnie 0")
    void localAccountRoundTrip() throws SQLException
    {
        byte[] verifier = {1, 2, 3}, salt = {4, 5, 6};
        exec("UPDATE local_account SET offline_verifier = ?, salt = ?, iterations = 600000, legacy_password_hash = 'abc', access_token = 'at', refresh_token = 'rt' WHERE user_id = ?",
                verifier, salt, USER);
        try (PreparedStatement ps = c.prepareStatement("SELECT * FROM local_account WHERE user_id = ?")) {
            ps.setString(1, USER);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("kinga@example.com", rs.getString("email"));
                assertEquals("Kinga", rs.getString("display_name"));
                assertArrayEquals(verifier, rs.getBytes("offline_verifier"));
                assertArrayEquals(salt, rs.getBytes("salt"));
                assertEquals(600000, rs.getInt("iterations"));
                assertEquals("abc", rs.getString("legacy_password_hash"));
                assertEquals("at", rs.getString("access_token"));
                assertEquals("rt", rs.getString("refresh_token"));
                assertEquals(0, rs.getLong("last_sync_cursor"));
            }
        }
    }

    @Test
    @DisplayName("local_account: e-mail jest unikalny bez względu na wielkość liter")
    void emailIsUniqueCaseInsensitive()
    {
        assertThrows(SQLException.class, () -> insertAccount("u-2", "KINGA@Example.com"));
    }

    @Test
    @DisplayName("local_account: ujemny kursor i niedodatnia liczba iteracji są odrzucane")
    void accountChecks()
    {
        assertThrows(SQLException.class, () -> exec("UPDATE local_account SET last_sync_cursor = -1"));
        assertThrows(SQLException.class, () -> exec("UPDATE local_account SET iterations = 0"));
    }

    @Test
    @DisplayName("attempt: zapis i odczyt, error_findings domyślnie '[]'")
    void attemptRoundTrip() throws SQLException
    {
        String attemptId = id();
        exec("INSERT INTO attempt (id, user_id, updated_at, device_id, exercise_id, kind, correct, answer, duration_ms, created_at) VALUES (?, ?, 5, ?, 'c-loops-2', 'CODE', 0, 'int x', 1500, 4)",
                attemptId, USER, DEVICE);
        try (PreparedStatement ps = c.prepareStatement("SELECT * FROM attempt WHERE id = ?")) {
            ps.setString(1, attemptId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("c-loops-2", rs.getString("exercise_id"));
                assertEquals("CODE", rs.getString("kind"));
                assertEquals(0, rs.getInt("correct"));
                assertEquals("int x", rs.getString("answer"));
                assertEquals("[]", rs.getString("error_findings"));
                assertEquals(1500, rs.getLong("duration_ms"));
                assertEquals(4, rs.getLong("created_at"));
                assertEquals(5, rs.getLong("updated_at"));
            }
        }
    }

    @Test
    @DisplayName("attempt: kind tylko QUIZ/CODE, correct tylko 0/1, czas nieujemny")
    void attemptChecks() throws SQLException
    {
        assertThrows(SQLException.class, () -> insertAttempt(USER, "OTHER", 1, 1L));
        assertThrows(SQLException.class, () -> insertAttempt(USER, "QUIZ", 2, 1L));
        assertThrows(SQLException.class, () -> insertAttempt(USER, "QUIZ", 1, -1L));
        insertAttempt(USER, "QUIZ", 1, null);
        assertEquals(1, count("SELECT COUNT(*) FROM attempt"));
    }

    @Test
    @DisplayName("attempt: identyfikator próby jest unikalny")
    void attemptIdIsUnique() throws SQLException
    {
        String attemptId = id();
        exec("INSERT INTO attempt (id, user_id, updated_at, device_id, exercise_id, kind, correct, created_at) VALUES (?, ?, 1, ?, 'q', 'QUIZ', 1, 1)", attemptId, USER, DEVICE);
        assertThrows(SQLException.class, () -> exec("INSERT INTO attempt (id, user_id, updated_at, device_id, exercise_id, kind, correct, created_at) VALUES (?, ?, 1, ?, 'q', 'QUIZ', 1, 1)", attemptId, USER, DEVICE));
    }

    @Test
    @DisplayName("lesson_progress: jeden wiersz na sekcję użytkownika, wynik quizu w [0, 1]")
    void lessonProgressConstraints() throws SQLException
    {
        exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id, completed, quiz_score) VALUES (?, ?, 1, ?, 'loops-4.1', 1, 0.75)", id(), USER, DEVICE);
        assertEquals(1, count("SELECT COUNT(*) FROM lesson_progress WHERE section_id = 'loops-4.1' AND completed = 1 AND quiz_score = 0.75"));
        assertThrows(SQLException.class, () -> exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id) VALUES (?, ?, 1, ?, 'loops-4.1')", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id, quiz_score) VALUES (?, ?, 1, ?, 's2', 1.5)", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id, quiz_score) VALUES (?, ?, 1, ?, 's3', -0.1)", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id, completed) VALUES (?, ?, 1, ?, 's4', 2)", id(), USER, DEVICE));
    }

    @Test
    @DisplayName("lesson_progress: ta sama sekcja u dwóch użytkowników jest dozwolona")
    void lessonProgressPerUser() throws SQLException
    {
        insertAccount("u-2", "inny@example.com");
        exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id) VALUES (?, ?, 1, ?, 's')", id(), USER, DEVICE);
        exec("INSERT INTO lesson_progress (id, user_id, updated_at, device_id, section_id) VALUES (?, ?, 1, ?, 's')", id(), "u-2", DEVICE);
        assertEquals(2, count("SELECT COUNT(*) FROM lesson_progress WHERE section_id = 's'"));
    }

    @Test
    @DisplayName("flashcard_state: wartości domyślne SM-2 i zapis stanu")
    void flashcardDefaults() throws SQLException
    {
        exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, due_date) VALUES (?, ?, 1, ?, 'card-1', '2026-12-14')", id(), USER, DEVICE);
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM flashcard_state WHERE card_id = 'card-1'")) {
            assertTrue(rs.next());
            assertEquals(2.5, rs.getDouble("easiness"), 1e-9);
            assertEquals(0, rs.getInt("interval_days"));
            assertEquals(0, rs.getInt("repetitions"));
            assertEquals("2026-12-14", rs.getString("due_date"));
            rs.getLong("last_review_at");
            assertTrue(rs.wasNull());
        }
    }

    @Test
    @DisplayName("flashcard_state: EF ≥ 1,3, liczby nieujemne, jedna karta na użytkownika")
    void flashcardChecks() throws SQLException
    {
        assertThrows(SQLException.class, () -> exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, easiness, due_date) VALUES (?, ?, 1, ?, 'a', 1.29, 'x')", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, interval_days, due_date) VALUES (?, ?, 1, ?, 'b', -1, 'x')", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, repetitions, due_date) VALUES (?, ?, 1, ?, 'c', -1, 'x')", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id) VALUES (?, ?, 1, ?, 'd')", id(), USER, DEVICE));
        exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, easiness, due_date) VALUES (?, ?, 1, ?, 'e', 1.3, 'x')", id(), USER, DEVICE);
        assertThrows(SQLException.class, () -> exec("INSERT INTO flashcard_state (id, user_id, updated_at, device_id, card_id, due_date) VALUES (?, ?, 1, ?, 'e', 'x')", id(), USER, DEVICE));
    }

    @Test
    @DisplayName("note: zapis z lekcją i bez lekcji, tytuł wymagany, treść domyślnie pusta")
    void noteRoundTrip() throws SQLException
    {
        exec("INSERT INTO note (id, user_id, updated_at, device_id, lesson_id, title, body) VALUES (?, ?, 1, ?, 'lesson-loops-1', 'Pętle', 'for i while')", id(), USER, DEVICE);
        exec("INSERT INTO note (id, user_id, updated_at, device_id, title) VALUES (?, ?, 1, ?, 'Ogólna')", id(), USER, DEVICE);
        assertEquals(1, count("SELECT COUNT(*) FROM note WHERE title = 'Pętle' AND body = 'for i while' AND lesson_id = 'lesson-loops-1'"));
        assertEquals(1, count("SELECT COUNT(*) FROM note WHERE title = 'Ogólna' AND body = '' AND lesson_id IS NULL"));
        assertThrows(SQLException.class, () -> exec("INSERT INTO note (id, user_id, updated_at, device_id) VALUES (?, ?, 1, ?)", id(), USER, DEVICE));
    }

    @Test
    @DisplayName("favorite: zadanie można dodać do ulubionych tylko raz")
    void favoriteIsUnique() throws SQLException
    {
        exec("INSERT INTO favorite (id, user_id, updated_at, device_id, exercise_id) VALUES (?, ?, 1, ?, 'q-1')", id(), USER, DEVICE);
        assertThrows(SQLException.class, () -> exec("INSERT INTO favorite (id, user_id, updated_at, device_id, exercise_id) VALUES (?, ?, 1, ?, 'q-1')", id(), USER, DEVICE));
    }

    @Test
    @DisplayName("setting: klucz unikalny dla użytkownika, wartość wymagana")
    void settingConstraints() throws SQLException
    {
        exec("INSERT INTO setting (id, user_id, updated_at, device_id, key, value) VALUES (?, ?, 1, ?, 'theme', 'dark')", id(), USER, DEVICE);
        assertThrows(SQLException.class, () -> exec("INSERT INTO setting (id, user_id, updated_at, device_id, key, value) VALUES (?, ?, 1, ?, 'theme', 'light')", id(), USER, DEVICE));
        assertThrows(SQLException.class, () -> exec("INSERT INTO setting (id, user_id, updated_at, device_id, key) VALUES (?, ?, 1, ?, 'lang')", id(), USER, DEVICE));
    }

    @Test
    @DisplayName("Polskie znaki są zapisywane i odczytywane bez zmian")
    void unicodeRoundTrip() throws SQLException
    {
        String text = "Zażółć gęślą jaźń ✓";
        exec("INSERT INTO note (id, user_id, updated_at, device_id, title, body) VALUES (?, ?, 1, ?, ?, ?)", id(), USER, DEVICE, text, text);
        try (PreparedStatement ps = c.prepareStatement("SELECT body FROM note WHERE title = ?")) {
            ps.setString(1, text);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(text, rs.getString(1));
            }
        }
    }

    @Test
    @DisplayName("Indeksy pomocnicze istnieją (historia prób, terminy fiszek)")
    void helperIndexesExist() throws SQLException
    {
        for (String name : List.of("idx_attempt_user_created", "idx_attempt_user_exercise", "idx_flashcard_state_due"))
            assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = ?", name), name);
    }
}
