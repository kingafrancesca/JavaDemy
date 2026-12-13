package pl.javademy.client.app;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Testy wyznaczania katalogów danych przez {@link AppPaths}. */
class AppPathsTest
{
    private String previous;

    @BeforeEach
    void rememberProperty()
    {
        previous = System.getProperty(AppPaths.HOME_PROPERTY);
    }

    @AfterEach
    void restoreProperty()
    {
        if (previous == null) System.clearProperty(AppPaths.HOME_PROPERTY);
        else System.setProperty(AppPaths.HOME_PROPERTY, previous);
    }

    @Test
    @DisplayName("Bez właściwości katalogiem głównym jest ~/JavaDemy")
    void defaultRootIsJavaDemyInUserHome()
    {
        System.clearProperty(AppPaths.HOME_PROPERTY);
        Path expected = Path.of(System.getProperty("user.home"), "JavaDemy").toAbsolutePath().normalize();
        assertEquals(expected, AppPaths.root());
    }

    @Test
    @DisplayName("Pusta właściwość jest traktowana jak brak właściwości")
    void blankPropertyFallsBackToDefault()
    {
        System.setProperty(AppPaths.HOME_PROPERTY, "   ");
        assertEquals(Path.of(System.getProperty("user.home"), "JavaDemy").toAbsolutePath().normalize(), AppPaths.root());
    }

    @Test
    @DisplayName("Właściwość javademy.home nadpisuje katalog główny")
    void propertyOverridesRoot(@TempDir Path dir)
    {
        System.setProperty(AppPaths.HOME_PROPERTY, dir.toString());
        assertEquals(dir.toAbsolutePath().normalize(), AppPaths.root());
    }

    @Test
    @DisplayName("Ścieżka względna we właściwości jest zamieniana na bezwzględną i znormalizowaną")
    void relativePropertyIsAbsolutized()
    {
        System.setProperty(AppPaths.HOME_PROPERTY, "a/../b");
        Path root = AppPaths.root();
        assertTrue(root.isAbsolute());
        assertEquals(Path.of("b").toAbsolutePath().normalize(), root);
    }

    @Test
    @DisplayName("Zmiana właściwości działa od razu, bez restartu")
    void propertyChangeIsVisibleImmediately(@TempDir Path first, @TempDir Path second)
    {
        System.setProperty(AppPaths.HOME_PROPERTY, first.toString());
        assertEquals(first.toAbsolutePath().normalize(), AppPaths.root());
        System.setProperty(AppPaths.HOME_PROPERTY, second.toString());
        assertEquals(second.toAbsolutePath().normalize(), AppPaths.root());
    }

    @Test
    @DisplayName("Podkatalogi mają oczekiwany układ względem katalogu głównego")
    void subdirectoriesHaveExpectedLayout(@TempDir Path dir)
    {
        System.setProperty(AppPaths.HOME_PROPERTY, dir.toString());
        Path root = AppPaths.root();
        assertEquals(root.resolve("data/users"), AppPaths.usersDir());
        assertEquals(root.resolve("data/attempts"), AppPaths.attemptsDir());
        assertEquals(root.resolve("workspace"), AppPaths.workspaceDir());
        assertEquals(root.resolve("temp/code"), AppPaths.tempCodeDir());
        assertEquals(root.resolve("javademy.db"), AppPaths.databaseFile());
    }

    @Test
    @DisplayName("Wszystkie podkatalogi są różne i leżą wewnątrz katalogu głównego")
    void subdirectoriesAreDistinctAndInsideRoot(@TempDir Path dir)
    {
        System.setProperty(AppPaths.HOME_PROPERTY, dir.toString());
        List<Path> dirs = List.of(AppPaths.usersDir(), AppPaths.attemptsDir(), AppPaths.workspaceDir(), AppPaths.tempCodeDir(), AppPaths.databaseFile());
        assertEquals(dirs.size(), Set.copyOf(dirs).size());
        for (Path p : dirs) assertTrue(p.startsWith(AppPaths.root()), p::toString);
    }

    @Test
    @DisplayName("Katalog roboczy ucznia nie zawiera danych użytkowników")
    void workspaceIsSeparatedFromUserData(@TempDir Path dir)
    {
        System.setProperty(AppPaths.HOME_PROPERTY, dir.toString());
        assertFalse(AppPaths.usersDir().startsWith(AppPaths.workspaceDir()));
        assertFalse(AppPaths.attemptsDir().startsWith(AppPaths.workspaceDir()));
        assertFalse(AppPaths.databaseFile().startsWith(AppPaths.workspaceDir()));
    }

    @Test
    @DisplayName("Metody AppPaths nie tworzą katalogów")
    void methodsDoNotCreateDirectories(@TempDir Path dir)
    {
        Path root = dir.resolve("nowy");
        System.setProperty(AppPaths.HOME_PROPERTY, root.toString());
        AppPaths.usersDir();
        AppPaths.attemptsDir();
        AppPaths.workspaceDir();
        AppPaths.tempCodeDir();
        AppPaths.databaseFile();
        assertFalse(Files.exists(root));
    }
}
