package pl.javademy.client.engine;

import pl.javademy.client.app.AppPaths;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Przygotowuje katalog roboczy programu ucznia przed każdym uruchomieniem.
 * <p>
 * Pliki wejściowe lekcji o plikach są zapisane w zasobach aplikacji
 * ({@code /content/files/input}) i przed uruchomieniem kopiowane do
 * {@code <workspace>/data/files/input}, więc program ucznia zawsze dostaje ich
 * oryginalną treść. Katalog {@code <workspace>/data/files/output} jest czyszczony,
 * żeby wynik nie zależał od poprzednich uruchomień.
 */
public final class WorkspaceFiles
{
    /** Ścieżka względna katalogu wejściowego, której używają treści zadań. */
    public static final String INPUT_RELATIVE = "data/files/input";

    /** Ścieżka względna katalogu wyjściowego, której używają treści zadań. */
    public static final String OUTPUT_RELATIVE = "data/files/output";

    /** Nazwy plików wejściowych dostępnych dla programów ucznia. */
    public static final List<String> INPUT_FILES = List.of("dane.txt", "dane_test.txt", "liczby.txt", "uczniowie.csv");

    private static final String RESOURCE_DIR = "/content/files/input/";

    private WorkspaceFiles() {}

    /**
     * Odtwarza pliki wejściowe i czyści katalog wyjściowy w katalogu roboczym
     * {@link AppPaths#workspaceDir()}.
     *
     * @return katalog roboczy, w którym należy uruchomić program ucznia
     * @throws UncheckedIOException gdy nie da się przygotować katalogu
     */
    public static Path prepare()
    {
        Path workspace = AppPaths.workspaceDir();
        Path input = workspace.resolve(INPUT_RELATIVE);
        Path output = workspace.resolve(OUTPUT_RELATIVE);
        try {
            Files.createDirectories(input);
            Files.createDirectories(output);
            for (String name : INPUT_FILES) copyResource(name, input.resolve(name));
            clearDirectory(output);
        }
        catch (IOException e) {
            throw new UncheckedIOException("Nie można przygotować katalogu roboczego: " + workspace, e);
        }
        return workspace;
    }

    private static void copyResource(String name, Path target) throws IOException
    {
        try (InputStream in = WorkspaceFiles.class.getResourceAsStream(RESOURCE_DIR + name)) {
            if (in == null) throw new IOException("Brak zasobu: " + RESOURCE_DIR + name);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void clearDirectory(Path dir) throws IOException
    {
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            for (Path entry : entries) deleteRecursively(entry);
        }
    }

    private static void deleteRecursively(Path path) throws IOException
    {
        if (Files.isDirectory(path)) {
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(path)) {
                for (Path entry : entries) deleteRecursively(entry);
            }
        }
        Files.deleteIfExists(path);
    }
}
