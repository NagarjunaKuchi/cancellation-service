package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/** Database-level guarantees that the service relies on, checked against the running schema. */
@Tag("db")
class DbIntegrityE2E extends BaseE2E {

    @Test @DisplayName("E2E-DB-01 the schema was built by the db_scripts (no Flyway): database and schema cancellation, 8 tables, reference data and workflow v1 seeded")
    void scriptBuiltSchema() {
        assertThat(Db.count("select count(*) from pg_tables where tablename = 'flyway_schema_history'")).as("Flyway is gone").isZero();
        assertThat(Db.one("select current_database() as d").get("d")).isEqualTo("cancellation");
        assertThat(Db.count("select count(*) from pg_namespace where nspname = 'cancellation'")).isEqualTo(1);
        assertThat(Db.count("select count(*) from pg_tables where schemaname = 'public' and tablename like 'cs\\_%'")).as("nothing in public").isZero();
        assertThat(Db.count("select count(*) from pg_class c join pg_namespace n on n.oid = c.relnamespace where n.nspname = 'cancellation' and c.relkind in ('r','p') and not c.relispartition and c.relname like 'cs\\_%'"))
                .as("cs_ref_data, cs_workflow_config, cs_case, cs_stage_record, cs_case_event, cs_document, cs_assignment_cursor, cs_outbox").isEqualTo(8);
        assertThat(Db.count("select count(*) from cs_ref_data")).as("113 seeded; tests may add and remove their own").isGreaterThanOrEqualTo(113);
        assertThat(Db.count("select count(*) from cs_workflow_config where version = 1")).isEqualTo(1);
        assertThat(Db.count("select count(*) from information_schema.views where table_schema = 'cancellation' and table_name like 'v\\_%'")).isEqualTo(6);
    }

    @Test @DisplayName("E2E-DB-02 only one open case per identifier: unique partial index rejects a second open row")
    void uniqueOpen() {
        Flow.Case c = Flow.submitNin();
        try {
            Db.exec("insert into cs_case (id, application_id, id_type, id_value, status, workflow_version, reason_code, requesting_entity, reporter_id, version, created_at, created_by, updated_at) " +
                    "select gen_random_uuid(), 'E2E-DUP-' || substr(md5(random()::text),1,6), id_type, id_value, status, workflow_version, reason_code, requesting_entity, reporter_id, 0, now(), created_by, now() from cs_case where application_id = ?", c.appId());
            throw new AssertionError("second open case accepted");
        } catch (RuntimeException e) { assertThat(String.valueOf(e.getMessage()) + e.getCause()).contains("uq_cs_case_open_id"); }
    }

    @Test @DisplayName("E2E-DB-03 idempotency key is unique across cases")
    void uniqueIdempotency() {
        String key = "e2e-" + UUID.randomUUID();
        assertThat(Api.createCase(Users.SUBMITTER, TestData.validNinBody(Users.SUBMITTER), key).statusCode()).isEqualTo(201);
        assertThat(Db.count("select count(*) from pg_indexes where indexname = 'uq_cs_case_idem'")).isEqualTo(1);
        assertThat(Db.count("select count(*) from cs_case where idempotency_key = ?", key)).isEqualTo(1);
    }

    @Test @DisplayName("E2E-DB-04 event table is partitioned and future partitions exist (timer job maintains 12 months ahead)")
    void partitions() {
        long parts = Db.count("select count(*) from pg_inherits i join pg_class p on p.oid = i.inhparent where p.relname = 'cs_case_event'");
        assertThat(parts).isGreaterThanOrEqualTo(12);
        assertThat(Db.count("select count(*) from pg_inherits i join pg_class p on p.oid = i.inhparent join pg_class c on c.oid = i.inhrelid where p.relname = 'cs_case_event' and c.relname like '%' || to_char(now() + interval '6 months', 'YYYY_MM')")).isGreaterThanOrEqualTo(1);
    }

    @Test @DisplayName("E2E-DB-05 foreign keys: stage records and documents cannot point at a missing case; events and outbox have no FK (known design gap)")
    void foreignKeys() {
        List<Map<String, Object>> fk = Db.rows("select conrelid::regclass::text as tbl, confrelid::regclass::text as ref from pg_constraint where contype = 'f' and connamespace = 'cancellation'::regnamespace");
        assertThat(fk).anySatisfy(x -> { assertThat(x.get("tbl")).isEqualTo("cs_stage_record"); assertThat(x.get("ref")).isEqualTo("cs_case"); });
        assertThat(fk).anySatisfy(x -> { assertThat(x.get("tbl")).isEqualTo("cs_document"); assertThat(x.get("ref")).isEqualTo("cs_case"); });
        assertThat(fk.stream().filter(x -> "cs_outbox".equals(x.get("tbl")) || String.valueOf(x.get("tbl")).startsWith("cs_case_event")).count()).as("no FK on outbox/events (documented gap)").isZero();
        try { Db.exec("insert into cs_stage_record (case_id, seq, stage_code, state) values (gen_random_uuid(), 1, 'X', 'OPEN')"); throw new AssertionError("orphan stage accepted"); }
        catch (RuntimeException e) { assertThat(String.valueOf(e.getMessage()) + e.getCause()).containsIgnoringCase("foreign key"); }
    }

    @Test @DisplayName("E2E-DB-06 application ids follow CSP-yyyy-nnnnnnnnn and are unique across all cases")
    void applicationIdFormat() {
        Flow.submitNin();
        assertThat(Db.count("select count(*) from cs_case where application_id !~ '^(CSP-[0-9]{4}-[0-9]{9}|E2E-DUP-.*)$'")).isZero();
        assertThat(Db.count("select count(*) - count(distinct application_id) from cs_case")).isZero();
    }

    @Test @DisplayName("E2E-DB-07 optimistic-lock version on a case only ever increases, and equals the number of applied actions")
    void versionConsistency() {
        Flow.Case c = Flow.submitNin();
        Flow.stepOk(c.appId(), "ESCALATE");
        Map<String, Object> row = Db.caseRow(c.appId());
        assertThat(((Number) row.get("version")).longValue()).isEqualTo(Db.events(c.appId()).size() - 1L);
    }

    @Test @DisplayName("E2E-DB-08 closed_at is set iff the status is terminal in the workflow (CLEARED, REVERSAL_APPROVED)")
    void closedAtConsistency() {
        Flow.submitNin();
        assertThat(Db.count("select count(*) from cs_case where closed_at is not null and status not in ('CLEARED','REVERSAL_APPROVED')")).isZero();
        assertThat(Db.count("select count(*) from cs_case where closed_at is null and status in ('CLEARED','REVERSAL_APPROVED')")).isZero();
    }

    @Test @Tag("defect") @DisplayName("E2E-DB-09 KNOWN DEFECT: no NIN/AIN value may appear in the service log (Hibernate JDBC error logger prints the unique-key detail)")
    void noIdsInLogs() throws Exception {
        Flow.Case c = Flow.submitNin();
        Api.createCase(Users.SUBMITTER, TestData.caseBody("NIN", c.idValue(), TestData.uploadMandatory(Users.SUBMITTER, "NIN")), null);   // provokes the ALREADY_OPEN path
        Process p = new ProcessBuilder("docker", "compose", "logs", "--no-color", "--since", "2m", "service").directory(new java.io.File(Config.COMPOSE_DIR.isEmpty() ? "." : Config.COMPOSE_DIR)).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        p.waitFor();
        org.junit.jupiter.api.Assumptions.assumeTrue(out.length() > 100, "service logs not readable from here (E2E_COMPOSE_DIR not set)");
        assertThat(out).doesNotContain(c.idValue());
    }
}
