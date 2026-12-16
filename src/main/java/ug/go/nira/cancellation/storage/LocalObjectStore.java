package ug.go.nira.cancellation.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ug.go.nira.cancellation.security.CancellationProperties;

@Component
@ConditionalOnProperty(name = "cancellation.storage.type", havingValue = "local", matchIfMissing = true)
class LocalObjectStore implements ObjectStore {
    private final Path root;

    LocalObjectStore(CancellationProperties p) throws IOException {
        root = Path.of(p.storage().path()).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Bad key");
        return p;
    }
    @Override public void put(String key, InputStream in) throws IOException {
        Path p = resolve(key);
        Files.createDirectories(p.getParent());
        Files.copy(in, p, StandardCopyOption.REPLACE_EXISTING);
    }
    @Override public InputStream get(String key) throws IOException { return Files.newInputStream(resolve(key)); }
    @Override public void move(String fromKey, String toKey) throws IOException {
        Path to = resolve(toKey);
        Files.createDirectories(to.getParent());
        Files.move(resolve(fromKey), to, StandardCopyOption.REPLACE_EXISTING);
    }
    @Override public void delete(String key) throws IOException { Files.deleteIfExists(resolve(key)); }
}
