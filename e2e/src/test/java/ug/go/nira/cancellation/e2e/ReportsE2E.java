package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/** GET /reports/guest-token : authorisation and configuration behaviour. Superset itself is not exercised (dashboards are not configured in the default stack). */
@Tag("reports")
class ReportsE2E extends BaseE2E {

    @Test @DisplayName("E2E-REP-01 anonymous is 401; roles without report access are 403")
    void authorisation() {
        assertThat(Api.anon().queryParam("dashboard", "x").get("/reports/guest-token").statusCode()).isEqualTo(401);
        for (String u : new String[]{Users.SUBMITTER, Users.LEGAL1, Users.DISTRICT})
            assertThat(Api.as(u).queryParam("dashboard", "x").get("/reports/guest-token").statusCode()).as(u).isEqualTo(403);
    }

    @Test @DisplayName("E2E-REP-02 permitted roles get 503 REPORTS_DISABLED when reports are off, or 404 for an unlisted dashboard when on; never a token for an unlisted dashboard")
    void configuration() {
        for (String u : new String[]{Users.SUPERVISOR, Users.DIRECTOR, Users.ADMIN, Users.AUDITOR}) {
            Response r = Api.as(u).queryParam("dashboard", "e2e-not-listed").get("/reports/guest-token");
            assertThat(r.statusCode()).as(u + " " + r.asString()).isIn(503, 404);
            assertThat(r.asString()).doesNotContain("token\"");
            System.out.println("OBSERVATION E2E-REP-02: " + u + " -> HTTP " + r.statusCode() + " " + r.path("code"));
        }
    }

    @Test @DisplayName("E2E-REP-03 missing dashboard parameter gives 400")
    void missingParam() {
        assertThat(Api.as(Users.ADMIN).get("/reports/guest-token").statusCode()).isEqualTo(400);
    }
}
