# Enabling Reports (Superset) in production

Reports are off by default in production. Turning them on takes four steps: a read-only database login, a Superset install, a dashboard, and two switches (service and UI). None of this has been run on a cluster; see the last section for what was and was not verified.

## Overview

| Step | Where | Result |
| --- | --- | --- |
| 1 | PostgreSQL | Login `superset_ro`, member of `cs_reporting` |
| 2 | Kubernetes, namespace `reporting` | Superset 4.1.2 running with embedding enabled |
| 3 | Superset API | Dashboard "Cancellation - Overview" and its `EMBEDDED_ID` |
| 4 | Service and UI charts | Reports menu visible to authorised roles |

The dashboards read only the `v_rpt_*` views. They contain counts and breakdowns and no NIN, AIN or application id. Roles that can open Reports: legal supervisor, executive director, admin, auditor.

## Step 1: Read-only database login

`deploy.sh` already created the NOLOGIN role `cs_reporting`. It can read only the `v_*` views, not the case tables. Create the login yourself as the database super user:

```sql
CREATE ROLE superset_ro LOGIN PASSWORD '<password>';
GRANT cs_reporting TO superset_ro;
```

Keep the password for the next step.

## Step 2: Install Superset

Use the official Apache Superset chart 0.14.3 (Superset 4.1.2) with `superset/helm/values-production.yaml`. Keep chart, image and config on the same version.

1. Create the Secret `superset-secrets` in namespace `reporting` with these keys:

| Key | Content |
| --- | --- |
| `SUPERSET_SECRET_KEY` | Random secret for Superset sessions |
| `GUEST_TOKEN_JWT_SECRET` | Random secret for embedded-dashboard tokens |
| `DB_PASS` | Password of Superset's own metadata database |
| `SUPERSET_ADMIN_PASSWORD` | Password of the Superset `admin` user |
| `CANCELLATION_RO_URI` | `postgresql+psycopg2://superset_ro:<password>@<host>:5432/cancellation` |

2. Edit the values file: image tag (CI publishes `ghcr.io/nagarjunakuchi/cancellation-superset:4.1.2-<run>`; pin the one you deploy), `SUPERSET_PUBLIC_URL`, `UI_PUBLIC_URL` (the portal origin, the only one allowed to embed dashboards), ingress host and TLS secret, and the metadata database host. The metadata database is separate from `cancellation`.
3. Install:

```bash
helm repo add superset https://apache.github.io/superset
helm upgrade --install superset superset/superset --version 0.14.3 -n reporting -f values-production.yaml
```

## Step 3: Create the dashboard

Run `superset/provision_dashboards.py` (safe to re-run) with:

| Variable | Value |
| --- | --- |
| `SS` | Superset base URL |
| `PW` | Superset admin password |
| `EMBED_DOMAINS` | Portal origin, e.g. `https://cancellation.example.org` |

It creates the "Cancellation - Overview" dashboard (11 charts), enables embedding and prints `EMBEDDED_ID=...`. Note that id.

The script looks for a Superset database whose name starts with "Cancellation". Docker Compose registers one in dev; the production chart is not confirmed to do so. In Superset, open Settings > Database Connections. If it is missing, add one named "Cancellation reporting" using `CANCELLATION_RO_URI`.

## Step 4: Switch it on

| Chart | Setting | Value |
| --- | --- | --- |
| cancellation-service | `config.reports.supersetUrl` | Superset URL |
| cancellation-service | `config.reports.dashboards` | `<EMBEDDED_ID>` |
| cancellation-service | Secret keys `SUPERSET_USER`, `SUPERSET_PASSWORD` | Superset account used to request guest tokens |
| cancellation-ui | `config.reportsEnabled` | `true` |
| cancellation-ui | `config.reportDashboards` | `'[{"id":"<EMBEDDED_ID>","label":"Overview"}]'` |
| cancellation-ui | `config.supersetPublicUrl` | `https://<superset host>` |

Roll out both charts. To hide Reports again, set `reportsEnabled=false`.

## Before go-live and verification status

Open items before go-live:

- `GUEST_ROLE_NAME` is `Gamma` in the values file, which is too broad. Create a Superset role limited to the reporting database and this dashboard, and use it.
- Use HTTPS for both portal and Superset. The cross-site cookie (`SameSite=None`, secure) and CSP `frame-ancestors` settings are untested behind real TLS, and `UI_PUBLIC_URL` must match the portal origin exactly.
- Confirm the Redis sub-chart image can be pulled in your cluster (registry access to ghcr.io or an internal mirror).
- Check performance on production data volumes.

Verified in the sandbox (Superset 4.1.2, Docker Compose): all charts render with data, the dashboard embeds in the portal Reports page, and the guest-token request works.

Not verified: the install on a cluster, the production values behind real TLS, and the Redis image availability.
