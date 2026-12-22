#!/bin/bash
# Creates the demo users (one or more per CAN_* role) in the realm, with kcadm.sh. Idempotent: a user that already exists is left alone.
# DEMO / TEST ENVIRONMENTS ONLY: every user gets the same password, taken from DEMO_USER_PASSWORD.
#
# Environment:
#   KC_URL                       Keycloak base URL, reached directly (e.g. http://nira-keycloak:80), not through the ingress
#   KC_REALM                     realm to add the users to (default nira)
#   KC_BOOTSTRAP_ADMIN_USERNAME / KC_BOOTSTRAP_ADMIN_PASSWORD   an admin of the master realm
#   DEMO_USER_PASSWORD           password for every demo user
#   USERS_FILE                   one user per line: username|first name|last name|email|CAN_ role|unit (unit may be empty); lines starting with # are ignored
#   WAIT_SECONDS                 how long to wait for Keycloak and the realm (default 600)
#   KCADM                        path of kcadm.sh (default /opt/keycloak/bin/kcadm.sh)
set -uo pipefail
KC_URL="${KC_URL:?KC_URL is required}"; KC_REALM="${KC_REALM:-nira}"
ADMIN="${KC_BOOTSTRAP_ADMIN_USERNAME:?}"; ADMIN_PW="${KC_BOOTSTRAP_ADMIN_PASSWORD:?}"
PW="${DEMO_USER_PASSWORD:?DEMO_USER_PASSWORD is required}"
USERS_FILE="${USERS_FILE:?USERS_FILE is required}"; WAIT_SECONDS="${WAIT_SECONDS:-600}"
KCADM="${KCADM:-/opt/keycloak/bin/kcadm.sh}"; CFG="${KCADM_CONFIG:-/tmp/kcadm.config}"
k() { "$KCADM" "$@" --config "$CFG"; }
log() { echo "demo-users: $*"; }

deadline=$(( $(date +%s) + WAIT_SECONDS ))
until k config credentials --server "$KC_URL" --realm master --user "$ADMIN" --password "$ADMIN_PW" >/dev/null 2>&1; do
  [ "$(date +%s)" -lt "$deadline" ] || { log "Keycloak did not accept the admin login within ${WAIT_SECONDS}s (not started, or the admin credentials in the secret are wrong)"; exit 1; }
  log "waiting for Keycloak ..."; sleep 5
done
until k get "realms/$KC_REALM" --fields realm >/dev/null 2>&1; do
  [ "$(date +%s)" -lt "$deadline" ] || { log "realm $KC_REALM not found within ${WAIT_SECONDS}s"; exit 1; }
  log "waiting for realm $KC_REALM ..."; sleep 5
done

# A custom attribute such as "unit" is dropped by the admin API unless the realm allows unmanaged attributes. ADMIN_EDIT: only administrators can set them.
if ! k get users/profile -r "$KC_REALM" 2>/dev/null | grep -q '"unmanagedAttributePolicy" *: *"ADMIN_EDIT"'; then
  k get users/profile -r "$KC_REALM" > /tmp/profile.json 2>/dev/null || { log "cannot read the user profile of $KC_REALM"; exit 1; }
  if grep -q '"unmanagedAttributePolicy"' /tmp/profile.json; then
    sed -i 's/"unmanagedAttributePolicy" *: *"[A-Z_]*"/"unmanagedAttributePolicy": "ADMIN_EDIT"/' /tmp/profile.json
  else
    sed -i '0,/{/s/{/{"unmanagedAttributePolicy": "ADMIN_EDIT",/' /tmp/profile.json
  fi
  k update users/profile -r "$KC_REALM" -f /tmp/profile.json >/dev/null || { log "could not allow the unit attribute (user profile update failed)"; exit 1; }
  log "realm $KC_REALM now allows administrator-set custom attributes (needed for the unit of district officers)"
fi

fail=0
while IFS='|' read -r username first last email role unit; do
  case "$username" in ''|\#*) continue ;; esac
  if [ -n "$(k get users -r "$KC_REALM" -q username="$username" -q exact=true --fields username --format csv --noquotes 2>/dev/null)" ]; then
    log "$username exists - left unchanged"; continue
  fi
  args=(-s "username=$username" -s enabled=true -s emailVerified=true -s "firstName=$first" -s "lastName=$last" -s "email=$email")
  [ -n "$unit" ] && args+=(-s "attributes.unit=$unit")
  if k create users -r "$KC_REALM" "${args[@]}" >/dev/null \
     && k set-password -r "$KC_REALM" --username "$username" --new-password "$PW" \
     && k add-roles -r "$KC_REALM" --uusername "$username" --rolename "$role"; then
    log "$username created with role $role${unit:+ (unit $unit)}"
  else
    log "FAILED for $username"; fail=1
  fi
done < "$USERS_FILE"
exit $fail
