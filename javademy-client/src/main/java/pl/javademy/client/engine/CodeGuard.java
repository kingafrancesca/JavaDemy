package pl.javademy.client.engine;

import pl.javademy.client.app.AppPaths;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;

/**
 * Izoluje wykonanie kodu ucznia, uruchamiając go w osobnym procesie.
 * Proces korzysta z tej samej instalacji Javy co aplikacja, a jego katalogiem
 * roboczym jest {@link AppPaths#workspaceDir()}, a nie katalog aplikacji.
 * Nieskończone pętle są przerywane po przekroczeniu limitu czasu.
 */
public class CodeGuard
{
    private static final int TIMEOUT_SECONDS = 5;

    /**
     * Zmienne środowiskowe, które JVM odczytuje przy starcie. Ich obecność zmienia
     * zachowanie procesu ucznia i dopisuje do wyjścia komunikat „Picked up …”,
     * dlatego są usuwane ze środowiska procesu potomnego.
     */
    static final List<String> JVM_OPTION_VARIABLES = List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS");

    /** Tworzy instancję CodeGuard. */
    public CodeGuard() {}

    /**
     * Uruchamia skompilowany plik klasy w osobnym procesie.
     * Przed uruchomieniem odtwarza pliki wejściowe i czyści katalog wyjściowy
     * przez {@link WorkspaceFiles#prepare()}.
     * Proces jest automatycznie zatrzymywany po przekroczeniu limitu czasu.
     *
     * @param className nazwa klasy do uruchomienia.
     * @param classDir folder zawierający skompilowany plik klasy.
     * @return wynik wykonania programu - output lub komunikat o błędzie.
     */
    public ExecutionResult execute(String className, String classDir)
    {
        try {
            Path workspace = WorkspaceFiles.prepare();
            ProcessBuilder processBuilder = new ProcessBuilder(javaExecutable(),
                    "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                    "-cp", classDir, className);
            processBuilder.directory(workspace.toFile());
            JVM_OPTION_VARIABLES.forEach(processBuilder.environment()::remove);
            processBuilder.redirectErrorStream(true);
            Process process = processBuilder.start();

            ExecutorService executor = Executors.newSingleThreadExecutor();
            Future<String> future = executor.submit(() -> {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    StringBuilder output = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        output.append(line).append("\n");
                    }
                    return output.toString();
                }
            });

            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                executor.shutdownNow();
                return new ExecutionResult(false, "",
                        "Przekroczono limit czasu wykonania (" + TIMEOUT_SECONDS + "s). Sprawdź czy program nie zawiera nieskończonej pętli.");
            }

            String output = future.get();
            executor.shutdown();
            int exitCode = process.exitValue();

            if (exitCode != 0) return new ExecutionResult(false, output, "Program zakończył się błędem.");
            return new ExecutionResult(true, output, null);
        }
        catch (Exception e) {
            return new ExecutionResult(false, "", "Błąd uruchomienia: " + e.getMessage());
        }
    }

    /**
     * Zwraca ścieżkę do programu {@code java} z instalacji, na której działa aplikacja,
     * zamiast polegać na zmiennej PATH.
     *
     * @return pełna ścieżka do pliku wykonywalnego {@code java}
     */
    static String javaExecutable()
    {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    /**
     * Przechowuje wynik wykonania kodu ucznia.
     *
     * @param success czy wykonanie zakończyło się sukcesem
     * @param output output programu
     * @param errorMessage komunikat błędu lub null
     */
    public record ExecutionResult(boolean success, String output, String errorMessage) {}
}
