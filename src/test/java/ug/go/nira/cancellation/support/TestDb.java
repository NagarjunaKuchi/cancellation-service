package ug.go.nira.cancellation.support;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Stream;

/** Builds a test schema from the db/*.sql scripts, the way a person would run them by hand (same files, same order). */
public final class TestDb {
    private TestDb() {}

    public static void create(String jdbcUrl, String user, String password, String schema) {
        try (Connection c = DriverManager.getConnection(jdbcUrl + "?currentSchema=" + schema, user, password)) {
            try (Statement st = c.createStatement()) { st.execute("CREATE SCHEMA IF NOT EXISTS " + schema); }
            List<Path> files;
            try (Stream<Path> s = Files.list(Path.of("db"))) {
                files = s.filter(f -> f.getFileName().toString().matches("\\d\\d_.*\\.sql")).sorted().toList();
            }
            for (Path f : files) {
                try (Statement st = c.createStatement()) { st.execute(Files.readString(f)); }   // one simple query = one transaction
            }
        } catch (Exception e) {
            throw new IllegalStateException("could not build the test schema: " + e.getMessage(), e);
        }
    }
}
