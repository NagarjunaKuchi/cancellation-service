# NIRA Keycloak (production image and chart)

* `Dockerfile` - optimised build (`kc.sh build`, PostgreSQL, health on), NIRA login theme baked in, starts with `start --optimized --import-realm`.
* `realm/nira-realm.json` - realm `nira`: roles `CAN_*`, clients `cancellation-ui` (public, PKCE) and `cancellation-service` (confidential, service account). **No users in the realm file.** (Demo users for test environments are an opt-in Helm step, see "Demo users".) Imported at start (see "Realm changes").
* `helm/nira-keycloak` - Deployment, Service, Ingress, NetworkPolicy, optional clustering. PostgreSQL is external.

## Required settings
Secret (`existingSecret`): `KC_DB_USERNAME`, `KC_DB_PASSWORD`, `KEYCLOAK_SERVICE_SECRET`, `KC_BOOTSTRAP_ADMIN_USERNAME`, `KC_BOOTSTRAP_ADMIN_PASSWORD`.
Values: `config.hostname`, `config.uiPublicUrl`, `config.dbUrl`, `ingress.host`.

## Realm changes
The realm file is imported only while the realm does not exist. Checked on 26.0.8 against PostgreSQL 16: on the first start with an empty database the log shows `Strategy: OVERWRITE_EXISTING` and the realm is imported; on a restart it shows `IGNORE_EXISTING` and `Realm 'nira' already exists. Import skipped`, and users created afterwards were still there. So changes made in the admin console survive restarts, and a change to the realm file in a new image does **not** reach an existing database: make that change in the console, or recreate the database.

## Real users
Create them in the admin console or federate your directory, and assign the `CAN_*` realm roles. District officers need the custom attribute `unit` (e.g. `DISTRICT_1`): the realm must allow administrator-set custom attributes (user profile, unmanaged attributes = "Admin can edit"), otherwise Keycloak silently drops it. The demo-user step below sets that for the realm; for a real realm set it yourself.

## Demo users (test environments only)
`demoUsers.enabled=true` adds a Helm post-install/post-upgrade Job that waits for Keycloak and the realm, then creates the users listed in `demoUsers.users` (default: the same eight users as the Docker demo stack, one or more per `CAN_*` role, `district1` with unit `DISTRICT_1`). Every user gets the same password, taken from the key `DEMO_USER_PASSWORD` of the `existingSecret`, so it is not in git or in the chart:
```
kubectl -n <ns> create secret generic nira-keycloak ... --from-literal=DEMO_USER_PASSWORD='<password>'   # next to the keys listed above
helm upgrade --install nira-keycloak keycloak/helm/nira-keycloak -n <ns> -f <your values> --set demoUsers.enabled=true
```
Users that already exist are skipped (their password is not reset). The Job logs one line per user (`kubectl logs job/<release>-nira-keycloak-demo-users`). It logs in with the bootstrap admin from the same secret, so that admin must still exist with that password. It also turns on administrator-set custom attributes for the realm (needed for `unit`). Anyone who knows the password can log in as an admin or officer: keep it off production and off anything reachable from the internet. Delete the users in the admin console when you move on.

## What was validated
Image built and started `--optimized` against a scratch PostgreSQL 16; realm `nira` imported; the NIRA login page rendered through the authorization endpoint. Demo users (2026-12-22): the script ran inside that image against that database, created the eight users twice-safely (second run skipped them), each user could get a token with the password (a wrong password was refused), the service-account call the service makes (`roles/<role>/users`) returned the users and the `unit` of `district1`, and the users were still there after a container restart. Helm chart linted and rendered only (the Job and its network rule were not run on a cluster). Not run on a cluster. Clustering (replicas > 1) is untested.
