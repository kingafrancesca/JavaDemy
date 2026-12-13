package pl.javademy.client.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wersjonowane migracje schematu lokalnej bazy SQLite.
 * <p>
 * Skrypty leżą w zasobach {@code /db/migration} i mają nazwy {@code V<numer>__<opis>.sql}.
 * Zastosowane wersje są zapisywane w tabeli {@code schema_version} razem z sumą kontrolną
 * SHA-256 skryptu. Każda migracja wykonuje się w osobnej transakcji, więc błąd w skrypcie
 * nie zostawia schematu w połowie zmian. Zmiana treści już zastosowanego skryptu albo baza
 * nowsza niż aplikacja kończą się wyjątkiem, zamiast cicho działać na niezgodnym schemacie.
 */
public final class Migrations
{
    /** Skrypty migracji w kolejności stosowania. Nowy skrypt dopisujemy na końcu listy. */
    public static final List<String> SCRIPTS = List.of("V1__init.sql");

    private static final String RESOURCE_DIR = "/db/migration/";
    private static final Pattern NAME = Pattern.compile("V(\\d+)__(\\w+)\\.sql");

    /**
     * Jedna migracja schematu.
     *
     * @param version     numer wersji
     * @param description opis z nazwy pliku
     * @param sql         treść skryptu
     * @param checksum    suma kontrolna SHA-256 treści (szesnastkowo)
     */
    public record Migration(int version, String description, String sql, String checksum) {}

    private Migrations() {}

    /**
     * Wczytuje wszystkie migracje z zasobów i sprawdza, czy numery wersji to kolejne liczby od 1.
     *
     * @return migracje w kolejności stosowania
     * @throws IllegalStateException gdy brakuje skryptu, nazwa jest niepoprawna albo numeracja ma lukę
     */
    public static List<Migration> load()
    {
        List<Migration> result = new ArrayList<>();
        for (String name : SCRIPTS) {
            Matcher m = NAME.matcher(name);
            if (!m.matches()) throw new IllegalStateException("Niepoprawna nazwa migracji: " + name);
            int version = Integer.parseInt(m.group(1));
            if (version != result.size() + 1)
                throw new IllegalStateException("Migracje muszą mieć kolejne numery od 1, a jest: " + name);
            String sql = readResource(RESOURCE_DIR + name);
            result.add(new Migration(version, m.group(2), sql, checksum(sql)));
        }
        return List.copyOf(result);
    }

    /**
     * Stosuje brakujące migracje z zasobów.
     *
     * @param connection połączenie z bazą
     * @return liczba zastosowanych migracji
     * @throws SQLException          gdy skrypt jest błędny
     * @throws IllegalStateException gdy zastosowany skrypt zmienił się albo baza jest nowsza niż aplikacja
     */
    public static int migrate(Connection connection) throws SQLException
    {
        return migrate(connection, load());
    }

    /**
     * Stosuje brakujące migracje z podanej listy. Wersja z listą jest używana w testach.
     *
     * @param connection połączenie z bazą
     * @param migrations migracje w kolejności stosowania
     * @return liczba zastosowanych migracji
     * @throws SQLException          gdy skrypt jest błędny
     * @throws IllegalStateException gdy zastosowany skrypt zmienił się albo baza jest nowsza niż aplikacja
     */
    static int migrate(Connection connection, List<Migration> migrations) throws SQLException
    {
        Objects.requireNonNull(connection, "connection");
        createVersionTable(connection);
        Map<Integer, String> applied = appliedChecksums(connection);

        for (Map.Entry<Integer, String> entry : applied.entrySet()) {
            int version = entry.getKey();
            if (version > migrations.size())
                throw new IllegalStateException("Baza ma wersję schematu " + version + ", nowszą niż aplikacja (" + migrations.size() + ")");
            if (!migrations.get(version - 1).checksum().equals(entry.getValue()))
                throw new IllegalStateException("Migracja V" + version + " została zmieniona po zastosowaniu");
        }

        int count = 0;
        for (Migration migration : migrations) {
            if (applied.containsKey(migration.version())) continue;
            apply(connection, migration);
            count++;
        }
        return count;
    }

    /**
     * Zwraca najwyższą zastosowaną wersję schematu.
     *
     * @param connection połączenie z bazą
     * @return numer wersji albo 0, gdy żadna migracja nie została zastosowana
     * @throws SQLException gdy zapytanie się nie powiedzie
     */
    public static int currentVersion(Connection connection) throws SQLException
    {
        createVersionTable(connection);
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /**
     * Dzieli skrypt SQL na pojedyncze instrukcje po średnikach. Pomija średniki w napisach
     * ({@code '...'}, także z podwojonym apostrofem), w komentarzach liniowych ({@code --})
     * i blokowych ({@code /* *&#47;}). Komentarze są usuwane, a puste instrukcje pomijane.
     *
     * @param sql treść skryptu
     * @return instrukcje bez końcowego średnika
     */
    public static List<String> splitStatements(String sql)
    {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int i = 0;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            char next = i + 1 < sql.length() ? sql.charAt(i + 1) : '\0';
            if (c == '-' && next == '-') {
                while (i < sql.length() && sql.charAt(i) != '\n') i++;
            }
            else if (c == '/' && next == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? sql.length() : end + 2;
            }
            else if (c == '\'') {
                current.append(c);
                i++;
                while (i < sql.length()) {
                    char s = sql.charAt(i);
                    current.append(s);
                    i++;
                    if (s == '\'') {
                        if (i < sql.length() && sql.charAt(i) == '\'') {
                            current.append('\'');
                            i++;
                        }
                        else break;
                    }
                }
            }
            else if (c == ';') {
                addStatement(result, current);
                i++;
            }
            else {
                current.append(c);
                i++;
            }
        }
        addStatement(result, current);
        return result;
    }

    /**
     * Wylicza sumę kontrolną SHA-256 tekstu.
     *
     * @param text tekst
     * @return 64 znaki szesnastkowe
     */
    public static String checksum(String text)
    {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        }
        catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Brak SHA-256 w JDK", e);
        }
    }

    private static void addStatement(List<String> result, StringBuilder current)
    {
        String statement = current.toString().strip();
        if (!statement.isEmpty()) result.add(statement);
        current.setLength(0);
    }

    private static void apply(Connection connection, Migration migration) throws SQLException
    {
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            try (Statement st = connection.createStatement()) {
                for (String statement : splitStatements(migration.sql())) st.execute(statement);
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO schema_version (version, description, checksum, applied_at) VALUES (?, ?, ?, ?)")) {
                ps.setInt(1, migration.version());
                ps.setString(2, migration.description());
                ps.setString(3, migration.checksum());
                ps.setLong(4, System.currentTimeMillis());
                ps.executeUpdate();
            }
            connection.commit();
        }
        catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        }
        finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    private static void createVersionTable(Connection connection) throws SQLException
    {
        try (Statement st = connection.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS schema_version (
                        version     INTEGER PRIMARY KEY,
                        description TEXT    NOT NULL,
                        checksum    TEXT    NOT NULL,
                        applied_at  INTEGER NOT NULL
                    )""");
        }
    }

    private static Map<Integer, String> appliedChecksums(Connection connection) throws SQLException
    {
        Map<Integer, String> result = new LinkedHashMap<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT version, checksum FROM schema_version ORDER BY version")) {
            while (rs.next()) result.put(rs.getInt(1), rs.getString(2));
        }
        return result;
    }

    private static String readResource(String resource)
    {
        try (InputStream in = Migrations.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("Brak skryptu migracji: " + resource);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (IOException e) {
            throw new UncheckedIOException("Nie można wczytać skryptu migracji: " + resource, e);
        }
    }
}
