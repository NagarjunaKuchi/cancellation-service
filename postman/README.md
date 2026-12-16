# Postman collection - cancellation-service

Files
- `NIRA_Cancellation_Service.postman_collection.json` - 144 requests, all 18 controller endpoints + actuator, in business-flow order.
- `NIRA_Cancellation_local.postman_environment.json` - local Docker Compose URLs and sample reference codes. `password` is blank (secret): enter the demo-user password (`DEMO_USER_PASSWORD` in `deploy/.env`).
- `sample.pdf`, `not-allowed.txt` - upload fixtures (the .txt is used by the disallowed-file-type check). In the Postman app, set the working directory to this folder (Settings > Working directory) or re-pick the file in the upload requests.

Prerequisites
1. Stack running (`deploy/` compose).
2. A Keycloak client that allows the password grant: run `e2e/scripts/setup-e2e.sh` once (creates public client `cancellation-e2e`). The shipped realm has none.
3. Service port published for the actuator requests (`service_url`, default `http://localhost:18080`, published by `e2e/docker-compose.e2e.yml`). Other requests go through the UI proxy at `base_url` (`http://localhost:4200/api/v1`).

Run
Select the environment, run the collection top to bottom (Collection Runner or newman). State is passed through collection variables. Folder order: 00 auth -> 01 reference data -> 02 main path (A) -> 03 submission checks -> 04 other paths (B interview, C district, D escalation, E alien, F reassignment) -> 05 reversal (G needs A first; H) -> 06 action checks -> 07 admin -> 08 reports -> 09 operations.

newman:
  newman run NIRA_Cancellation_Service.postman_collection.json -e NIRA_Cancellation_local.postman_environment.json --env-var "password=<demo password>"

Side effects: each run creates new cases and uploads, and the admin folder adds workflow versions (copy-to-draft, draft, publish of an identical definition) and a reference type `E_TYPE_TEST`. Use a sandbox, not production.
Open-case rule: every run uses a fresh random NIN/AIN, so runs do not collide.
