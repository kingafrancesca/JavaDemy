package pl.javademy.client.persistence;

import org.sqlite.JDBC;
import org.sqlite.SQLiteConfig;
import pl.javademy.client.app.AppPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;

/**
 * Lokalna baza danych klienta w pliku SQLite.
 * <p>
 * Otwarcie bazy tworzy plik (i brakujące katalogi), włącza klucze obce, tryb dziennika WAL
 * i limit oczekiwania na blokadę, a potem stosuje brakujące migracje ({@link Migrations}).
 * Aplikacja desktopowa korzysta z jednego połączenia, więc klasa je przechowuje i zamyka
 * w {@link #close()}.
 */
public final class Database implements AutoCloseable
{
    /** Czas oczekiwania na zwolnienie blokady bazy (ms). */
    public static final int BUSY_TIMEOUT_MS = 5_000;

    private static final String DEVICE_ID_KEY = "device_id";

    /**
     * Praca na połączeniu, która może rzucić {@link SQLException}.
     *
     * @param <T> typ wyniku
     */
    @FunctionalInterface
    public interface SqlWork<T>
    {
        /**
         * Wykonuje pracę na połączeniu.
         *
         * @param connection połączenie z bazą
         * @return wynik pracy
         * @throws SQLException gdy operacja na bazie się nie powiedzie
         */
        T run(Connection connection) throws SQLException;
    }

    private final Path file;
    private final Connection connection;

    private Database(Path file, Connection connection)
    {
        this.file = file;
        this.connection = connection;
    }

    /**
     * Otwiera bazę w domyślnym pliku {@link AppPaths#databaseFile()}.
     *
     * @return otwarta i zmigrowana baza
     * @throws SQLException gdy nie da się otworzyć bazy albo zastosować migracji
     */
    public static Database openDefault() throws SQLException
    {
        return open(AppPaths.databaseFile());
    }

    /**
     * Otwiera (albo tworzy) bazę w podanym pliku i stosuje brakujące migracje.
     *
     * @param file plik bazy
     * @return otwarta i zmigrowana baza
     * @throws SQLException          gdy nie da się otworzyć bazy albo zastosować migracji
     * @throws IllegalStateException gdy schemat w pliku jest niezgodny z aplikacją
     */
    public static Database open(Path file) throws SQLException
    {
        Objects.requireNonNull(file, "file");
        Path absolute = file.toAbsolutePath().normalize();
        try {
            if (absolute.getParent() != null) Files.createDirectories(absolute.getParent());
        }
        catch (IOException e) {
            throw new SQLException("Nie można utworzyć katalogu bazy: " + absolute.getParent(), e);
        }

        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        Connection connection = new JDBC().connect(JDBC.PREFIX + absolute, config.toProperties());
        if (connection == null) throw new SQLException("Sterownik SQLite nie przyjął adresu bazy: " + absolute);

        try {
            Migrations.migrate(connection);
        }
        catch (SQLException | RuntimeException e) {
            connection.close();
            throw e;
        }
        return new Database(absolute, connection);
    }

    /**
     * Zwraca połączenie z bazą. Połączenie należy do obiektu {@code Database}; nie zamykaj go samodzielnie.
     *
     * @return otwarte połączenie
     */
    public Connection connection()
    {
        return connection;
    }

    /**
     * Zwraca plik bazy.
     *
     * @return bezwzględna ścieżka pliku
     */
    public Path file()
    {
        return file;
    }

    /**
     * Zwraca bieżącą wersję schematu.
     *
     * @return najwyższa zastosowana wersja migracji
     * @throws SQLException gdy zapytanie się nie powiedzie
     */
    public int schemaVersion() throws SQLException
    {
        return Migrations.currentVersion(connection);
    }

    /**
     * Wykonuje pracę w transakcji: zatwierdza ją po sukcesie i wycofuje po wyjątku.
     *
     * @param work praca do wykonania
     * @param <T>  typ wyniku
     * @return wynik pracy
     * @throws SQLException gdy praca albo zatwierdzenie się nie powiedzie
     */
    public <T> T inTransaction(SqlWork<T> work) throws SQLException
    {
        Objects.requireNonNull(work, "work");
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            T result = work.run(connection);
            connection.commit();
            return result;
        }
        catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        }
        finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    /**
     * Zwraca identyfikator tego urządzenia, używany przy synchronizacji. Identyfikator jest
     * losowym UUID tworzonym przy pierwszym wywołaniu i przechowywanym w tabeli {@code app_meta}.
     *
     * @return identyfikator urządzenia
     * @throws SQLException gdy odczyt albo zapis się nie powiedzie
     */
    public String deviceId() throws SQLException
    {
        return inTransaction(c -> {
            try (PreparedStatement select = c.prepareStatement("SELECT value FROM app_meta WHERE key = ?")) {
                select.setString(1, DEVICE_ID_KEY);
                try (ResultSet rs = select.executeQuery()) {
                    if (rs.next()) return rs.getString(1);
                }
            }
            String id = UUID.randomUUID().toString();
            try (PreparedStatement insert = c.prepareStatement("INSERT INTO app_meta (key, value) VALUES (?, ?)")) {
                insert.setString(1, DEVICE_ID_KEY);
                insert.setString(2, id);
                insert.executeUpdate();
            }
            return id;
        });
    }

    /**
     * Zamyka połączenie z bazą. Kolejne wywołania nic nie robią.
     *
     * @throws SQLException gdy zamknięcie się nie powiedzie
     */
    @Override
    public void close() throws SQLException
    {
        if (!connection.isClosed()) connection.close();
    }
}
