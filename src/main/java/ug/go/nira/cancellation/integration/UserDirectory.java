package ug.go.nira.cancellation.integration;

import java.util.List;
import java.util.Optional;

/** Source of users per role, used for assignment. Implementations: static (dev/test) and Keycloak admin API. */
public interface UserDirectory {
    record DirUser(String id, String name, String unit) {}
    /** Users holding the Keycloak role; unit filter applied only when non-null. Sorted by id for stable round-robin. */
    List<DirUser> usersInRole(String keycloakRole, String unit);
    Optional<DirUser> find(String userId);
}
