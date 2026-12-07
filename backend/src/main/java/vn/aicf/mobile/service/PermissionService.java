package vn.aicf.mobile.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.RolePermission;
import vn.aicf.mobile.repository.RolePermissionRepository;
import vn.aicf.mobile.web.dto.PermissionDtos.Matrix;
import vn.aicf.mobile.web.dto.PermissionDtos.PermInfo;
import vn.aicf.mobile.web.dto.PermissionDtos.RolePerms;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PermissionService {

    private static final Set<Perm> ALL = Collections.unmodifiableSet(EnumSet.allOf(Perm.class));

    private final RolePermissionRepository repo;
    private final TransactionTemplate tx;

    private volatile Map<Role, Set<Perm>> cache;

    public PermissionService(RolePermissionRepository repo, TransactionTemplate tx) {
        this.repo = repo;
        this.tx = tx;
    }

    public Set<Perm> of(Role role) {
        return role == Role.ADMIN ? ALL : table().getOrDefault(role, Set.of());
    }

    public Set<Role> rolesWith(Perm perm) {
        Set<Role> roles = EnumSet.of(Role.ADMIN);
        table().forEach((role, perms) -> {
            if (perms.contains(perm)) {
                roles.add(role);
            }
        });
        return roles;
    }

    public Matrix matrix() {
        List<PermInfo> perms = Arrays.stream(Perm.values())
                .map(p -> new PermInfo(p, p.group(), p.label())).toList();
        List<RolePerms> roles = Arrays.stream(Role.values())
                .map(r -> new RolePerms(r, r.label(), r != Role.ADMIN, of(r))).toList();
        return new Matrix(perms, roles);
    }

    public RolePerms update(Role role, Collection<Perm> perms) {
        if (role == Role.ADMIN) {
            throw ApiException.badRequest("Chủ quán luôn có mọi quyền, không sửa được");
        }
        tx.executeWithoutResult(s -> {
            repo.deleteByRole(role);
            repo.flush();   // xóa xong mới thêm, tránh đụng UNIQUE (role, perm)
            repo.saveAll(perms.stream().distinct().map(p -> new RolePermission(role, p)).toList());
        });
        cache = null;
        return new RolePerms(role, role.label(), true, of(role));
    }

    public Matrix resetDefaults() {
        tx.executeWithoutResult(s -> {
            repo.deleteAllInBatch();
            repo.saveAll(defaultRows());
        });
        cache = null;
        return matrix();
    }

    private synchronized Map<Role, Set<Perm>> table() {
        Map<Role, Set<Perm>> t = cache;
        if (t != null) {
            return t;
        }
        t = tx.execute(s -> {
            List<RolePermission> rows = repo.findAll();
            if (rows.isEmpty()) {
                rows = repo.saveAll(defaultRows());
            }
            Map<Role, Set<Perm>> m = new EnumMap<>(Role.class);
            for (RolePermission rp : rows) {
                m.computeIfAbsent(rp.getRole(), k -> EnumSet.noneOf(Perm.class)).add(rp.getPerm());
            }
            return m;
        });
        cache = t;
        return t;
    }

    private static List<RolePermission> defaultRows() {
        return Arrays.stream(Perm.values())
                .flatMap(p -> p.defaults().stream().map(r -> new RolePermission(r, p)))
                .toList();
    }
}
