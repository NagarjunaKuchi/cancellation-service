package ug.go.nira.cancellation.integration;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * HTTP access to NIRA's ID system with its cookie-based login: POST the client id, secret key and app id, read the token from the
 * login response's cookie (default "Authorization") and send it back as a cookie. The token is kept until it expires (the cookie's
 * Max-Age, else tokenTtlSeconds) and one fresh login is made when a call is answered 401/403, as in the reference script.
 * Request paths contain identifiers, so errors and logs never include them.
 */
class NsisClient {
    private static final Logger log = LoggerFactory.getLogger(NsisClient.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    record Reply(int status, JsonNode body) {}

    private final CancellationProperties.Nsis cfg;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();
    private String token;
    private Instant tokenExpires = Instant.EPOCH;

    NsisClient(CancellationProperties.Nsis cfg) {
        require(cfg.baseUrl(), "cancellation.nsis.base-url");
        require(cfg.clientId(), "cancellation.nsis.client-id");
        require(cfg.secretKey(), "cancellation.nsis.secret-key");
        this.cfg = cfg;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(cfg.connectTimeoutSeconds())).build();
    }

    private static void require(String v, String name) {
        if (v == null || v.isBlank()) throw new IllegalStateException(name + " is required when cancellation.integration.mode=nsis");
    }

    Reply get(String pathAndQuery) { return send("GET", pathAndQuery, null); }

    Reply patch(String path, Object body) { return send("PATCH", path, body); }

    private Reply send(String method, String pathAndQuery, Object body) {
        for (int attempt = 0; ; attempt++) {
            String tok = token(attempt > 0);
            try {
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(cfg.baseUrl() + pathAndQuery))
                        .timeout(Duration.ofSeconds(cfg.readTimeoutSeconds()))
                        .header("Accept", "application/json")
                        .header("Cookie", cfg.tokenCookie() + "=" + tok);
                if (body == null) b.method(method, HttpRequest.BodyPublishers.noBody());
                else b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
                HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
                if ((r.statusCode() == 401 || r.statusCode() == 403) && attempt == 0) { invalidate(); continue; }   // token expired: log in again once
                return new Reply(r.statusCode(), parse(r.body()));
            } catch (IOException e) {
                throw new IllegalStateException("NSIS " + method + " failed: " + e.getClass().getSimpleName(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("NSIS " + method + " interrupted", e);
            }
        }
    }

    private JsonNode parse(String text) {
        if (text == null || text.isBlank()) return null;
        try { return json.readTree(text); } catch (tools.jackson.core.JacksonException e) { return null; }
    }

    private synchronized void invalidate() { token = null; tokenExpires = Instant.EPOCH; }

    private synchronized String token(boolean forceNew) {
        if (!forceNew && token != null && Instant.now().isBefore(tokenExpires.minusSeconds(30))) return token;
        login();
        return token;
    }

    private void login() {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("clientId", cfg.clientId());
        request.put("secretKey", cfg.secretKey());
        request.put("appId", cfg.appId());
        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put("id", cfg.authRequestId());
        wrapper.put("version", cfg.authRequestVersion());
        wrapper.put("requesttime", TS.format(Instant.now()));
        wrapper.put("metadata", Map.of());
        wrapper.put("request", request);
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(cfg.baseUrl() + cfg.authPath()))
                    .timeout(Duration.ofSeconds(cfg.readTimeoutSeconds()))
                    .header("Content-Type", "application/json").header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(wrapper))).build();
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) throw new IllegalStateException("NSIS login failed: HTTP " + r.statusCode());
            Pattern p = Pattern.compile("^\\s*" + Pattern.quote(cfg.tokenCookie()) + "=([^;]+)", Pattern.CASE_INSENSITIVE);
            for (String c : r.headers().allValues("set-cookie")) {
                Matcher m = p.matcher(c);
                if (!m.find()) continue;
                token = m.group(1);
                Matcher age = Pattern.compile("max-age=(\\d+)", Pattern.CASE_INSENSITIVE).matcher(c);
                tokenExpires = Instant.now().plusSeconds(age.find() ? Long.parseLong(age.group(1)) : cfg.tokenTtlSeconds());
                log.info("NSIS login ok");
                return;
            }
            throw new IllegalStateException("NSIS login answered without the " + cfg.tokenCookie() + " cookie");
        } catch (IOException e) {
            throw new IllegalStateException("NSIS login failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("NSIS login interrupted", e);
        }
    }

    /** First error code of a MOSIP-style answer ({"errors":[{"errorCode":...}]}), or null when there are none. */
    static String firstErrorCode(JsonNode body) {
        if (body == null) return null;
        JsonNode errs = body.get("errors");
        if (errs == null || !errs.isArray() || errs.isEmpty()) return null;
        JsonNode code = errs.get(0).get("errorCode");
        return code == null ? "UNKNOWN" : code.asText();
    }
}
