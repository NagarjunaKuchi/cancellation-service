package ug.go.nira.cancellation.security;

import java.util.Set;

/** The authenticated caller. {@code roles} are logical workflow roles (e.g. LEGAL_OFFICER), not Keycloak role names. */
public record Actor(String id, String name, Set<String> roles) {
    public static final Actor SYSTEM = new Actor("system", "System", Set.of("SYSTEM"));
    public boolean has(String role) { return roles.contains(role); }
    public boolean hasAny(java.util.Collection<String> rs) { return rs.stream().anyMatch(roles::contains); }
    public String primaryRole() { return roles.stream().sorted().findFirst().orElse(null); }
}
