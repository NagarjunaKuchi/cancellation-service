package ug.go.nira.cancellation.integration;

import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ug.go.nira.cancellation.security.CancellationProperties;

@Component
@ConditionalOnProperty(name = "cancellation.directory.type", havingValue = "static", matchIfMissing = true)
public class StaticUserDirectory implements UserDirectory {
    private final List<CancellationProperties.StaticUser> users;
    public StaticUserDirectory(CancellationProperties p) { this.users = p.directory().users() == null ? List.of() : p.directory().users(); }

    @Override public List<DirUser> usersInRole(String role, String unit) {
        return users.stream().filter(u -> u.roles() != null && u.roles().contains(role))
                .filter(u -> unit == null || unit.equals(u.unit()))
                .map(u -> new DirUser(u.id(), u.name(), u.unit())).sorted(Comparator.comparing(DirUser::id)).toList();
    }
    @Override public Optional<DirUser> find(String id) {
        return users.stream().filter(u -> u.id().equals(id)).findFirst().map(u -> new DirUser(u.id(), u.name(), u.unit()));
    }
}
