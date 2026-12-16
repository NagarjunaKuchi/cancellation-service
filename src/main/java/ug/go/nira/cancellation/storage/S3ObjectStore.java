package ug.go.nira.cancellation.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.*;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * S3-compatible store (MinIO, AWS S3): one bucket, keys chosen by the caller (UUIDs only, never an identifier or a file name).
 * Encryption is server-side: the store encrypts on write and decrypts on read, so no key handling lives here.
 * Uploads are read into memory first (the upload cap is 10 MB by default) because the SDK needs the content length.
 */
@Component
@ConditionalOnProperty(name = "cancellation.storage.type", havingValue = "s3")
class S3ObjectStore implements ObjectStore {
    private final S3Client s3;
    private final String bucket;
    private final ServerSideEncryption sse;
    private final String kmsKeyId;

    @org.springframework.beans.factory.annotation.Autowired
    S3ObjectStore(CancellationProperties props) { this(props.storage().s3()); }

    S3ObjectStore(CancellationProperties.S3 c) {
        this.bucket = c.bucket();
        this.sse = switch (c.encryption().toUpperCase(java.util.Locale.ROOT)) {
            case "NONE" -> null;
            case "SSE_S3" -> ServerSideEncryption.AES256;
            case "SSE_KMS" -> ServerSideEncryption.AWS_KMS;
            default -> throw new IllegalStateException("cancellation.storage.s3.encryption must be NONE, SSE_S3 or SSE_KMS");
        };
        this.kmsKeyId = c.kmsKeyId();
        var b = S3Client.builder().region(Region.of(c.region()))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(c.pathStyle()).build());
        if (c.endpoint() != null && !c.endpoint().isBlank()) b.endpointOverride(URI.create(c.endpoint()));
        if (c.accessKey() != null && !c.accessKey().isBlank())
            b.credentialsProvider(software.amazon.awssdk.auth.credentials.StaticCredentialsProvider.create(AwsBasicCredentials.create(c.accessKey(), c.secretKey())));
        else b.credentialsProvider(DefaultCredentialsProvider.builder().build());   // IAM role / environment
        this.s3 = b.build();
        if (c.createBucket()) ensureBucket();
    }

    /** Dev only. Retries for up to ~60 s because the store may still be starting (docker compose). */
    private void ensureBucket() {
        RuntimeException last = null;
        for (int i = 0; i < 30; i++) {
            try {
                try { s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build()); }
                catch (NoSuchBucketException e) { s3.createBucket(CreateBucketRequest.builder().bucket(bucket).build()); }
                return;
            } catch (RuntimeException e) {
                last = e;
                try { Thread.sleep(2000); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
            }
        }
        throw new IllegalStateException("Document store bucket is not reachable", last);
    }

    @Override public void put(String key, InputStream in) throws IOException {
        byte[] data = in.readAllBytes();
        var req = PutObjectRequest.builder().bucket(bucket).key(key).contentLength((long) data.length);
        if (sse != null) { req.serverSideEncryption(sse); if (sse == ServerSideEncryption.AWS_KMS && kmsKeyId != null && !kmsKeyId.isBlank()) req.ssekmsKeyId(kmsKeyId); }
        try { s3.putObject(req.build(), RequestBody.fromBytes(data)); }
        catch (S3Exception e) { throw new IOException("Document store write failed (" + e.statusCode() + ")", e); }
    }

    @Override public InputStream get(String key) throws IOException {
        try { return s3.getObject(GetObjectRequest.builder().bucket(bucket).key(key).build()); }
        catch (S3Exception e) { throw new IOException("Document store read failed (" + e.statusCode() + ")", e); }
    }

    @Override public void move(String fromKey, String toKey) throws IOException {
        var req = CopyObjectRequest.builder().sourceBucket(bucket).sourceKey(fromKey).destinationBucket(bucket).destinationKey(toKey);
        if (sse != null) { req.serverSideEncryption(sse); if (sse == ServerSideEncryption.AWS_KMS && kmsKeyId != null && !kmsKeyId.isBlank()) req.ssekmsKeyId(kmsKeyId); }
        try { s3.copyObject(req.build()); delete(fromKey); }
        catch (S3Exception e) { throw new IOException("Document store move failed (" + e.statusCode() + ")", e); }
    }

    @Override public void delete(String key) throws IOException {
        try { s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build()); }
        catch (S3Exception e) { throw new IOException("Document store delete failed (" + e.statusCode() + ")", e); }
    }
}
