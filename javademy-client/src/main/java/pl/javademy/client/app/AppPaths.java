package pl.javademy.client.app;

import java.nio.file.Path;

/**
 * Wyznacza katalogi, w których aplikacja przechowuje dane użytkownika.
 * <p>
 * Domyślnym katalogiem głównym jest {@code ~/JavaDemy}. Można go zmienić właściwością
 * systemową {@value #HOME_PROPERTY}, co wykorzystują testy oraz symulacja kilku urządzeń.
 * Katalog główny jest odczytywany przy każdym wywołaniu, więc zmiana właściwości działa
 * natychmiast. Metody nie tworzą katalogów; robi to kod, który z nich korzysta.
 */
public final class AppPaths
{
    /** Nazwa właściwości systemowej nadpisującej katalog główny danych. */
    public static final String HOME_PROPERTY = "javademy.home";

    private static final String DEFAULT_DIR_NAME = "JavaDemy";

    private AppPaths() {}

    /**
     * Zwraca katalog główny danych aplikacji.
     *
     * @return wartość właściwości {@value #HOME_PROPERTY} albo {@code ~/JavaDemy}
     */
    public static Path root()
    {
        String override = System.getProperty(HOME_PROPERTY);
        if (override != null && !override.isBlank()) return Path.of(override).toAbsolutePath().normalize();
        return Path.of(System.getProperty("user.home"), DEFAULT_DIR_NAME).toAbsolutePath().normalize();
    }

    /**
     * Zwraca plik lokalnej bazy danych SQLite.
     *
     * @return {@code <root>/javademy.db}
     */
    public static Path databaseFile()
    {
        return root().resolve("javademy.db");
    }

    /**
     * Zwraca katalog profili użytkowników.
     *
     * @return {@code <root>/data/users}
     */
    public static Path usersDir()
    {
        return root().resolve("data").resolve("users");
    }

    /**
     * Zwraca katalog z historią prób użytkowników.
     *
     * @return {@code <root>/data/attempts}
     */
    public static Path attemptsDir()
    {
        return root().resolve("data").resolve("attempts");
    }

    /**
     * Zwraca katalog roboczy programów ucznia. Program ucznia widzi w nim pliki
     * wejściowe pod ścieżką {@code data/files/input}, a swoje pliki zapisuje
     * pod {@code data/files/output}.
     *
     * @return {@code <root>/workspace}
     */
    public static Path workspaceDir()
    {
        return root().resolve("workspace");
    }

    /**
     * Zwraca katalog na tymczasowe źródła i klasy kompilowanego kodu ucznia.
     *
     * @return {@code <root>/temp/code}
     */
    public static Path tempCodeDir()
    {
        return root().resolve("temp").resolve("code");
    }
}
