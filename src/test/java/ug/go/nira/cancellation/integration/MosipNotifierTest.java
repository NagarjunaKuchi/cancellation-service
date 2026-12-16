package ug.go.nira.cancellation.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.security.CancellationProperties;

/** Talks to a local fake of kernel-notification-service: checks the request shapes and how errors in a 200 answer are handled. */
class MosipNotifierTest {
    record Seen(String path, String auth, String contentType, String body) {}
    HttpServer server;
    List<Seen> seen = new CopyOnWriteArrayList<>();
    volatile String smsAnswer = "{\"response\":{\"status\":\"success\"},\"errors\":null}";
    String base;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            seen.add(new Seen(ex.getRequestURI().getPath(), ex.getRequestHeaders().getFirst("Authorization"), ex.getRequestHeaders().getFirst("Content-Type"), body));
            String answer = ex.getRequestURI().getPath().equals("/token") ? "{\"access_token\":\"tok-1\",\"expires_in\":300}"
                    : ex.getRequestURI().getPath().endsWith("/sms/send") ? smsAnswer : "{\"response\":{\"status\":\"success\"},\"errors\":[]}";
            byte[] b = answer.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() { server.stop(0); }

    MosipNotifier notifier(boolean auth) {
        return new MosipNotifier(new CancellationProperties.Notification(base + "/v1/notifier", auth ? base + "/token" : "", "cid", "sec", "mosip.kernel.notification", "1.0"));
    }

    @Test
    void smsGoesAsJsonInTheMosipWrapperWithABearerToken() {
        notifier(true).send("SMS", "+256700000000", null, "Ref CSP-1");
        Seen sms = seen.stream().filter(s -> s.path().endsWith("/sms/send")).findFirst().orElseThrow();
        assertThat(sms.auth()).isEqualTo("Bearer tok-1");
        assertThat(sms.contentType()).startsWith("application/json");
        assertThat(sms.body()).contains("\"number\":\"+256700000000\"").contains("\"message\":\"Ref CSP-1\"").contains("\"requesttime\"").contains("\"version\":\"1.0\"");
    }

    @Test
    void emailGoesAsMultipartForm() {
        notifier(false).send("EMAIL", "a@example.org", "Subject X", "Body Y");
        Seen mail = seen.stream().filter(s -> s.path().endsWith("/email/send")).findFirst().orElseThrow();
        assertThat(mail.auth()).isNull();
        assertThat(mail.contentType()).startsWith("multipart/form-data");
        assertThat(mail.body()).contains("name=\"mailTo\"").contains("a@example.org").contains("name=\"mailSubject\"").contains("Subject X").contains("name=\"mailContent\"").contains("Body Y");
    }

    @Test
    void theTokenIsFetchedOnceAndReused() {
        MosipNotifier n = notifier(true);
        n.send("SMS", "+256700000000", null, "a");
        n.send("SMS", "+256700000001", null, "b");
        assertThat(seen.stream().filter(s -> s.path().equals("/token")).count()).isEqualTo(1);
    }

    @Test
    void anErrorsArrayInA200AnswerIsAFailureSoTheOutboxRetries() {
        smsAnswer = "{\"response\":null,\"errors\":[{\"errorCode\":\"KER-SMS-001\",\"message\":\"Invalid number\"}]}";
        assertThatThrownBy(() -> notifier(false).send("SMS", "123", null, "x")).isInstanceOf(IllegalStateException.class).hasMessageContaining("rejected");
    }

    @Test
    void theRecipientIsNeverInTheFailureMessage() {
        server.stop(0);
        assertThatThrownBy(() -> notifier(false).send("SMS", "+256700000999", null, "x")).isInstanceOf(IllegalStateException.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("700000999"));
    }

    @Test
    void anUnknownChannelIsRefused() {
        assertThatThrownBy(() -> notifier(false).send("FAX", "1", null, "x")).isInstanceOf(IllegalArgumentException.class);
    }
}
