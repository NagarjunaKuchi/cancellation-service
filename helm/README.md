# Helm chart - cancellation-service

```
helm lint helm/cancellation-service --set config.integrationMode=stub
helm upgrade --install cancellation-service helm/cancellation-service -n cancellation -f my-values.yaml
```

Prerequisites (not part of the chart): PostgreSQL database `cancellation`; Keycloak (see `keycloak/`); a Secret named `cancellation-service` (or `existingSecret`) with `DB_USER`, `DB_PASSWORD`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`; an S3-compatible bucket for documents (`storage.type=s3`, recommended) or, with `storage.type=local`, a storage class that supports ReadWriteMany (or one replica on ReadWriteOnce).

`config.integrationMode` has no default on purpose. `none` makes the service refuse to start because the real NSIS and notification adapters are not implemented yet; `stub` uses log-only dummy adapters and must not be used with real data.

Validated: `helm lint`, `helm template`, and the image under a read-only root filesystem. Not validated: install on a cluster, RWX volume behaviour, HPA, NetworkPolicy enforcement.

Documents: one bucket, keys `staged/<uuid>` until the case exists, then `cases/<case uuid>/<document uuid>`. No identifier or file name is ever in a key; names stay in the database with a SHA-256 per document. Encryption is server-side (`storage.s3.encryption`): the bucket's store must have it enabled (on MinIO that needs a KMS). Create the bucket with your retention rules and an expiry on `staged/`.
