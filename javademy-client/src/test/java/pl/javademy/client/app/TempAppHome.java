package pl.javademy.client.app;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Rozszerzenie JUnit, które przed każdym testem ustawia {@link AppPaths#HOME_PROPERTY}
 * na nowy, pusty katalog tymczasowy, a po teście przywraca poprzednią wartość
 * i usuwa katalog. Dzięki temu testy nigdy nie piszą do prawdziwego {@code ~/JavaDemy}.
 */
public class TempAppHome implements BeforeEachCallback, AfterEachCallback
{
    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(TempAppHome.class);

    /** Tworzy rozszerzenie. */
    public TempAppHome() {}

    @Override
    public void beforeEach(ExtensionContext context) throws IOException
    {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        store.put("previous", System.getProperty(AppPaths.HOME_PROPERTY));
        Path home = Files.createTempDirectory("javademy-test-");
        store.put("home", home);
        System.setProperty(AppPaths.HOME_PROPERTY, home.toString());
    }

    @Override
    public void afterEach(ExtensionContext context) throws IOException
    {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        String previous = store.get("previous", String.class);
        if (previous == null) System.clearProperty(AppPaths.HOME_PROPERTY);
        else System.setProperty(AppPaths.HOME_PROPERTY, previous);
        deleteRecursively(store.get("home", Path.class));
    }

    private static void deleteRecursively(Path root) throws IOException
    {
        if (root == null || !Files.exists(root)) return;
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
