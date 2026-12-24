package ug.go.nira.cancellation.integration;

import tools.jackson.databind.JsonNode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * Real adapters for NIRA's ID Repository (cancellation.integration.mode=nsis).
 * Supplied by NIRA: validate a NIN, read its details with history, and deactivate / re-activate (PATCH identity). Nothing else.
 * The stop-list set/clear and status-push calls have no known API: they fail (default) or are skipped with a
 * warning (cancellation.nsis.unsupported=skip). They never pretend to have reached NIRA.
 * UNVERIFIED against NIRA's real responses: attribute names, status words and date formats are configuration (see Nsis properties).
 * Identifiers are personal data: they are never logged or placed in exception messages.
 */
class NsisGateways implements Gateways.IdentityRegistry, Gateways.IdentityLookup, Gateways.IdLifecycle {
    private static final Logger log = LoggerFactory.getLogger(NsisGateways.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    private final CancellationProperties.Nsis cfg;
    private final NsisClient client;
    private final Pattern ainPattern;
    private final List<DateTimeFormatter> dobFormats = new ArrayList<>();

    NsisGateways(CancellationProperties.Nsis cfg, NsisClient client) {
        this.cfg = cfg;
        this.client = client;
        this.ainPattern = cfg.ainPattern() == null || cfg.ainPattern().isBlank() ? null : Pattern.compile(cfg.ainPattern());
        for (String f : cfg.dobFormats()) dobFormats.add(DateTimeFormatter.ofPattern(f.trim()));
    }

    // ---- reads -------------------------------------------------------------------------------------------------

    @Override
    public Optional<Gateways.IdentityRecord> find(String idValue) {
        return fetch(idValue, false).map(d -> new Gateways.IdentityRecord(d.idType, idValue, d.status, d.dob));
    }

    @Override
    public Gateways.IdentityInfo lookup(String idType, String idValue) {
        return find(idValue).map(r -> new Gateways.IdentityInfo(true, r.dateOfBirth(), r.status())).orElse(new Gateways.IdentityInfo(false, null, null));
    }

    @Override
    public Optional<Gateways.IdentityProfile> profile(String idValue) {
        return fetch(idValue, true).map(d -> {
            var f = cfg.fields();
            JsonNode id = d.identity;
            return new Gateways.IdentityProfile(d.idType, idValue, text(id, f.surname()), text(id, f.givenName()), text(id, f.otherName()),
                    text(id, f.registrationType()), text(id, f.gender()), text(id, f.maritalStatus()), text(id, f.nationality()), d.dob,
                    text(id, f.country()), text(id, f.district()), text(id, f.county()), text(id, f.subCounty()), text(id, f.parish()), text(id, f.village()),
                    text(id, f.address()), documents(d.response, f.documents()));
        });
    }

    private record Details(String idType, String status, LocalDate dob, JsonNode identity, JsonNode response) {}

    private Optional<Details> fetch(String idValue, boolean history) {
        String type = isAin(idValue) ? "AIN" : "NIN";
        String handle = idValue.toLowerCase(Locale.ROOT) + "@" + cfg.ninHandle();   // the ID Repository keeps AINs under the NIN handle too
        // the handle is URL-encoded as a whole, so "@" becomes %40 as in NIRA's own history example
        String path = cfg.identityPath() + "/idvid/" + URLEncoder.encode(handle, StandardCharsets.UTF_8) + "?" + cfg.idvidQuery() + (history ? "&includeHistory=true" : "");
        var reply = client.get(path);
        String err = NsisClient.firstErrorCode(reply.body());
        if (reply.status() == 404 || (err != null && cfg.notFoundCodes().contains(err))) return Optional.empty();
        if (reply.status() / 100 != 2) throw new IllegalStateException("NSIS identity lookup failed: HTTP " + reply.status() + (err == null ? "" : " " + err));
        if (err != null) throw new IllegalStateException("NSIS identity lookup rejected: " + err);
        JsonNode resp = reply.body() == null ? null : reply.body().get("response");
        if (resp == null || resp.isNull()) throw new IllegalStateException("NSIS identity lookup answered without a response object");
        JsonNode identity = resp.get("identity");
        return Optional.of(new Details(type, mapStatus(text(resp, "status")), parseDate(text(identity, cfg.dobField())), identity, resp));
    }

    boolean isAin(String v) { return ainPattern != null && ainPattern.matcher(v).find(); }

    private String mapStatus(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (cfg.deceasedStatuses().stream().anyMatch(s::equalsIgnoreCase)) return "DECEASED";
        if (cfg.activeStatuses().stream().anyMatch(s::equalsIgnoreCase)) return "ACTIVE";
        return s.toUpperCase(Locale.ROOT);
    }

    private LocalDate parseDate(String v) {
        if (v == null || v.isBlank()) return null;
        for (var f : dobFormats) {
            try { return LocalDate.parse(v.trim(), f); } catch (DateTimeParseException ignored) { /* try the next format */ }
        }
        log.warn("NSIS date of birth is in none of the configured formats {}", dobFormats);
        return null;
    }

    /** Plain value, or the preferred-language entry of a MOSIP [{language,value}] array (else the first entry). */
    String text(JsonNode node, String field) {
        if (node == null || field == null || field.isBlank()) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) return null;
        if (v.isArray()) {
            JsonNode pick = null;
            for (JsonNode e : v) {
                if (pick == null) pick = e;
                if (e.isObject() && cfg.preferredLanguage().equalsIgnoreCase(e.path("language").asText())) { pick = e; break; }
            }
            return pick == null ? null : pick.isObject() ? blankToNull(pick.path("value").asText(null)) : blankToNull(pick.asText());
        }
        if (v.isObject()) return blankToNull(v.path("value").asText(null));
        return blankToNull(v.asText());
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }

    private List<String> documents(JsonNode response, String field) {
        List<String> out = new ArrayList<>();
        JsonNode docs = response == null ? null : response.get(field);
        if (docs != null && docs.isArray()) for (JsonNode d : docs) {
            String name = d.isTextual() ? d.asText() : blankToNull(d.path("category").asText(null));
            if (name != null) out.add(name);
        }
        return out;
    }

    // ---- writes ------------------------------------------------------------------------------------------------

    @Override public void deactivate(String t, String v, String a) { updateStatus("deactivate", cfg.deactivatedStatus(), v, a); }
    @Override public void reactivate(String t, String v, String a) { updateStatus("reactivate", cfg.activatedStatus(), v, a); }

    /** Sets the identity's status. Reads it first: one that already has it is left alone (the outbox may call twice), and the update needs its uin and schema version. */
    private void updateStatus(String op, String status, String idValue, String applicationId) {
        Details d = fetch(idValue, false).orElseThrow(() -> new IllegalStateException("NSIS " + op + ": identity not found"));
        if (status.equalsIgnoreCase(text(d.response, "status"))) { log.info("NSIS {}: already {}, app={}", op, status, applicationId); return; }
        String uin = text(d.identity, cfg.uinField());
        if (uin == null) uin = text(d.response, cfg.uinField());
        if (uin == null) throw new IllegalStateException("NSIS " + op + ": the identity has no " + cfg.uinField());

        Map<String, Object> identity = new LinkedHashMap<>();
        JsonNode schema = d.identity == null ? null : d.identity.get(cfg.schemaVersionField());
        if (schema != null && schema.isNumber()) identity.put(cfg.schemaVersionField(), schema.numberValue());
        else if (schema != null && !schema.isNull()) identity.put(cfg.schemaVersionField(), schema.asText());
        identity.put(cfg.ninField(), idValue);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("status", status);
        request.put("identity", identity);
        request.put("registrationId", applicationId + "-" + System.currentTimeMillis());   // NIRA refuses a registrationId it has seen before (IDR-IDC-012)
        request.put("uin", uin);
        request.put(cfg.ninField().toLowerCase(Locale.ROOT), idValue);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", cfg.updateRequestId());
        body.put("version", cfg.updateRequestVersion());
        body.put("requesttime", TS.format(Instant.now()));
        body.put("metadata", Map.of());
        body.put("request", request);

        var reply = client.patch(cfg.identityPath() + "/", body);
        String err = NsisClient.firstErrorCode(reply.body());
        if (reply.status() / 100 != 2 || err != null)
            throw new IllegalStateException("NSIS " + op + " failed: HTTP " + reply.status() + (err == null ? "" : " " + err));
        log.info("NSIS {} ok app={}", op, applicationId);
    }

    @Override public void setStopListed(String t, String v, String a) { unsupported("set-stoplisted", a); }
    @Override public void clearStopList(String t, String v, String a) { unsupported("clear-stoplist", a); }
    @Override public void sendStatus(String t, String v, String a, String s) { unsupported("send-status", a); }

    private void unsupported(String op, String app) {
        if ("skip".equalsIgnoreCase(cfg.unsupported())) { log.warn("NSIS {} is not available (no NIRA API supplied): skipped app={}", op, app); return; }
        throw new IllegalStateException("NSIS " + op + " has no NIRA API yet (set cancellation.nsis.unsupported=skip to ignore)");
    }
}
