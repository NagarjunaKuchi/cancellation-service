package ug.go.nira.cancellation.storage;

import java.io.IOException;
import java.io.InputStream;

/** Port for document content. Adapters: local filesystem (default) and S3-compatible (MinIO, AWS S3). */
public interface ObjectStore {
    void put(String key, InputStream in) throws IOException;
    InputStream get(String key) throws IOException;
    /** Moves an object to a new key (copy, then delete the source). */
    void move(String fromKey, String toKey) throws IOException;
    void delete(String key) throws IOException;
}
