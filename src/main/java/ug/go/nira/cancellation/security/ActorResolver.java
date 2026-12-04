package ug.go.nira.cancellation.security;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.service.WorkflowService;

/** Maps the JWT to logical workflow roles using the active workflow's role table (keycloakRole). */
@Component
@RequiredArgsConstructor
public class ActorResolver {
    private final WorkflowService workflows;

    public Actor current() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (!(a instanceof JwtAuthenticationToken t)) throw ApiException.forbidden("Not authenticated");
        Set<String> keycloakRoles = new HashSet<>();
        t.getAuthorities().forEach(g -> keycloakRoles.add(g.getAuthority().replaceFirst("^ROLE_", "")));
        Set<String> logical = new TreeSet<>();
        workflows.active().def().roles().forEach((k, r) -> { if (keycloakRoles.contains(r.keycloakRole())) logical.add(k); });
        if (logical.isEmpty()) throw ApiException.forbidden("No role in this application");
        var jwt = t.getToken();
        String name = Optional.ofNullable(jwt.getClaimAsString("name")).orElse(jwt.getClaimAsString("preferred_username"));
        return new Actor(jwt.getSubject(), name == null ? jwt.getSubject() : name, logical);
    }
}
