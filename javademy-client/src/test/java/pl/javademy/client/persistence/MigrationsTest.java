package pl.javademy.client.persistence;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Testy wczytywania migracji, sum kontrolnych i dzielenia skryptów SQL: {@link Migrations}. */
class MigrationsTest
{
    @Test
    @DisplayName("Lista skryptów nie jest pusta, a nazwy mają format V<n>__<opis>.sql")
    void scriptNamesAreValid()
    {
        assertFalse(Migrations.SCRIPTS.isEmpty());
        Pattern name = Pattern.compile("V\\d+__\\w+\\.sql");
        for (String s : Migrations.SCRIPTS) assertTrue(name.matcher(s).matches(), s);
    }

    @Test
    @DisplayName("load: kolejne wersje od 1, niepusta treść, suma kontrolna zgodna z treścią")
    void loadReturnsConsecutiveVersions()
    {
        List<Migrations.Migration> all = Migrations.load();
        assertEquals(Migrations.SCRIPTS.size(), all.size());
        for (int i = 0; i < all.size(); i++) {
            Migrations.Migration m = all.get(i);
            assertEquals(i + 1, m.version());
            assertFalse(m.description().isBlank());
            assertFalse(m.sql().isBlank());
            assertEquals(Migrations.checksum(m.sql()), m.checksum());
        }
        assertEquals("init", all.getFirst().description());
    }

    @Test
    @DisplayName("Suma kontrolna: 64 znaki szesnastkowe, stała dla tej samej treści, inna dla innej")
    void checksumIsSha256Hex()
    {
        String a = Migrations.checksum("SELECT 1;");
        assertEquals(64, a.length());
        assertTrue(a.matches("[0-9a-f]{64}"));
        assertEquals(a, Migrations.checksum("SELECT 1;"));
        assertNotEquals(a, Migrations.checksum("SELECT 2;"));
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Migrations.checksum(""));
    }

    @Test
    @DisplayName("split: dzieli po średnikach i obcina białe znaki")
    void splitSimple()
    {
        assertEquals(List.of("CREATE TABLE a (x INT)", "CREATE TABLE b (y INT)"),
                Migrations.splitStatements("CREATE TABLE a (x INT);\n  CREATE TABLE b (y INT);\n"));
    }

    @Test
    @DisplayName("split: ostatnia instrukcja bez średnika też jest zwracana")
    void splitWithoutTrailingSemicolon()
    {
        assertEquals(List.of("SELECT 1", "SELECT 2"), Migrations.splitStatements("SELECT 1; SELECT 2"));
    }

    @Test
    @DisplayName("split: puste instrukcje i same białe znaki są pomijane")
    void splitSkipsEmpty()
    {
        assertEquals(List.of("SELECT 1"), Migrations.splitStatements(";;  ;\n SELECT 1 ;;\n"));
        assertTrue(Migrations.splitStatements("   \n").isEmpty());
        assertTrue(Migrations.splitStatements("").isEmpty());
    }

    @Test
    @DisplayName("split: średnik w napisie nie dzieli instrukcji, także z podwojonym apostrofem")
    void splitKeepsSemicolonInString()
    {
        assertEquals(List.of("INSERT INTO t VALUES ('a;b')", "SELECT 1"),
                Migrations.splitStatements("INSERT INTO t VALUES ('a;b'); SELECT 1;"));
        assertEquals(List.of("INSERT INTO t VALUES ('it''s; ok')"),
                Migrations.splitStatements("INSERT INTO t VALUES ('it''s; ok');"));
    }

    @Test
    @DisplayName("split: komentarze -- i /* */ są usuwane razem ze średnikami w nich")
    void splitRemovesComments()
    {
        String sql = """
                -- komentarz; ze średnikiem
                CREATE TABLE a (x INT); -- koniec; linii
                /* blok; komentarza
                   w dwóch liniach; */
                CREATE TABLE b (y INT);
                """;
        assertEquals(List.of("CREATE TABLE a (x INT)", "CREATE TABLE b (y INT)"), Migrations.splitStatements(sql));
    }

    @Test
    @DisplayName("split: myślnik i ukośnik pojedynczo nie są komentarzem")
    void splitSingleDashAndSlash()
    {
        assertEquals(List.of("SELECT 4 - 2", "SELECT 4 / 2"), Migrations.splitStatements("SELECT 4 - 2; SELECT 4 / 2;"));
    }

    @Test
    @DisplayName("split: niezamknięty komentarz blokowy kończy skrypt bez wyjątku")
    void splitUnterminatedBlockComment()
    {
        assertEquals(List.of("SELECT 1"), Migrations.splitStatements("SELECT 1; /* bez końca"));
    }

    @Test
    @DisplayName("Skrypt V1 dzieli się na instrukcje CREATE TABLE i CREATE INDEX")
    void v1SplitsIntoCreateStatements()
    {
        List<String> statements = Migrations.splitStatements(Migrations.load().getFirst().sql());
        assertFalse(statements.isEmpty());
        for (String s : statements) assertTrue(s.startsWith("CREATE TABLE") || s.startsWith("CREATE INDEX"), s);
    }
}
