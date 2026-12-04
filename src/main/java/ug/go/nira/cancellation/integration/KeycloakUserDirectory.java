package ug.go.nira.cancellation.integration;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * Keycloak admin-API directory using a service account (client credentials).
 * NOT VERIFIED against NIRA's Keycloak: requires the service account to hold view-users / view-realm
 * (realm-management) and users to carry a "unit" attribute for unit-scoped pools.
 */
@Component
@ConditionalOnProperty(name = "cancellation.directory.type", havingValue = "keycloak")
public class KeycloakUserDirectory implements UserDirectory {
    private record Token(String value, long expiresAtMs) {}
    private final RestClient http = RestClient.create();
    private final CancellationProperties.Directory cfg;
    private final AtomicReference<Token> token = new AtomicReference<>();

    public KeycloakUserDirectory(CancellationProperties p) { this.cfg = p.directory(); }

    private String token() {
        Token t = token.get();
        if (t != null && t.expiresAtMs() > System.currentTimeMillis() + 10_000) return t.value();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials"); form.add("client_id", cfg.clientId()); form.add("client_secret", cfg.clientSecret());
        @SuppressWarnings("unchecked")
        Map<String, Object> r = http.post().uri(cfg.keycloakUrl() + "/realms/" + cfg.realm() + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
        Token n = new Token((String) r.get("access_token"), System.currentTimeMillis() + ((Number) r.get("expires_in")).longValue() * 1000);
        token.set(n);
        return n.value();
    }

    @SuppressWarnings("unchecked")
    private DirUser map(Map<String, Object> u) {
        Map<String, List<String>> attrs = (Map<String, List<String>>) u.getOrDefault("attributes", Map.of());
        String unit = attrs.containsKey("unit") && !attrs.get("unit").isEmpty() ? attrs.get("unit").get(0) : null;
        String name = ((String) u.getOrDefault("firstName", "") + " " + (String) u.getOrDefault("lastName", "")).trim();
        return new DirUser((String) u.get("id"), name.isEmpty() ? (String) u.get("username") : name, unit);
    }

    @Override @SuppressWarnings("unchecked")
    public List<DirUser> usersInRole(String role, String unit) {
        List<Map<String, Object>> raw = http.get().uri(cfg.keycloakUrl() + "/admin/realms/" + cfg.realm() + "/roles/" + role + "/users?max=1000")
                .header("Authorization", "Bearer " + token()).retrieve().body(List.class);
        return raw.stream().filter(u -> !Boolean.FALSE.equals(u.get("enabled"))).map(this::map)
                .filter(u -> unit == null || unit.equals(u.unit())).sorted(Comparator.comparing(DirUser::id)).toList();
    }

    @Override @SuppressWarnings("unchecked")
    public Optional<DirUser> find(String id) {
        try {
            Map<String, Object> u = http.get().uri(cfg.keycloakUrl() + "/admin/realms/" + cfg.realm() + "/users/" + id)
                    .header("Authorization", "Bearer " + token()).retrieve().body(Map.class);
            return Optional.of(map(u));
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) { return Optional.empty(); }
    }
}
