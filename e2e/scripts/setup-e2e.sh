#!/usr/bin/env bash
# Creates the Keycloak client the E2E tests use to obtain tokens (password grant, test only).
# The shipped realm keeps directAccessGrantsEnabled=false on cancellation-ui; this separate client exists only
# in the environment you run this script against. Run from cancellation-design/deploy (needs .env and docker compose).
set -euo pipefail
set -a; . ./.env; set +a
KC="docker compose exec -T keycloak /opt/keycloak/bin/kcadm.sh"
$KC config credentials --server http://localhost:8080 --realm master --user admin --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null
if $KC get clients -r nira -q clientId=cancellation-e2e --fields id | grep -q '"id"'; then
  echo "client cancellation-e2e already exists"
else
  $KC create clients -r nira -s clientId=cancellation-e2e -s enabled=true -s publicClient=true \
      -s directAccessGrantsEnabled=true -s standardFlowEnabled=false >/dev/null
  echo "created client cancellation-e2e"
fi
