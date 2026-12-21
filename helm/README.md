# Helm chart - cancellation-service

```
helm lint helm/cancellation-service --set config.integrationMode=stub
helm upgrade --install cancellation-service helm/cancellation-service -n cancellation -f my-values.yaml
```

Prerequisites (not part of the chart): PostgreSQL database `cancellation`; Keycloak (see `keycloak/`); a Secret named `cancellation-service` (or `existingSecret`) with `DB_USER`, `DB_PASSWORD`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`; an S3-compatible bucket for documents (`storage.type=s3`, recommended) or, with `storage.type=local`, a storage class that supports ReadWriteMany (or one replica on ReadWriteOnce).

`config.integrationMode` has no default on purpose. `none` makes the service refuse to start; `nsis` uses NIRA's ID Repository (see below); `stub` uses log-only dummy adapters and must not be used with real data.

Validated: `helm lint`, `helm template`, and the image under a read-only root filesystem. Not validated: install on a cluster, RWX volume behaviour, HPA, NetworkPolicy enforcement.

Documents: one bucket, keys `staged/<uuid>` until the case exists, then `cases/<case uuid>/<document uuid>`. No identifier or file name is ever in a key; names stay in the database with a SHA-256 per document. Encryption is server-side (`storage.s3.encryption`): the bucket's store must have it enabled (on MinIO that needs a KMS). Create the bucket with your retention rules and an expiry on `staged/`.

## Notifications
`config.notifier=mosip` sends SMS and e-mail through MOSIP's `kernel-notification-service` (`POST /sms/send`, `POST /email/send`); set `config.notification.baseUrl` (and `tokenUrl` plus `NOTIFY_CLIENT_ID`/`NOTIFY_CLIENT_SECRET` in the Secret if it needs a token). Blank follows `integrationMode`. Identity/NSIS adapters are still stubs, so `integrationMode` stays `stub` (UAT only) until those exist; the notifier can be real while they are not.
The notification service reports problems inside a 200 answer; the adapter treats those as failures and the outbox retries. A success means the request was accepted, not that the message was delivered.
Unverified: NIRA's authentication scheme for that service (bearer token assumed), the role the service account needs, and the request id/version values.

## NIRA ID Repository (`config.integrationMode=nsis`)
Set `config.nsis.baseUrl` and put `NSIS_CLIENT_ID` and `NSIS_SECRET_KEY` in the Secret (the service refuses to start without them). Login follows NIRA's script: POST client id, secret key and app id to `/v1/authmanager/authenticate/clientidsecretkey`; the `Authorization` cookie is cached and sent back as a cookie; one fresh login is made on 401/403.
Implemented: validate/read a NIN (`GET /idrepository/v1/identity/idvid/<nin>@nin?type=all&idType=handle`), details with history (`&includeHistory=true`), deactivate (`PATCH /idrepository/v1/identity/`, skipped when already deactivated).
Not implemented, no NIRA API supplied: set/clear stop-list, re-activate, status push. They fail (outbox retries, then dead-letters) or, with `config.nsis.unsupported=skip`, are skipped with a warning.
Unverified: response attribute names, status words, date formats (all overridable, see `cancellation.nsis.*` in `application.yml`), whether `registrationId` may be the case's application id, and the identifier format that marks an AIN (`cancellation.nsis.ain-pattern`). Notifications still need `config.notifier` (`mosip` or `stub`); with `nsis` and no notifier the service refuses to start.

## Database
The service does not create tables. Before the first install, a person deploys `db_scripts/nira_cancellation` (see `db_scripts/README.MD`; `deploy.sh`): it creates the database `cancellation`, the schema `cancellation` (both names are fixed), the application login (data access only) and the seed data. Then set `config.dbUrl` to that database (`.../cancellation`), keep `config.dbSchema: cancellation`, and put the login in the Secret (`DB_USER`, `DB_PASSWORD`). The service validates the tables at start-up and refuses to run if they are missing or different. Reporting: set `SUPERSET_DB_SCHEMA` to the same schema when running `superset/provision_dashboards.py`; the scripts already give `cs_reporting` read access to the `v_*` views only.
