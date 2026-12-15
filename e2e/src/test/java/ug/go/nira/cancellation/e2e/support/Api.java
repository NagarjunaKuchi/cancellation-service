package ug.go.nira.cancellation.e2e.support;

import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Thin API client over REST Assured: one method per endpoint, no assertions (tests assert). */
public final class Api {
    private Api() {}

    static {
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
        RestAssured.config = RestAssuredConfig.config().httpClient(HttpClientConfig.httpClientConfig()
                .setParam("http.connection.timeout", 5000).setParam("http.socket.timeout", 60000));
    }

    /** Tight timeouts for probes that must not hang while a dependency is down. */
    public static RestAssuredConfig shortTimeouts() {
        return RestAssuredConfig.config().httpClient(HttpClientConfig.httpClientConfig()
                .setParam("http.connection.timeout", 3000).setParam("http.socket.timeout", 5000));
    }

    public static RequestSpecification anon() {
        return RestAssured.given().baseUri(Config.BASE_URL).accept(ContentType.JSON);
    }

    public static RequestSpecification as(String user) {
        return anon().auth().oauth2(Users.token(user));
    }

    public static RequestSpecification withToken(String token) {
        return anon().header("Authorization", "Bearer " + token);
    }

    // ---- documents ----
    public static Response upload(String user, String docType, String fileName, byte[] bytes, String mime) {
        return as(user).multiPart("docType", docType)
                .multiPart("file", fileName, bytes, mime).post("/documents");
    }

    /** Uploads a valid small PDF and returns the document id. */
    public static String uploadOk(String user, String docType) {
        Response r = upload(user, docType, "e2e-" + docType.replaceAll("\\W", "_") + ".pdf", TestData.pdf(), "application/pdf");
        if (r.statusCode() != 200) throw new IllegalStateException("upload failed: " + r.statusCode() + " " + r.asString());
        return r.path("id");
    }

    // ---- cases ----
    public static Response createCase(String user, Map<String, Object> body, String idempotencyKey) {
        RequestSpecification s = as(user).contentType(ContentType.JSON);
        if (idempotencyKey != null) s = s.header("Idempotency-Key", idempotencyKey);
        return s.body(Json.write(body)).post("/cases");
    }

    public static Response detail(String user, String appId) { return as(user).get("/cases/{id}", appId); }

    public static Response search(String user, String q) { return as(user).queryParam("q", q).get("/cases"); }

    public static Response act(String user, String appId, String action, Long expectedVersion,
                               Map<String, Object> data, String comment, List<String> documentIds) {
        Map<String, Object> b = new LinkedHashMap<>();
        if (action != null) b.put("action", action);
        if (expectedVersion != null) b.put("expectedVersion", expectedVersion);
        if (comment != null) b.put("comment", comment);
        if (data != null) b.put("data", data);
        if (documentIds != null) b.put("documentIds", documentIds);
        return as(user).contentType(ContentType.JSON).body(Json.write(b)).post("/cases/{id}/actions", appId);
    }

    public static Response queues(String user) { return as(user).get("/queues"); }

    public static Response queue(String user, String code, Integer page, Integer size) {
        RequestSpecification s = as(user);
        if (page != null) s = s.queryParam("page", page);
        if (size != null) s = s.queryParam("size", size);
        return s.get("/queues/{c}/cases", code);
    }

    // ---- reference data / workflow ----
    public static List<Map<String, Object>> refData(String user, String type) {
        return as(user).get("/ref-data/{t}", type).then().statusCode(200).extract().path("$");
    }

    public static String firstRef(String type) { return (String) refData(Users.SUBMITTER, type).get(0).get("code"); }
}
