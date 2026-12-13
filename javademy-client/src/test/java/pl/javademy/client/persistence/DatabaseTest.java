package pl.javademy.client.persistence;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.app.TempAppHome;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Testy otwierania bazy, migracji, transakcji i identyfikatora urządzenia: {@link Database}. */
class DatabaseTest
{
    private static long count(Connection c, String sql) throws SQLException
    {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static String text(Connection c, String sql) throws SQLException
    {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    @Test
    @DisplayName("open tworzy plik bazy razem z brakującymi katalogami")
    void openCreatesFileAndDirectories(@TempDir Path dir) throws SQLException
    {
        Path file = dir.resolve("a/b/c/javademy.db");
        try (Database db = Database.open(file)) {
            assertTrue(Files.exists(file));
            assertEquals(file.toAbsolutePath().normalize(), db.file());
        }
    }

    @Test
    @DisplayName("Po otwarciu schemat ma najnowszą wersję")
    void schemaIsMigratedToLatest(@TempDir Path dir) throws SQLException
    {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            assertEquals(Migrations.SCRIPTS.size(), db.schemaVersion());
            assertEquals(Migrations.SCRIPTS.size(), count(db.connection(), "SELECT COUNT(*) FROM schema_version"));
        }
    }

    @Test
    @DisplayName("Ponowne otwarcie nie stosuje migracji drugi raz i zachowuje dane")
    void reopenIsIdempotent(@TempDir Path dir) throws SQLException
    {
        Path file = dir.resolve("t.db");
        long appliedAt;
        try (Database db = Database.open(file)) {
            appliedAt = count(db.connection(), "SELECT applied_at FROM schema_version WHERE version = 1");
            db.connection().createStatement().execute("INSERT INTO app_meta (key, value) VALUES ('x', 'y')");
        }
        try (Database db = Database.open(file)) {
            assertEquals(Migrations.SCRIPTS.size(), count(db.connection(), "SELECT COUNT(*) FROM schema_version"));
            assertEquals(appliedAt, count(db.connection(), "SELECT applied_at FROM schema_version WHERE version = 1"));
            assertEquals("y", text(db.connection(), "SELECT value FROM app_meta WHERE key = 'x'"));
        }
    }

    @Test
    @DisplayName("Klucze obce są włączone, dziennik w trybie WAL, limit oczekiwania ustawiony")
    void pragmasAreSet(@TempDir Path dir) throws SQLException
    {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            assertEquals(1, count(db.connection(), "PRAGMA foreign_keys"));
            assertEquals("wal", text(db.connection(), "PRAGMA journal_mode").toLowerCase());
            assertEquals(Database.BUSY_TIMEOUT_MS, count(db.connection(), "PRAGMA busy_timeout"));
        }
    }

    @Test
    @DisplayName("Wszystkie tabele z sekcji 3.4 istnieją")
    void allTablesExist(@TempDir Path dir) throws SQLException
    {
        List<String> expected = List.of("app_meta", "local_account", "attempt", "lesson_progress",
                "flashcard_state", "note", "favorite", "setting", "schema_version");
        try (Database db = Database.open(dir.resolve("t.db"))) {
            for (String table : expected)
                assertEquals(1, count(db.connection(), "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = '" + table + "'"), table);
        }
    }

    @Test
    @DisplayName("Zmieniona treść zastosowanej migracji blokuje otwarcie bazy")
    void changedMigrationIsDetected(@TempDir Path dir) throws SQLException
    {
        Path file = dir.resolve("t.db");
        try (Database db = Database.open(file)) {
            db.connection().createStatement().execute("UPDATE schema_version SET checksum = 'inna' WHERE version = 1");
        }
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Database.open(file));
        assertTrue(e.getMessage().contains("V1"));
    }

    @Test
    @DisplayName("Baza nowsza niż aplikacja blokuje otwarcie")
    void newerSchemaIsRejected(@TempDir Path dir) throws SQLException
    {
        Path file = dir.resolve("t.db");
        try (Database db = Database.open(file)) {
            db.connection().createStatement().execute(
                    "INSERT INTO schema_version (version, description, checksum, applied_at) VALUES (999, 'z_przyszlosci', 'x', 0)");
        }
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Database.open(file));
        assertTrue(e.getMessage().contains("999"));
    }

    @Test
    @DisplayName("Błędna migracja jest wycofywana w całości, a poprawne przed nią zostają")
    void failedMigrationRollsBack(@TempDir Path dir) throws SQLException
    {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            Connection c = db.connection();
            List<Migrations.Migration> migrations = new java.util.ArrayList<>(Migrations.load());
            String good = "CREATE TABLE extra_ok (x INT);";
            String bad = "CREATE TABLE extra_bad (x INT); INSERT INTO nie_ma_takiej VALUES (1);";
            migrations.add(new Migrations.Migration(migrations.size() + 1, "ok", good, Migrations.checksum(good)));
            migrations.add(new Migrations.Migration(migrations.size() + 1, "bad", bad, Migrations.checksum(bad)));

            assertThrows(SQLException.class, () -> Migrations.migrate(c, migrations));
            assertEquals(1, count(c, "SELECT COUNT(*) FROM sqlite_master WHERE name = 'extra_ok'"));
            assertEquals(0, count(c, "SELECT COUNT(*) FROM sqlite_master WHERE name = 'extra_bad'"));
            assertEquals(migrations.size() - 1, Migrations.currentVersion(c));
            assertTrue(c.getAutoCommit());
        }
    }

    @Test
    @DisplayName("migrate na aktualnej bazie nic nie robi")
    void migrateOnCurrentSchemaDoesNothing(@TempDir Path dir) throws SQLException
    {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            assertEquals(0, Migrations.migrate(db.connection()));
        }
    }

    @Test
    @DisplayName("inTransaction zatwierdza zmiany po sukcesie")
    void transactionCommits(@TempDir Path dir) throws SQLException
    {
        Path file = dir.resolve("t.db");
        try (Database db = Database.open(file)) {
            int result = db.inTransaction(c -> c.createStatement().executeUpdate("INSERT INTO app_meta (key, value) VALUES ('k', 'v')"));
            assertEquals(1, result);
            assertTrue(db.connection().getAutoCommit());
        }
        try (Database db = Database.open(file)) {
            assertEquals("v", text(db.connection(), "SELECT value FROM app_meta WHERE key = 'k'"));
        }
    }

    @Test
    @DisplayName("inTransaction wycofuje wszystkie zmiany po wyjątku SQL i po wyjątku wykonania")
    void transactionRollsBack(@TempDir Path dir) throws SQLException
    {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            assertThrows(SQLException.class, () -> db.inTransaction(c -> {
                c.createStatement().executeUpdate("INSERT INTO app_meta (key, value) VALUES ('a', '1')");
                return c.createStatement().executeUpdate("INSERT INTO app_meta (key, value) VALUES ('a', '2')");
            }));
            assertThrows(IllegalStateException.class, () -> db.inTransaction(c -> {
                c.createStatement().executeUpdate("INSERT INTO app_meta (key, value) VALUES ('b', '1')");
                throw new IllegalStateException("przerwanie");
            }));
            assertEquals(0, count(db.connection(), "SELECT COUNT(*) FROM app_meta WHERE key IN ('a', 'b')"));
            assertTrue(db.connection().getAutoCommit());
        }
    }

    @Test
    @DisplayName("deviceId to UUID, stały po ponownym otwarciu i różny dla różnych baz")
    void deviceIdIsStableUuid(@TempDir Path dir) throws SQLException
    {
        String first, other;
        try (Database db = Database.open(dir.resolve("a.db"))) {
            first = db.deviceId();
            assertEquals(first, db.deviceId());
            assertEquals(first, UUID.fromString(first).toString());
        }
        try (Database db = Database.open(dir.resolve("a.db"))) {
            assertEquals(first, db.deviceId());
        }
        try (Database db = Database.open(dir.resolve("b.db"))) {
            other = db.deviceId();
        }
        assertNotEquals(first, other);
    }

    @Test
    @DisplayName("close zamyka połączenie i można go wywołać wielokrotnie")
    void closeIsIdempotent(@TempDir Path dir) throws SQLException
    {
        Database db = Database.open(dir.resolve("t.db"));
        db.close();
        assertTrue(db.connection().isClosed());
        assertDoesNotThrow(db::close);
    }

    @Test
    @DisplayName("Dwa połączenia do tego samego pliku widzą te same dane (WAL)")
    void twoConnectionsShareData(@TempDir Path dir) throws SQLException
    {
        Path file = dir.resolve("t.db");
        try (Database a = Database.open(file); Database b = Database.open(file)) {
            a.connection().createStatement().execute("INSERT INTO app_meta (key, value) VALUES ('z', '1')");
            assertEquals("1", text(b.connection(), "SELECT value FROM app_meta WHERE key = 'z'"));
        }
    }

    @Test
    @ExtendWith(TempAppHome.class)
    @DisplayName("openDefault używa pliku AppPaths.databaseFile()")
    void openDefaultUsesAppPaths() throws SQLException
    {
        try (Database db = Database.openDefault()) {
            assertEquals(AppPaths.databaseFile(), db.file());
            assertTrue(Files.exists(AppPaths.databaseFile()));
        }
    }

    @Test
    @DisplayName("open odrzuca null")
    void openRejectsNull()
    {
        assertThrows(NullPointerException.class, () -> Database.open(null));
    }
}
