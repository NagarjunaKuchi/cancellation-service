package ug.go.nira.cancellation.admin;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.security.*;

/**
 * Issues Apache Superset guest tokens for embedded dashboards. The Superset service account credentials stay on the
 * server; the browser only receives a short-lived guest token. UNVERIFIED against a running Superset (login and
 * guest_token endpoints per Superset's REST API; CSRF handling and the RLS clause shape need a live check).
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private static final Set<String> ALLOWED_ROLES = Set.of("LEGAL_SUPERVISOR", "EXECUTIVE_DIRECTOR", "SYSTEM_ADMIN", "AUDITOR");
    private final CancellationProperties.Reports cfg;
    private final ActorResolver actors;
    private final RestClient http = RestClient.create();

    public ReportController(CancellationProperties p, ActorResolver actors) { this.cfg = p.reports(); this.actors = actors; }

    @GetMapping("/guest-token")
    @SuppressWarnings("unchecked")
    Map<String, String> guestToken(@RequestParam("dashboard") String dashboard) {
        Actor a = actors.current();
        if (!a.hasAny(ALLOWED_ROLES)) throw ApiException.forbidden("Your role cannot view reports");
        if (cfg.supersetUrl() == null || cfg.supersetUrl().isBlank()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "REPORTS_DISABLED", "Reports are not configured");
        if (cfg.dashboards() == null || !cfg.dashboards().contains(dashboard)) throw ApiException.notFound("Dashboard");
        Map<String, Object> login = http.post().uri(cfg.supersetUrl() + "/api/v1/security/login")
                .body(Map.of("username", cfg.username(), "password", cfg.password(), "provider", "db", "refresh", true)).retrieve().body(Map.class);
        String access = String.valueOf(login.get("access_token"));
        Map<String, Object> body = Map.of(
                "user", Map.of("username", a.id(), "first_name", a.name(), "last_name", "-"),
                "resources", List.of(Map.of("type", "dashboard", "id", dashboard)),
                "rls", List.of());    // roles allowed here see all cases; add clauses here when a scoped role is introduced
        Map<String, Object> r = http.post().uri(cfg.supersetUrl() + "/api/v1/security/guest_token/")
                .header("Authorization", "Bearer " + access).body(body).retrieve().body(Map.class);
        return Map.of("token", String.valueOf(r.get("token")));
    }
}
