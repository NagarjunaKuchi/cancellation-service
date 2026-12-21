package ug.go.nira.cancellation.support;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.postgresql.PGConnection;

/**
 * Builds a test schema from db_scripts/nira_cancellation, using the same wrappers a person deploys with:
 * role_reporting.sql, then the \ir lines of ddl.sql, then the \ir and \COPY lines of dml.sql (psql commands are read here, not run by psql).
 * Roles and grants for the application login are not part of the tests: they connect as the database owner.
 */
public final class TestDb {
    private static final Path HOME = Path.of("db_scripts", "nira_cancellation");
    private static final Pattern COPY = Pattern.compile("(?i)^\\\\COPY\\s+(\\S+)\\s*\\(([^)]*)\\)\\s+FROM\\s+'([^']+)'.*");

    private TestDb() {}

    public static void create(String jdbcUrl, String user, String password, String schema) {
        try (Connection c = DriverManager.getConnection(jdbcUrl + "?currentSchema=" + schema, user, password)) {
            try (Statement st = c.createStatement()) { st.execute("CREATE SCHEMA IF NOT EXISTS " + schema); }
            run(c, HOME.resolve("role_reporting.sql"));
            for (String line : Files.readAllLines(HOME.resolve("ddl.sql"))) {
                if (line.startsWith("\\ir ")) run(c, HOME.resolve(line.substring(4).trim()));
            }
            for (String line : Files.readAllLines(HOME.resolve("dml.sql"))) {
                if (line.startsWith("\\ir ")) run(c, HOME.resolve(line.substring(4).trim()));
                else if (line.regionMatches(true, 0, "\\COPY", 0, 5)) copy(c, line.trim());
            }
        } catch (Exception e) {
            throw new IllegalStateException("could not build the test schema: " + e.getMessage(), e);
        }
    }

    private static void run(Connection c, Path file) throws Exception {
        try (Statement st = c.createStatement()) { st.execute(Files.readString(file)); }   // one simple query = one transaction
    }

    private static void copy(Connection c, String line) throws Exception {
        Matcher m = COPY.matcher(line);
        if (!m.matches()) throw new IllegalStateException("unsupported \\COPY line: " + line);
        String sql = "COPY " + m.group(1) + " (" + m.group(2) + ") FROM STDIN WITH (FORMAT csv, HEADER true)";
        try (Reader r = Files.newBufferedReader(HOME.resolve(m.group(3).replaceFirst("^\\./", "")))) {
            c.unwrap(PGConnection.class).getCopyAPI().copyIn(sql, r);
        }
    }
}
