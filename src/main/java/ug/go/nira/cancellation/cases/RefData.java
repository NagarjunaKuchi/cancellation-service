package ug.go.nira.cancellation.cases;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reference data and settings (cs_ref_data). */
@Component
public class RefData {
    private final JdbcClient jdbc;
    public RefData(JdbcClient jdbc) { this.jdbc = jdbc; }

    public boolean isActive(String type, String code) {
        return jdbc.sql("SELECT count(*) FROM cs_ref_data WHERE type=:t AND code=:c AND active").param("t", type).param("c", code)
                .query(Long.class).single() > 0;
    }
    public String setting(String code, String dflt) {
        return jdbc.sql("SELECT label FROM cs_ref_data WHERE type='SETTING' AND code=:c").param("c", code)
                .query(String.class).optional().orElse(dflt);
    }
    public boolean flag(String code, boolean dflt) { return Boolean.parseBoolean(setting(code, String.valueOf(dflt))); }
    public int integer(String code, int dflt) { try { return Integer.parseInt(setting(code, String.valueOf(dflt)).trim()); } catch (NumberFormatException e) { return dflt; } }
    public Set<String> types() {
        return new HashSet<>(jdbc.sql("SELECT DISTINCT type FROM cs_ref_data").query(String.class).list());
    }
    public Set<String> notificationEvents() {
        return new HashSet<>(jdbc.sql("SELECT DISTINCT split_part(code,'|',1) FROM cs_ref_data WHERE type='NOTIFICATION_TEMPLATE' AND active").query(String.class).list());
    }
    /** Mandatory document categories for a stage, as {stage|category} codes. */
    public List<String> mandatoryDocs(String stage, String idType) {
        return jdbc.sql("""
                SELECT code FROM cs_ref_data WHERE type='DOC_REQUIREMENT' AND active AND meta->>'stage' = :s
                  AND (meta->>'mandatory')::boolean AND (coalesce(meta->>'appliesTo','ALL') IN ('ALL', :idType))
                """).param("s", stage).param("idType", idType).query(String.class).list();
    }
}
