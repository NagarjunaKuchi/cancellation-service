package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import java.io.File;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import ug.go.nira.cancellation.e2e.support.*;

/**
 * Fault injection against the local Docker Compose stack: stops a dependency, observes behaviour, restores it.
 * Excluded from the default run. Run with:  mvn test -De2e.groups=fault -De2e.excludedGroups=none
 * NEVER point this at a shared or production environment: it stops containers.
 */
@Tag("fault")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ResilienceE2E extends BaseE2E {

    private static String compose(String... args) throws Exception {
        Assumptions.assumeFalse(Config.COMPOSE_DIR.isEmpty(), "E2E_COMPOSE_DIR is not set");
        List<String> cmd = new ArrayList<>(List.of("docker", "compose")); cmd.addAll(Arrays.asList(args));
        Process p = new ProcessBuilder(cmd).directory(new File(Config.COMPOSE_DIR)).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        assertThat(p.waitFor()).as(String.join(" ", cmd) + "\n" + out).isZero();
        return out;
    }

    private static int health() {
        try { return RestAssured.given().baseUri(Config.SERVICE_URL).config(Api.shortTimeouts()).get("/actuator/health").statusCode(); }
        catch (Exception e) { return -1; }
    }

    private static int readiness() {
        try { return RestAssured.given().baseUri(Config.SERVICE_URL).config(Api.shortTimeouts()).get("/actuator/health/readiness").statusCode(); }
        catch (Exception e) { return -1; }
    }

    @AfterAll static void restore() throws Exception { try { compose("start", "postgres", "keycloak"); } catch (Throwable ignored) { } }

    @Test @Order(1) @DisplayName("E2E-FLT-01 database outage: overall health goes DOWN, API answers with a server error (not a hang or 2xx), full recovery without restarting the service, data intact")
    void databaseOutage() throws Exception {
        Flow.Case c = Flow.submitNin();
        compose("stop", "postgres");
        try {
            await(Duration.ofSeconds(60), () -> health() != 200);
            System.out.println("OBSERVATION E2E-FLT-01: during DB outage /actuator/health=" + health() + " /actuator/health/readiness=" + readiness());
            long t0 = System.currentTimeMillis();
            Response r = Api.as(Users.LEGAL1).get("/queues");
            long ms = System.currentTimeMillis() - t0;
            assertThat(r.statusCode()).as(r.asString()).isGreaterThanOrEqualTo(500);
            assertThat(ms).as("fails reasonably fast").isLessThan(45_000);
            assertThat(r.asString()).doesNotContain("org.postgresql").doesNotContain("jdbc:");
        } finally { compose("start", "postgres"); }
        await(Duration.ofSeconds(120), () -> health() == 200);
        await(Duration.ofSeconds(60), () -> Api.as(Users.LEGAL1).get("/queues").statusCode() == 200);
        assertThat(Db.caseRow(c.appId()).get("status")).isEqualTo("UNDER_REVIEW");
        assertThat(Api.createCase(Users.SUBMITTER, TestData.validNinBody(Users.SUBMITTER), null).statusCode()).isEqualTo(201);
    }

    @Test @Order(2) @DisplayName("E2E-FLT-02 identity provider outage: already-issued tokens keep working or are refused cleanly; never a 5xx stack trace; recovery after restart")
    void identityProviderOutage() throws Exception {
        String token = Users.token(Users.LEGAL1);
        compose("stop", "keycloak");
        try {
            Response r = Api.withToken(token).get("/me");
            System.out.println("OBSERVATION E2E-FLT-02: /me with a previously issued token while Keycloak is down -> HTTP " + r.statusCode());
            assertThat(r.statusCode()).isIn(200, 401, 503);
            assertThat(r.asString()).doesNotContain("Exception").doesNotContain("at org.");
            assertThat(Api.anon().get("/me").statusCode()).isEqualTo(401);
        } finally { compose("start", "keycloak"); }
        await(Duration.ofSeconds(180), () -> { try { return Api.withToken(Users.token(Users.LEGAL1)).get("/me").statusCode() == 200; } catch (Exception e) { return false; } });
    }

    @Test @Order(3) @DisplayName("E2E-FLT-03 outbox survives a database restart: queued rows are delivered afterwards, none lost or duplicated")
    void outboxAcrossRestart() throws Exception {
        Flow.Case c = Flow.submitNin();
        compose("restart", "postgres");
        await(Duration.ofSeconds(120), () -> health() == 200);
        await(Duration.ofSeconds(90), () -> Db.outbox(c.appId()).size() >= 3 && Db.outbox(c.appId()).stream().allMatch(o -> "SENT".equals(o.get("state"))));
        List<Map<String, Object>> ob = Db.outbox(c.appId());
        assertThat(ob.stream().map(o -> o.get("dedupe_key")).distinct().count()).isEqualTo(ob.size());
    }
}
