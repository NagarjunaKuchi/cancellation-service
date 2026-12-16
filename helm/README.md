# Helm chart - cancellation-service

```
helm lint helm/cancellation-service --set config.integrationMode=stub
helm upgrade --install cancellation-service helm/cancellation-service -n cancellation -f my-values.yaml
```

Prerequisites (not part of the chart): PostgreSQL database `cancellation`; Keycloak (see `keycloak/`); a Secret named `cancellation-service` (or `existingSecret`) with `DB_USER`, `DB_PASSWORD`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`; a storage class that supports ReadWriteMany for the document volume (or one replica on ReadWriteOnce).

`config.integrationMode` has no default on purpose. `none` makes the service refuse to start because the real NSIS and notification adapters are not implemented yet; `stub` uses log-only dummy adapters and must not be used with real data.

Validated: `helm lint`, `helm template`, and the image under a read-only root filesystem. Not validated: install on a cluster, RWX volume behaviour, HPA, NetworkPolicy enforcement.
