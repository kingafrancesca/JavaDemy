package pl.javademy.client.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.app.TempAppHome;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testy integracyjne kompilacji przez Java Compiler API ({@link CodeRunner})
 * i uruchamiania kodu ucznia w osobnym procesie ({@link CodeGuard}).
 */
@ExtendWith(TempAppHome.class)
class CodeRunnerTest
{
    private CodeRunner runner;

    @BeforeEach
    void create()
    {
        runner = new CodeRunner();
    }

    @Test
    @DisplayName("Konstruktor tworzy katalog tymczasowy w AppPaths")
    void constructorCreatesTempDirectory()
    {
        assertTrue(Files.isDirectory(AppPaths.tempCodeDir()));
    }

    @Test
    @DisplayName("Poprawny kod kompiluje się, a klasa trafia do katalogu tymczasowego")
    void validCodeCompiles()
    {
        CodeRunner.CompilationResult result = runner.compile("int x = 1 + 2;");
        assertTrue(result.success(), result.errorMessage());
        assertNull(result.errorMessage());
        assertTrue(Files.exists(AppPaths.tempCodeDir().resolve("StudentSolution.class")));
    }

    @Test
    @DisplayName("Błąd składni zwraca komunikat z numerem linii")
    void syntaxErrorIsReported()
    {
        CodeRunner.CompilationResult result = runner.compile("int x = 1");
        assertFalse(result.success());
        assertTrue(result.errorMessage().startsWith("Linia "), result.errorMessage());
    }

    @Test
    @DisplayName("Błąd typów zwraca komunikat kompilatora")
    void typeErrorIsReported()
    {
        CodeRunner.CompilationResult result = runner.compile("int x = \"tekst\";");
        assertFalse(result.success());
        assertFalse(result.errorMessage().isBlank());
    }

    @Test
    @DisplayName("Kod bez klasy jest owijany w main i uruchamiany")
    void snippetRuns()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.out.println(\"Hej\");");
        assertTrue(result.success(), result.errorMessage());
        assertEquals("Hej\n", result.output());
        assertNull(result.errorMessage());
    }

    @Test
    @DisplayName("Własna klasa publiczna jest przemianowana i uruchomiona")
    void ownPublicClassRuns()
    {
        String code = """
                public class Program {
                    public static void main(String[] args) {
                        System.out.println(6 * 7);
                    }
                }
                """;
        CodeGuard.ExecutionResult result = runner.compileAndRun(code);
        assertTrue(result.success(), result.errorMessage());
        assertEquals("42\n", result.output());
    }

    @Test
    @DisplayName("Polskie znaki w wyjściu programu są zachowane (UTF-8)")
    void polishOutput()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.out.println(\"Zażółć gęślą jaźń\");");
        assertTrue(result.success(), result.errorMessage());
        assertEquals("Zażółć gęślą jaźń\n", result.output());
    }

    @Test
    @DisplayName("Błąd kompilacji nie uruchamia programu")
    void compileErrorDoesNotRun()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.out.println(\"x\")");
        assertFalse(result.success());
        assertEquals("", result.output());
        assertTrue(result.errorMessage().startsWith("Linia "));
    }

    @Test
    @DisplayName("Wyjątek w programie: wynik nieudany, ślad wyjątku w wyjściu")
    void runtimeExceptionFails()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("int a = 0; System.out.println(1 / a);");
        assertFalse(result.success());
        assertTrue(result.output().contains("java.lang.ArithmeticException"), result.output());
        assertEquals("Program zakończył się błędem.", result.errorMessage());
    }

    @Test
    @DisplayName("System.exit z kodem różnym od zera daje wynik nieudany")
    void nonZeroExitFails()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.out.println(\"przed\"); System.exit(3);");
        assertFalse(result.success());
        assertEquals("przed\n", result.output());
    }

    @Test
    @DisplayName("Strumień błędów jest dołączany do wyjścia")
    void stderrIsMerged()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.err.println(\"uwaga\");");
        assertTrue(result.success(), result.errorMessage());
        assertEquals("uwaga\n", result.output());
    }

    @Test
    @DisplayName("Katalogiem roboczym programu jest workspace, a nie katalog aplikacji")
    void workingDirectoryIsWorkspace() throws IOException
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.out.println(new java.io.File(\"\").getAbsolutePath());");
        assertTrue(result.success(), result.errorMessage());
        assertEquals(real(AppPaths.workspaceDir()), real(Path.of(result.output().strip())));
    }

    @Test
    @DisplayName("Program czyta plik wejściowy lekcji 14 ścieżką data/files/input")
    void programReadsInputFile() throws IOException
    {
        String firstLine;
        try (InputStream in = WorkspaceFiles.class.getResourceAsStream("/content/files/input/liczby.txt")) {
            assertNotNull(in);
            firstLine = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().findFirst().orElseThrow();
        }
        String code = """
                java.util.List<String> lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of("data/files/input/liczby.txt"));
                System.out.println(lines.get(0));
                """;
        CodeGuard.ExecutionResult result = runner.compileAndRun(wrapWithThrows(code));
        assertTrue(result.success(), result.output() + result.errorMessage());
        assertEquals(firstLine.strip(), result.output().strip());
    }

    @Test
    @DisplayName("Plik zapisany przez program trafia do workspace/data/files/output")
    void programWritesOutputFile() throws IOException
    {
        String code = """
                java.nio.file.Files.writeString(java.nio.file.Path.of("data/files/output/wynik.txt"), "ok");
                """;
        CodeGuard.ExecutionResult result = runner.compileAndRun(wrapWithThrows(code));
        assertTrue(result.success(), result.output() + result.errorMessage());
        Path written = AppPaths.workspaceDir().resolve("data/files/output/wynik.txt");
        assertEquals("ok", Files.readString(written));
    }

    @Test
    @DisplayName("Plik wyjściowy z poprzedniego uruchomienia jest usuwany przed kolejnym")
    void outputIsClearedBetweenRuns() throws IOException
    {
        runner.compileAndRun(wrapWithThrows("java.nio.file.Files.writeString(java.nio.file.Path.of(\"data/files/output/stary.txt\"), \"x\");"));
        assertTrue(Files.exists(AppPaths.workspaceDir().resolve("data/files/output/stary.txt")));
        runner.compileAndRun("System.out.println(1);");
        assertFalse(Files.exists(AppPaths.workspaceDir().resolve("data/files/output/stary.txt")));
    }

    @Test
    @Timeout(20)
    @DisplayName("Nieskończona pętla jest przerywana po limicie czasu")
    void infiniteLoopTimesOut()
    {
        long start = System.nanoTime();
        CodeGuard.ExecutionResult result = runner.compileAndRun("while (true) { }");
        long seconds = (System.nanoTime() - start) / 1_000_000_000L;
        assertFalse(result.success());
        assertTrue(result.errorMessage().startsWith("Przekroczono limit czasu"), result.errorMessage());
        assertTrue(seconds < 15, "trwało " + seconds + " s");
    }

    @Test
    @DisplayName("Kod ucznia jest uruchamiany Javą, na której działa aplikacja")
    void usesApplicationJava() throws IOException
    {
        Path expected = Path.of(System.getProperty("java.home"), "bin", "java");
        assertEquals(expected.toString(), CodeGuard.javaExecutable());
        CodeGuard.ExecutionResult result = runner.compileAndRun("System.out.println(System.getProperty(\"java.home\"));");
        assertTrue(result.success(), result.errorMessage());
        assertEquals(real(Path.of(System.getProperty("java.home"))), real(Path.of(result.output().strip())));
    }

    @Test
    @DisplayName("Zmienne JAVA_TOOL_OPTIONS i podobne nie trafiają do procesu ucznia")
    void jvmOptionVariablesAreRemoved()
    {
        CodeGuard.ExecutionResult result = runner.compileAndRun("""
                System.out.println(System.getenv("JAVA_TOOL_OPTIONS") + "|" + System.getenv("_JAVA_OPTIONS") + "|" + System.getenv("JDK_JAVA_OPTIONS"));
                """);
        assertTrue(result.success(), result.errorMessage());
        assertEquals("null|null|null\n", result.output());
    }

    private static Path real(Path path) throws IOException
    {
        return path.toRealPath();
    }

    private static String wrapWithThrows(String body)
    {
        return "public class Program {\n    public static void main(String[] args) throws Exception {\n" + body + "\n    }\n}";
    }
}
