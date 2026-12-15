package ug.go.nira.cancellation.e2e.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Direct JDBC access used ONLY to verify persisted state and to move time forward (timer tests). */
public final class Db {
    private Db() {}

    public static Connection open() {
        try { return DriverManager.getConnection(Config.DB_URL, Config.DB_USER, Config.dbPassword()); }
        catch (Exception e) { throw new IllegalStateException("Cannot connect to the test database " + Config.DB_URL + ": " + e.getMessage(), e); }
    }

    public static List<Map<String, Object>> rows(String sql, Object... args) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                List<Map<String, Object>> out = new ArrayList<>();
                ResultSetMetaData md = rs.getMetaData();
                while (rs.next()) { Map<String, Object> m = new LinkedHashMap<>(); for (int i = 1; i <= md.getColumnCount(); i++) m.put(md.getColumnLabel(i), rs.getObject(i)); out.add(m); }
                return out;
            }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    public static Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> r = rows(sql, args);
        if (r.size() != 1) throw new AssertionError("expected exactly one row but got " + r.size() + " for: " + sql);
        return r.get(0);
    }

    public static long count(String sql, Object... args) { return ((Number) one(sql, args).values().iterator().next()).longValue(); }

    public static int exec(String sql, Object... args) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps.executeUpdate();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    // ---- domain shortcuts ----
    public static Map<String, Object> caseRow(String appId) { return one("select * from cs_case where application_id = ?", appId); }
    public static List<Map<String, Object>> events(String appId) {
        return rows("select e.* from cs_case_event e join cs_case c on c.id = e.case_id where c.application_id = ? order by e.event_seq", appId);
    }
    public static List<Map<String, Object>> stages(String appId) {
        return rows("select s.* from cs_stage_record s join cs_case c on c.id = s.case_id where c.application_id = ? order by s.seq", appId);
    }
    public static List<Map<String, Object>> outbox(String appId) {
        return rows("select o.* from cs_outbox o join cs_case c on c.id = o.case_id where c.application_id = ? order by o.id", appId);
    }
    public static List<Map<String, Object>> documents(String appId) {
        return rows("select d.* from cs_document d join cs_case c on c.id = d.case_id where c.application_id = ?", appId);
    }

    /**
     * Remove what the E2E suite created (identifiers/file names are prefixed E2E / e2e-).
     * cs_case_event is append-only by design (a database trigger rejects DELETE), so its rows for deleted
     * test cases are left behind; they are harmless because no foreign key points at them.
     */
    public static void cleanup() {
        String[] sql = {
            "delete from cs_outbox where case_id in (select id from cs_case where id_value like 'E2E%')",
            "delete from cs_stage_record where case_id in (select id from cs_case where id_value like 'E2E%')",
            "delete from cs_document where file_name like 'e2e-%'",
            "delete from cs_case where id_value like 'E2E%'",
            "delete from cs_ref_data where type = 'E_TYPE_TEST'"};
        for (String q : sql) { try { exec(q); } catch (Exception e) { System.err.println("E2E cleanup step failed: " + q + " -> " + e.getMessage()); } }
    }
}
