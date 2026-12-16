# NIRA Keycloak: optimised production build with the NIRA login theme and the realm (roles and clients, no users) baked in.
# Build:  docker build -t ghcr.io/nagarjunakuchi/nira-keycloak:26.0-1 keycloak/
ARG KC_VERSION=26.0
FROM quay.io/keycloak/keycloak:${KC_VERSION} AS build
# Build-time options. They are fixed in the image and cannot be changed at start.
ENV KC_DB=postgres KC_HEALTH_ENABLED=true KC_METRICS_ENABLED=false KC_CACHE=ispn KC_CACHE_STACK=kubernetes
COPY themes/nira /opt/keycloak/themes/nira
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:${KC_VERSION}
COPY --from=build /opt/keycloak/ /opt/keycloak/
# Imported once, on the first start of an empty realm; an existing realm is never overwritten.
# Placeholders ${UI_PUBLIC_URL} and ${KEYCLOAK_SERVICE_SECRET} are filled from the container environment.
COPY realm/nira-realm.json /opt/keycloak/data/import/nira-realm.json
ENV KC_DB=postgres KC_HEALTH_ENABLED=true
# Required at run time: KC_HOSTNAME (public URL), KC_DB_URL, KC_DB_USERNAME, KC_DB_PASSWORD, UI_PUBLIC_URL, KEYCLOAK_SERVICE_SECRET.
# Behind a TLS-terminating ingress also set KC_HTTP_ENABLED=true and KC_PROXY_HEADERS=xforwarded.
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized", "--import-realm"]
