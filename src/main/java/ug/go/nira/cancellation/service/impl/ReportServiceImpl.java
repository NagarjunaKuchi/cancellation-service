package ug.go.nira.cancellation.service.impl;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.dto.Dtos.GuestToken;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.CancellationProperties;
import ug.go.nira.cancellation.service.ReportService;

/**
 * Issues Apache Superset guest tokens for embedded dashboards. The service-account credentials stay on the server;
 * the browser only receives a short-lived guest token. UNVERIFIED against a running Superset (login and guest_token
 * endpoints per Superset's REST API). Verified once against Superset 4.1.2 in the sandbox (login, CSRF, guest token).
 */
@Service
class ReportServiceImpl implements ReportService {
    private static final Set<String> ALLOWED_ROLES = Set.of("LEGAL_SUPERVISOR", "EXECUTIVE_DIRECTOR", "SYSTEM_ADMIN", "AUDITOR");

    private final CancellationProperties.Reports cfg;
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ReportServiceImpl.class);
    private final RestClient http = RestClient.create();

    ReportServiceImpl(CancellationProperties props) { this.cfg = props.reports(); }

    @Override
    @SuppressWarnings("unchecked")
    public GuestToken guestToken(Actor actor, String dashboardId) {
        if (!actor.hasAny(ALLOWED_ROLES)) throw ApiException.forbidden("Your role cannot view reports");
        if (cfg.supersetUrl() == null || cfg.supersetUrl().isBlank()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "REPORTS_DISABLED", "Reports are not configured");
        if (cfg.dashboards() == null || !cfg.dashboards().contains(dashboardId)) throw ApiException.notFound("Dashboard");
        String base = cfg.supersetUrl();
        try {
            Map<String, Object> login = http.post().uri(base + "/api/v1/security/login")
                    .body(Map.of("username", cfg.username(), "password", cfg.password(), "provider", "db", "refresh", true)).retrieve().body(Map.class);
            String access = String.valueOf(login.get("access_token"));
            // Superset protects POSTs with CSRF: fetch a token and send it back together with the session cookie it was issued for.
            var csrfResp = http.get().uri(base + "/api/v1/security/csrf_token/").header("Authorization", "Bearer " + access).retrieve().toEntity(Map.class);
            String csrf = String.valueOf(csrfResp.getBody().get("result"));
            String cookie = csrfResp.getHeaders().getOrEmpty("Set-Cookie").stream().map(c -> c.split(";", 2)[0]).collect(java.util.stream.Collectors.joining("; "));
            Map<String, Object> body = Map.of(
                    "user", Map.of("username", actor.id(), "first_name", actor.name(), "last_name", "-"),
                    "resources", List.of(Map.of("type", "dashboard", "id", dashboardId)),
                    "rls", List.of());    // roles allowed here see all cases; add clauses here when a scoped role is introduced
            Map<String, Object> r = http.post().uri(base + "/api/v1/security/guest_token/")
                    .header("Authorization", "Bearer " + access).header("X-CSRFToken", csrf).header("Referer", base).header("Cookie", cookie)
                    .body(body).retrieve().body(Map.class);
            return new GuestToken(String.valueOf(r.get("token")));
        } catch (org.springframework.web.client.RestClientException e) {
            log.error("Superset guest-token request failed: {}", e.getMessage());
            // never echo Superset's response to the browser; the cause stays in the server log
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REPORTS_UNAVAILABLE", "The reporting service did not answer correctly");
        }
    }
}
