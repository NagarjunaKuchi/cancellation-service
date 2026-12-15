package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.util.*;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/**
 * Performance SMOKE tests: modest concurrency on a single-node laptop/CI stack. These are sanity checks for errors and gross
 * latency regressions, NOT a load or capacity test. Thresholds are generous and environment dependent.
 * Run with:  mvn test -De2e.groups=perf -De2e.excludedGroups=none
 */
@Tag("perf")
class PerfSmokeE2E extends BaseE2E {

    private static long p95(List<Long> xs) { List<Long> s = new ArrayList<>(xs); Collections.sort(s); return s.get((int) Math.ceil(s.size() * 0.95) - 1); }

    @Test @DisplayName("E2E-PERF-01 40 concurrent reads (queues, search, detail) from 10 parallel callers: no errors, p95 under 3 s")
    void concurrentReads() {
        Flow.Case c = Flow.submitNin();
        List<Callable<long[]>> tasks = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            final int n = i;
            tasks.add(() -> { long t = System.nanoTime(); Response r = switch (n % 3) { case 0 -> Api.queues(Users.SUPERVISOR); case 1 -> Api.search(Users.SUPERVISOR, c.appId()); default -> Api.detail(Users.SUPERVISOR, c.appId()); };
                return new long[]{r.statusCode(), (System.nanoTime() - t) / 1_000_000}; });
        }
        List<long[]> res = parallel(tasks);
        List<Long> lat = res.stream().map(x -> x[1]).toList();
        System.out.println("PERF E2E-PERF-01 n=40 p50=" + lat.stream().sorted().toList().get(20) + "ms p95=" + p95(lat) + "ms max=" + Collections.max(lat) + "ms");
        assertThat(res).allSatisfy(x -> assertThat(x[0]).isEqualTo(200));
        assertThat(p95(lat)).isLessThan(3000);
    }

    @Test @DisplayName("E2E-PERF-02 20 distinct cases submitted concurrently: all 201, unique application ids, assignment spread over both officers")
    void concurrentSubmissions() {
        List<List<String>> docs = new ArrayList<>();
        for (int i = 0; i < 20; i++) docs.add(TestData.uploadMandatory(Users.SUBMITTER, "NIN"));
        List<Callable<long[]>> tasks = new ArrayList<>(); List<String> ids = Collections.synchronizedList(new ArrayList<>());
        for (List<String> d : docs) tasks.add(() -> { long t = System.nanoTime(); Response r = Api.createCase(Users.SUBMITTER, TestData.caseBody("NIN", TestData.nin(), d), null);
            if (r.statusCode() == 201) ids.add(r.path("applicationId")); return new long[]{r.statusCode(), (System.nanoTime() - t) / 1_000_000}; });
        List<long[]> res = parallel(tasks);
        List<Long> lat = res.stream().map(x -> x[1]).toList();
        System.out.println("PERF E2E-PERF-02 n=20 p95=" + p95(lat) + "ms max=" + Collections.max(lat) + "ms");
        assertThat(res).allSatisfy(x -> assertThat(x[0]).isEqualTo(201));
        assertThat(new HashSet<>(ids)).hasSize(20);
        Map<Object, Long> byOwner = new HashMap<>();
        for (String id : ids) byOwner.merge(Db.caseRow(id).get("assigned_to_id"), 1L, Long::sum);
        assertThat(byOwner).hasSize(2);
        assertThat(Collections.max(byOwner.values()) - Collections.min(byOwner.values())).as("round-robin balance " + byOwner).isLessThanOrEqualTo(4);
        assertThat(p95(lat)).isLessThan(8000);
    }

    @Test @DisplayName("E2E-PERF-03 outbox drains: 20 fresh cases are fully delivered within 90 s")
    void outboxDrain() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) ids.add(Flow.submitNin().appId());
        await(java.time.Duration.ofSeconds(90), () -> Db.count("select count(*) from cs_outbox o join cs_case c on c.id = o.case_id where c.application_id = any(?::text[]) and o.state <> 'SENT'", (Object) ids.toArray(new String[0])) == 0);
    }
}
