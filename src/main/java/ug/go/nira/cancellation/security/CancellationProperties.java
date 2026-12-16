package ug.go.nira.cancellation.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("cancellation")
public record CancellationProperties(
        @DefaultValue Cors cors,
        @DefaultValue Directory directory,
        @DefaultValue Integration integration,
        @DefaultValue Notification notification,
        @DefaultValue Storage storage,
        @DefaultValue Outbox outbox,
        @DefaultValue Reports reports) {

    public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {}

    /** type: static (dev/test, users listed below) or keycloak (admin API, service account - not verified against NIRA's realm). */
    public record Directory(@DefaultValue("static") String type, List<StaticUser> users,
                            String keycloakUrl, String realm, String clientId, String clientSecret) {}
    public record StaticUser(String id, String name, List<String> roles, String unit) {}

    /** mode: stub only for now. A real MOSIP/ID Repo/IDA adapter is not implemented. */
    /** mode: none | stub (all adapters). notifier overrides the notifier alone: stub | mosip (blank = follow mode). */
    public record Integration(@DefaultValue("none") String mode, @DefaultValue("") String notifier) {}

    /** type: local (default; path) or s3 (any S3-compatible store, e.g. MinIO). */
    public record Storage(@DefaultValue("local") String type, @DefaultValue("./data/documents") String path, @DefaultValue S3 s3) {}

    /**
     * One bucket for all documents. encryption: NONE | SSE_S3 | SSE_KMS (server-side; the store encrypts and decrypts).
     * createBucket is for dev only: production buckets are created by the platform with their own retention and lifecycle rules.
     */
    public record S3(String endpoint, @DefaultValue("us-east-1") String region, @DefaultValue("cancellation-documents") String bucket,
                     String accessKey, String secretKey, @DefaultValue("true") boolean pathStyle,
                     @DefaultValue("SSE_S3") String encryption, String kmsKeyId, @DefaultValue("false") boolean createBucket) {}

    /** MOSIP kernel-notification-service. baseUrl e.g. https://notifier.example/v1/notifier. tokenUrl blank = no auth header. */
    public record Notification(String baseUrl, String tokenUrl, String clientId, String clientSecret,
                               @DefaultValue("mosip.kernel.notification") String requestId, @DefaultValue("1.0") String requestVersion) {}

    public record Outbox(@DefaultValue("8") int maxAttempts, @DefaultValue("5000") long pollMillis) {}

    /** Superset guest-token issuing. Not verified against a running Superset. Leave supersetUrl empty to disable. */
    public record Reports(String supersetUrl, String username, String password, List<String> dashboards) {}
}
