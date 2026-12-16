package ug.go.nira.cancellation.integration;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * Sends SMS and e-mail through MOSIP's kernel-notification-service (POST /sms/send, POST /email/send).
 * That service answers 200 even when it rejects a request and reports the problem in an "errors" array, so a non-empty
 * array is treated as a failure and the outbox retries. A 200 without errors means the request was accepted, not that the
 * message was delivered (the service sends asynchronously and only logs gateway failures).
 * UNVERIFIED against NIRA's deployment: authentication scheme, role names and the wrapper ids/versions.
 */
class MosipNotifier implements Gateways.Notifier {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    private final CancellationProperties.Notification cfg;
    private final RestClient http;
    private String token;
    private Instant tokenExpires = Instant.EPOCH;

    MosipNotifier(CancellationProperties.Notification cfg) {
        if (cfg.baseUrl() == null || cfg.baseUrl().isBlank()) throw new IllegalStateException("cancellation.notification.base-url is required when notifier=mosip");
        this.cfg = cfg;
        this.http = RestClient.create();
    }

    @Override
    public void send(String channel, String recipient, String subject, String body) {
        try {
            Map<?, ?> resp = switch (channel) {
                case "SMS" -> sms(recipient, body);
                case "EMAIL" -> email(recipient, subject, body);
                default -> throw new IllegalArgumentException("Unknown channel " + channel);
            };
            if (resp != null && resp.get("errors") instanceof List<?> errs && !errs.isEmpty())
                throw new IllegalStateException("Notification service rejected the " + channel + " request: " + errs.get(0));
        } catch (RestClientException e) {
            throw new IllegalStateException("Notification service call failed (" + channel + "): " + e.getMessage(), e);   // recipient never in the message
        }
    }

    private Map<?, ?> sms(String number, String message) {
        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put("id", cfg.requestId());
        wrapper.put("version", cfg.requestVersion());
        wrapper.put("requesttime", TS.format(Instant.now()));
        wrapper.put("request", Map.of("number", number, "message", message));
        return http.post().uri(cfg.baseUrl() + "/sms/send").headers(this::auth).contentType(MediaType.APPLICATION_JSON).body(wrapper).retrieve().body(Map.class);
    }

    private Map<?, ?> email(String to, String subject, String content) {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("mailTo", to);
        form.add("mailSubject", subject == null ? "" : subject);
        form.add("mailContent", content);
        return http.post().uri(cfg.baseUrl() + "/email/send").headers(this::auth).contentType(MediaType.MULTIPART_FORM_DATA).body(form).retrieve().body(Map.class);
    }

    private void auth(org.springframework.http.HttpHeaders h) {
        String t = bearer();
        if (t != null) h.setBearerAuth(t);
    }

    /** OAuth2 client-credentials token, cached until shortly before it expires. Blank token-url = no authentication header. */
    private synchronized String bearer() {
        if (cfg.tokenUrl() == null || cfg.tokenUrl().isBlank()) return null;
        if (token != null && Instant.now().isBefore(tokenExpires.minusSeconds(30))) return token;
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", cfg.clientId());
        form.add("client_secret", cfg.clientSecret());
        Map<?, ?> r = http.post().uri(cfg.tokenUrl()).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
        token = String.valueOf(r.get("access_token"));
        tokenExpires = Instant.now().plusSeconds(r.get("expires_in") instanceof Number n ? n.longValue() : 60);
        return token;
    }
}
