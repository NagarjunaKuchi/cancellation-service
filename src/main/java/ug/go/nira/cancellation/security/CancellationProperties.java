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
        @DefaultValue Nsis nsis,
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

    /**
     * NIRA's national ID system (ID Repository), used when integration.mode=nsis. Everything environment-specific is configuration:
     * host, credentials, paths, field names and status words. unsupported (fail|skip) says what the stop-list, re-activate and status-push calls do: NIRA has supplied no API for them. The defaults of the field names and statuses are NOT verified against
     * NIRA's real responses (only the three request shapes were supplied); check them against a real response before go-live.
     */
    public record Nsis(String baseUrl, @DefaultValue("/v1/authmanager/authenticate/clientidsecretkey") String authPath,
                       String clientId, String secretKey, @DefaultValue("admin") String appId,
                       @DefaultValue("string") String authRequestId, @DefaultValue("string") String authRequestVersion,
                       @DefaultValue("Authorization") String tokenCookie, @DefaultValue("300") long tokenTtlSeconds,
                       @DefaultValue("5") int connectTimeoutSeconds, @DefaultValue("30") int readTimeoutSeconds,
                       @DefaultValue("/idrepository/v1/identity") String identityPath,
                       @DefaultValue("type=all&idType=handle") String idvidQuery,
                       @DefaultValue("nin") String ninHandle, @DefaultValue("ain") String ainHandle, @DefaultValue("^A") String ainPattern,
                       @DefaultValue("IDR-IDC-007") List<String> notFoundCodes,
                       @DefaultValue("ACTIVATED") List<String> activeStatuses,
                       @DefaultValue List<String> deceasedStatuses,
                       @DefaultValue("DEACTIVATED") String deactivatedStatus,
                       @DefaultValue("dateOfBirth") String dobField, @DefaultValue({"dd/MM/yyyy", "yyyy-MM-dd"}) List<String> dobFormats,
                       @DefaultValue("mosip.id.update") String updateRequestId, @DefaultValue("v1") String updateRequestVersion,
                       @DefaultValue("UIN") String uinField, @DefaultValue("IDSchemaVersion") String schemaVersionField,
                       @DefaultValue("NIN") String ninField,
                       @DefaultValue("fail") String unsupported,
                       @DefaultValue("eng") String preferredLanguage,
                       @DefaultValue Fields fields) {}

    /** Names of the attributes in the ID Repository identity object, for the ID Details screen. Defaults follow NIRA's preprod sample (2026-12-19); nationality has no matching attribute in it. */
    public record Fields(@DefaultValue("surname") String surname, @DefaultValue("givenName") String givenName, @DefaultValue("otherNames") String otherName,
                         @DefaultValue("userServiceType") String registrationType, @DefaultValue("gender") String gender,
                         @DefaultValue("maritalStatus") String maritalStatus, @DefaultValue("") String nationality,
                         @DefaultValue("appResCountryUGA") String country, @DefaultValue("applicantPlaceOfResidenceDistrict") String district,
                         @DefaultValue("applicantPlaceOfResidenceCounty") String county, @DefaultValue("applicantPlaceOfResidenceSubCounty") String subCounty,
                         @DefaultValue("applicantPlaceOfResidenceParish") String parish, @DefaultValue("applicantPlaceOfResidenceVillage") String village,
                         @DefaultValue("applicantPlaceOfResidenceStreet") String address, @DefaultValue("documents") String documents) {}

    public record Outbox(@DefaultValue("8") int maxAttempts, @DefaultValue("5000") long pollMillis) {}

    /** Superset guest-token issuing. Not verified against a running Superset. Leave supersetUrl empty to disable. */
    public record Reports(String supersetUrl, String username, String password, List<String> dashboards) {}
}
