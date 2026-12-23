package ug.go.nira.cancellation.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import ug.go.nira.cancellation.security.CancellationProperties;

/** Talks to a local fake of NIRA's ID Repository: login cookie, re-login on 401, request shapes, answers and errors. Response shapes are assumptions, not NIRA's. */
class NsisGatewaysTest {
    record Seen(String method, String uri, String cookie, String body) {}
    HttpServer server;
    List<Seen> seen = new CopyOnWriteArrayList<>();
    AtomicInteger logins = new AtomicInteger();
    volatile String status = "ACTIVATED";
    volatile boolean notFound;
    volatile int rejectOnce;            // answer 401 this many times before accepting
    volatile String patchAnswer = "{\"response\":{\"status\":\"success\"},\"errors\":[]}";
    String base;

    static final String DETAILS = "{\"response\":{\"status\":\"%s\",\"identity\":{\"UIN\":\"7507982380\",\"IDSchemaVersion\":9.4,\"NIN\":\"CF967507982380\","
            + "\"surname\":[{\"language\":\"eng\",\"value\":\"Davis\"}],\"givenName\":[{\"language\":\"eng\",\"value\":\"James\"}],"
            + "\"dateOfBirth\":\"12/08/1990\",\"applicantPlaceOfResidenceDistrict\":[{\"language\":\"eng\",\"value\":\"KIBAALE (16)\"}],\"otherNames\":[{\"language\":\"eng\",\"value\":\"Rani\"}],\"homePhoneNumber\":\"0749599444\"},\"documents\":[{\"category\":\"Passport Copy\"}]},\"errors\":[]}";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String path = ex.getRequestURI().getRawPath();
            int code = 200;
            String answer;
            if (path.equals("/v1/authmanager/authenticate/clientidsecretkey")) {
                ex.getResponseHeaders().add("Set-Cookie", "Authorization=tok-" + logins.incrementAndGet() + "; Max-Age=600; Path=/; HttpOnly");
                answer = "{\"response\":{\"status\":\"success\"}}";
                seen.add(new Seen(ex.getRequestMethod(), path, null, body));
            } else {
                seen.add(new Seen(ex.getRequestMethod(), ex.getRequestURI().toString(), ex.getRequestHeaders().getFirst("Cookie"), body));
                if (rejectOnce > 0) { rejectOnce--; code = 401; answer = "{}"; }
                else if (ex.getRequestMethod().equals("PATCH")) answer = patchAnswer;
                else if (notFound) answer = "{\"response\":null,\"errors\":[{\"errorCode\":\"IDR-IDC-007\",\"message\":\"No Record(s) found\"}]}";
                else answer = DETAILS.formatted(status);
            }
            byte[] b = answer.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(code, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() { server.stop(0); }

    NsisGateways gw(Map<String, String> extra) {
        Map<String, Object> m = new HashMap<>();
        m.put("cancellation.nsis.base-url", base);
        m.put("cancellation.nsis.client-id", "cid");
        m.put("cancellation.nsis.secret-key", "sec");
        m.putAll(extra);
        var props = new Binder(new MapConfigurationPropertySource(m)).bind("cancellation", CancellationProperties.class).get();
        return new NsisGateways(props.nsis(), new NsisClient(props.nsis()));
    }

    NsisGateways gw() { return gw(Map.of()); }

    @Test
    void loginPostsCredentialsInTheWrapperAndTheCookieIsSentBack() {
        gw().find("CF967507982380");
        Seen login = seen.get(0);
        assertThat(login.method()).isEqualTo("POST");
        assertThat(login.body()).contains("\"clientId\":\"cid\"").contains("\"secretKey\":\"sec\"").contains("\"appId\":\"admin\"").contains("\"requesttime\"");
        assertThat(seen.get(1).cookie()).isEqualTo("Authorization=tok-1");
    }

    @Test
    void validationUsesTheLowerCasedHandleAndMapsStatusAndDate() {
        var rec = gw().find("CF967507982380").orElseThrow();
        assertThat(seen.get(1).uri()).isEqualTo("/idrepository/v1/identity/idvid/cf967507982380%40nin?type=all&idType=handle");
        assertThat(rec.status()).isEqualTo("ACTIVE");
        assertThat(rec.idType()).isEqualTo("NIN");
        assertThat(rec.dateOfBirth()).isEqualTo(LocalDate.of(1990, 8, 12));
        assertThat(gw().lookup("NIN", "CF967507982380").exists()).isTrue();
    }

    @Test
    void detailsAskForHistoryAndReadLanguageEntries() {
        var p = gw().profile("CF967507982380").orElseThrow();
        assertThat(seen.get(seen.size() - 1).uri()).endsWith("&includeHistory=true");
        assertThat(p.surname()).isEqualTo("Davis");
        assertThat(p.givenName()).isEqualTo("James");
        assertThat(p.district()).isEqualTo("KIBAALE (16)");
        assertThat(p.otherName()).isEqualTo("Rani");
        assertThat(p.nationality()).isNull();
        assertThat(p.documents()).containsExactly("Passport Copy");
    }

    @Test
    void noRecordIsEmptyNotAnError() {
        notFound = true;
        assertThat(gw().find("CF000000000000")).isEmpty();
        assertThat(gw().lookup("NIN", "CF000000000000").exists()).isFalse();
    }

    @Test
    void otherStatusesPassThroughAndDeceasedIsConfigurable() {
        status = "BLOCKED";
        assertThat(gw().find("CF967507982380").orElseThrow().status()).isEqualTo("BLOCKED");
        assertThat(gw(Map.of("cancellation.nsis.deceased-statuses", "BLOCKED")).find("CF967507982380").orElseThrow().status()).isEqualTo("DECEASED");
    }

    @Test
    void anExpiredTokenTriggersOneNewLoginAndTheCallIsRepeated() {
        var g = gw();
        g.find("CF967507982380");
        rejectOnce = 1;
        assertThat(g.find("CF967507982380")).isPresent();
        assertThat(logins.get()).isEqualTo(2);
        assertThat(seen.get(seen.size() - 1).cookie()).isEqualTo("Authorization=tok-2");
    }

    @Test
    void theTokenIsReusedBetweenCalls() {
        var g = gw();
        g.find("CF967507982380");
        g.find("CF967507982380");
        assertThat(logins.get()).isEqualTo(1);
    }

    @Test
    void deactivateReadsThenPatchesWithTheNiraBodyShape() {
        gw().deactivate("NIN", "CF967507982380", "CSP-1");
        Seen patch = seen.stream().filter(s -> s.method().equals("PATCH")).findFirst().orElseThrow();
        assertThat(patch.uri()).isEqualTo("/idrepository/v1/identity/");
        assertThat(patch.cookie()).isEqualTo("Authorization=tok-1");
        assertThat(patch.body()).contains("\"id\":\"mosip.id.update\"").contains("\"version\":\"v1\"").contains("\"status\":\"DEACTIVATED\"")
                .contains("\"IDSchemaVersion\":9.4").contains("\"NIN\":\"CF967507982380\"").contains("\"uin\":\"7507982380\"")
                .contains("\"nin\":\"CF967507982380\"").contains("\"registrationId\":\"CSP-1-");
    }

    @Test
    void reactivatePatchesTheActivatedStatusWithANewRegistrationId() throws Exception {
        var g = gw();
        g.deactivate("NIN", "CF967507982380", "CSP-1");
        Thread.sleep(5);
        status = "DEACTIVATED";
        g.reactivate("NIN", "CF967507982380", "CSP-1");
        var patches = seen.stream().filter(s -> s.method().equals("PATCH")).map(Seen::body).toList();
        assertThat(patches).hasSize(2);
        assertThat(patches.get(1)).contains("\"status\":\"ACTIVATED\"");
        assertThat(patches.stream().map(b -> b.replaceAll(".*\"registrationId\":\"([^\"]+)\".*", "$1")).distinct()).hasSize(2);
    }

    @Test
    void reactivateIsIdempotent() {
        gw().reactivate("NIN", "CF967507982380", "CSP-1");
        assertThat(seen.stream().noneMatch(s -> s.method().equals("PATCH"))).isTrue();
    }

    @Test
    void deactivateIsIdempotent() {
        status = "DEACTIVATED";
        gw().deactivate("NIN", "CF967507982380", "CSP-1");
        assertThat(seen.stream().noneMatch(s -> s.method().equals("PATCH"))).isTrue();
    }

    @Test
    void aRejectedDeactivateFailsWithoutTheIdentifierInTheMessage() {
        patchAnswer = "{\"response\":null,\"errors\":[{\"errorCode\":\"IDR-IDC-999\",\"message\":\"x\"}]}";
        assertThatThrownBy(() -> gw().deactivate("NIN", "CF967507982380", "CSP-1")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IDR-IDC-999").hasMessageNotContaining("CF967507982380");
    }

    @Test
    void callsWithoutAnNiraApiFailByDefaultAndCanBeSkipped() {
        assertThatThrownBy(() -> gw().setStopListed("NIN", "CF967507982380", "CSP-1")).isInstanceOf(IllegalStateException.class);
        gw(Map.of("cancellation.nsis.unsupported", "skip")).clearStopList("NIN", "CF967507982380", "CSP-1");
    }

    @Test
    void missingSettingsStopTheStartUp() {
        assertThatThrownBy(() -> gw(Map.of("cancellation.nsis.secret-key", ""))).isInstanceOf(IllegalStateException.class).hasMessageContaining("secret-key");
    }

    @Test
    void anAinIsLookedUpUnderTheNinHandle() {
        assertThat(gw().find("A1234567").orElseThrow().idType()).isEqualTo("AIN");
        assertThat(seen.get(1).uri()).contains("a1234567%40nin");
    }
}
