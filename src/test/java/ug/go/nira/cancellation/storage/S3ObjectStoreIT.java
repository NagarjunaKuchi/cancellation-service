package ug.go.nira.cancellation.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * Runs against any S3-compatible endpoint, only when CS_TEST_S3_ENDPOINT is set (with CS_TEST_S3_ACCESS_KEY / CS_TEST_S3_SECRET_KEY).
 * With a store that really encrypts (MinIO with a KMS, AWS S3) it also proves the object is stored encrypted; a test double that only
 * records the header (LocalStack) proves the request asked for it.
 */
class S3ObjectStoreIT {
    static String endpoint = System.getenv("CS_TEST_S3_ENDPOINT");
    static String access = System.getenv().getOrDefault("CS_TEST_S3_ACCESS_KEY", "test");
    static String secret = System.getenv().getOrDefault("CS_TEST_S3_SECRET_KEY", "test");
    static final String BUCKET = "cs-it-" + UUID.randomUUID().toString().substring(0, 8);
    static S3Client raw;

    @BeforeAll
    static void connect() {
        assumeTrue(endpoint != null && !endpoint.isBlank(), "CS_TEST_S3_ENDPOINT not set: S3 store test skipped");
        raw = S3Client.builder().region(Region.US_EAST_1).endpointOverride(URI.create(endpoint))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access, secret))).build();
    }

    private S3ObjectStore store(String encryption) {
        return new S3ObjectStore(new CancellationProperties.S3(endpoint, "us-east-1", BUCKET, access, secret, true, encryption, null, true));
    }

    @Test
    void storesReadsMovesAndDeletesWithServerSideEncryption() throws IOException {
        S3ObjectStore s = store("SSE_S3");
        byte[] data = "%PDF-1.4 test document".getBytes();
        String staged = "staged/" + UUID.randomUUID();
        String finalKey = "cases/" + UUID.randomUUID() + "/" + UUID.randomUUID();

        s.put(staged, new ByteArrayInputStream(data));
        assertThat(s.get(staged).readAllBytes()).isEqualTo(data);
        assertThat(raw.headObject(HeadObjectRequest.builder().bucket(BUCKET).key(staged).build()).serverSideEncryptionAsString()).isEqualTo("AES256");

        s.move(staged, finalKey);
        assertThat(s.get(finalKey).readAllBytes()).isEqualTo(data);
        assertThat(raw.headObject(HeadObjectRequest.builder().bucket(BUCKET).key(finalKey).build()).serverSideEncryptionAsString()).isEqualTo("AES256");
        assertThatThrownBy(() -> s.get(staged)).isInstanceOf(IOException.class);

        s.delete(finalKey);
        assertThatThrownBy(() -> s.get(finalKey)).isInstanceOf(IOException.class);
    }

    @Test
    void encryptionNoneStillStoresAndReads() throws IOException {   // AWS S3 and LocalStack apply SSE-S3 by default, so only the round trip is asserted
        S3ObjectStore s = store("NONE");
        String key = "staged/" + UUID.randomUUID();
        s.put(key, new ByteArrayInputStream(new byte[] {1, 2, 3, 4}));
        assertThat(s.get(key).readAllBytes()).containsExactly(1, 2, 3, 4);
    }

    @Test
    void rejectsAnUnknownEncryptionMode() {
        assertThatThrownBy(() -> store("ROT13")).isInstanceOf(IllegalStateException.class);
    }
}
