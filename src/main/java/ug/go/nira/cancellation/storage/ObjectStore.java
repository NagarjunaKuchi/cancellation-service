package ug.go.nira.cancellation.storage;

import java.io.IOException;
import java.io.InputStream;

/** Port for document content. Only a local-filesystem adapter exists; an S3/MinIO adapter is not implemented. */
public interface ObjectStore {
    void put(String key, InputStream in) throws IOException;
    InputStream get(String key) throws IOException;
}
