package ug.go.nira.cancellation.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("cancellation")
public record CancellationProperties(
        @DefaultValue Cors cors,
        @DefaultValue Directory directory,
        @DefaultValue Integration integration,
        @DefaultValue Storage storage,
        @DefaultValue Outbox outbox,
        @DefaultValue Reports reports) {

    public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {}

    /** type: static (dev/test, users listed below) or keycloak (admin API, service account - not verified against NIRA's realm). */
    public record Directory(@DefaultValue("static") String type, List<StaticUser> users,
                            String keycloakUrl, String realm, String clientId, String clientSecret) {}
    public record StaticUser(String id, String name, List<String> roles, String unit) {}

    /** mode: stub only for now. A real MOSIP/ID Repo/IDA adapter is not implemented. */
    public record Integration(@DefaultValue("none") String mode) {}

    public record Storage(@DefaultValue("./data/documents") String path) {}

    public record Outbox(@DefaultValue("8") int maxAttempts, @DefaultValue("5000") long pollMillis) {}

    /** Superset guest-token issuing. Not verified against a running Superset. Leave supersetUrl empty to disable. */
    public record Reports(String supersetUrl, String username, String password, List<String> dashboards) {}
}
