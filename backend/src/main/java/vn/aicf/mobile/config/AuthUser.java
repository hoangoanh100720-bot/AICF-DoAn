package vn.aicf.mobile.config;

import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;

import java.util.Set;

public record AuthUser(Long id, String username, String fullName, Role role, Set<Perm> perms) {

    public static AuthUser of(User u, Set<Perm> perms) {
        return new AuthUser(u.getId(), u.getUsername(), u.getFullName(), u.getRole(), perms);
    }

    public boolean can(Perm perm) {
        return perms.contains(perm);
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isManager() {
        return can(Perm.STATS_VIEW);
    }
}
