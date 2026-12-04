package ug.go.nira.cancellation.documents;

import java.io.*;
import java.nio.file.*;
import org.springframework.stereotype.Component;
import ug.go.nira.cancellation.security.CancellationProperties;

/** Port for document content. Only a local-filesystem adapter exists; an S3/MinIO adapter is not implemented. */
public interface ObjectStore {
    void put(String key, InputStream in) throws IOException;
    InputStream get(String key) throws IOException;
}

@Component
class LocalObjectStore implements ObjectStore {
    private final Path root;
    LocalObjectStore(CancellationProperties p) throws IOException { root = Path.of(p.storage().path()).toAbsolutePath().normalize(); Files.createDirectories(root); }
    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Bad key");
        return p;
    }
    @Override public void put(String key, InputStream in) throws IOException { Path p = resolve(key); Files.createDirectories(p.getParent()); Files.copy(in, p, StandardCopyOption.REPLACE_EXISTING); }
    @Override public InputStream get(String key) throws IOException { return Files.newInputStream(resolve(key)); }
}
