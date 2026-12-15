package ug.go.nira.cancellation.e2e.support;

import com.fasterxml.jackson.databind.JsonNode;
import io.restassured.RestAssured;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Test users defined by the realm used in the compose stack. Tokens are cached until shortly before expiry. */
public final class Users {
    private Users() {}
    public static final String SUBMITTER = "submitter", LEGAL1 = "legal1", LEGAL2 = "legal2", SUPERVISOR = "supervisor",
            DISTRICT = "district1", DIRECTOR = "director", ADMIN = "admin", AUDITOR = "auditor";

    private record Tok(String value, Instant expires) {}
    private static final Map<String, Tok> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> IDS = new ConcurrentHashMap<>();

    public static synchronized String token(String user) {
        Tok t = CACHE.get(user);
        if (t != null && t.expires().isAfter(Instant.now().plusSeconds(30))) return t.value();
        io.restassured.response.Response r = null;
        for (int attempt = 0; attempt < 3; attempt++) {       // Keycloak occasionally answers 401 to a burst of password logins
            r = RestAssured.given().contentType("application/x-www-form-urlencoded")
                .formParam("grant_type", "password").formParam("client_id", Config.CLIENT_ID)
                .formParam("username", user).formParam("password", Config.userPassword())
                .post(Config.TOKEN_URL);
            if (r.statusCode() == 200) break;
            try { Thread.sleep(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (r.statusCode() != 200) throw new IllegalStateException("Cannot get token for " + user + ": HTTP " + r.statusCode());
        JsonNode n = Json.parse(r.asString());
        Tok nt = new Tok(n.get("access_token").asText(), Instant.now().plusSeconds(n.get("expires_in").asLong()));
        CACHE.put(user, nt);
        return nt.value();
    }

    /** The service-side user id (JWT sub) of a test user. */
    public static String id(String user) {
        return IDS.computeIfAbsent(user, u -> Api.as(u).get("/me").then().statusCode(200).extract().path("id"));
    }

    /** Reverse lookup: which test user has this id? */
    public static String byId(String id) {
        for (String u : new String[]{SUBMITTER, LEGAL1, LEGAL2, SUPERVISOR, DISTRICT, DIRECTOR, ADMIN, AUDITOR})
            if (id(u).equals(id)) return u;
        throw new IllegalStateException("No test user has id " + id);
    }
}
