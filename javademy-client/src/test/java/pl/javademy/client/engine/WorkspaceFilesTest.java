package pl.javademy.client.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.app.TempAppHome;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Testy przygotowania katalogu roboczego programu ucznia przez {@link WorkspaceFiles}. */
@ExtendWith(TempAppHome.class)
class WorkspaceFilesTest
{
    private static byte[] resource(String name) throws IOException
    {
        try (InputStream in = WorkspaceFiles.class.getResourceAsStream("/content/files/input/" + name)) {
            assertNotNull(in, name);
            return in.readAllBytes();
        }
    }

    @Test
    @DisplayName("prepare zwraca katalog roboczy z AppPaths i tworzy input oraz output")
    void prepareCreatesDirectories()
    {
        Path workspace = WorkspaceFiles.prepare();
        assertEquals(AppPaths.workspaceDir(), workspace);
        assertTrue(Files.isDirectory(workspace.resolve(WorkspaceFiles.INPUT_RELATIVE)));
        assertTrue(Files.isDirectory(workspace.resolve(WorkspaceFiles.OUTPUT_RELATIVE)));
    }

    @Test
    @DisplayName("Wszystkie pliki wejściowe są kopiowane bajt w bajt")
    void inputFilesAreCopiedExactly() throws IOException
    {
        Path input = WorkspaceFiles.prepare().resolve(WorkspaceFiles.INPUT_RELATIVE);
        for (String name : WorkspaceFiles.INPUT_FILES)
            assertArrayEquals(resource(name), Files.readAllBytes(input.resolve(name)), name);
    }

    @Test
    @DisplayName("Zmieniony przez ucznia plik wejściowy wraca do oryginału")
    void modifiedInputIsRestored() throws IOException
    {
        Path file = WorkspaceFiles.prepare().resolve(WorkspaceFiles.INPUT_RELATIVE).resolve("dane.txt");
        Files.writeString(file, "zepsute");
        WorkspaceFiles.prepare();
        assertArrayEquals(resource("dane.txt"), Files.readAllBytes(file));
    }

    @Test
    @DisplayName("Usunięty plik wejściowy jest odtwarzany")
    void deletedInputIsRestored() throws IOException
    {
        Path file = WorkspaceFiles.prepare().resolve(WorkspaceFiles.INPUT_RELATIVE).resolve("liczby.txt");
        Files.delete(file);
        WorkspaceFiles.prepare();
        assertTrue(Files.exists(file));
    }

    @Test
    @DisplayName("Katalog wyjściowy jest czyszczony, razem z podkatalogami")
    void outputIsCleared() throws IOException
    {
        Path output = WorkspaceFiles.prepare().resolve(WorkspaceFiles.OUTPUT_RELATIVE);
        Files.writeString(output.resolve("wyniki.txt"), "stare");
        Files.createDirectories(output.resolve("sub/deeper"));
        Files.writeString(output.resolve("sub/deeper/x.txt"), "x");
        WorkspaceFiles.prepare();
        try (var entries = Files.list(output)) {
            assertEquals(0, entries.count());
        }
    }

    @Test
    @DisplayName("Wielokrotne wywołanie prepare jest bezpieczne")
    void prepareIsIdempotent()
    {
        Path first = WorkspaceFiles.prepare();
        Path second = WorkspaceFiles.prepare();
        assertEquals(first, second);
    }

    @Test
    @DisplayName("Katalog roboczy jest oddzielony od danych użytkowników")
    void workspaceDoesNotContainUserData()
    {
        Path workspace = WorkspaceFiles.prepare();
        assertFalse(Files.exists(workspace.resolve("data/users")));
        assertFalse(Files.exists(workspace.resolve("data/attempts")));
    }
}
