# NIRA Keycloak (production image and chart)

* `Dockerfile` - optimised build (`kc.sh build`, PostgreSQL, health on), NIRA login theme baked in, starts with `start --optimized --import-realm`.
* `realm/nira-realm.json` - realm `nira`: roles `CAN_*`, clients `cancellation-ui` (public, PKCE) and `cancellation-service` (confidential, service account). **No demo users.** Imported at start (see "Realm changes").
* `helm/nira-keycloak` - Deployment, Service, Ingress, NetworkPolicy, optional clustering. PostgreSQL is external.

## Required settings
Secret (`existingSecret`): `KC_DB_USERNAME`, `KC_DB_PASSWORD`, `KEYCLOAK_SERVICE_SECRET`, `KC_BOOTSTRAP_ADMIN_USERNAME`, `KC_BOOTSTRAP_ADMIN_PASSWORD`.
Values: `config.hostname`, `config.uiPublicUrl`, `config.dbUrl`, `ingress.host`.

## Realm changes
Keycloak imports with strategy OVERWRITE_EXISTING in the version tested (26.0.8: the log line says so), so **a restart re-imports the realm file** and can reset realm settings and client secrets made in the admin console. Treat the realm file as the source of truth, or change the import strategy before relying on console edits. Verify this on your own database before go-live.

## Real users
Users are not created by this chart. Create them in the admin console or federate your directory, and assign the `CAN_*` realm roles.

## What was validated
Image built and started `--optimized` against a scratch PostgreSQL 16; realm `nira` imported; the NIRA login page rendered through the authorization endpoint. Helm chart linted and rendered only. Not run on a cluster. Clustering (replicas > 1) is untested.
