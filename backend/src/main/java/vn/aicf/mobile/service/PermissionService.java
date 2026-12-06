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

/**
 * PHÂN QUYỀN THEO VAI TRÒ (tick quyền như AICF).                                           [Khối 2 - TV1]
 *
 * <p>Bảng role_permissions được đọc 1 lần vào BỘ NHỚ ĐỆM (cache) vì JwtAuthFilter hỏi quyền ở MỌI request;
 * chủ quán sửa tick thì xóa cache, lần hỏi sau đọc lại -> có hiệu lực ngay ở request tiếp theo,
 * nhân viên không phải đăng xuất (app tải lại quyền khi mở / khi về foreground).
 *
 * <p>Luật cố định (không tick được):
 * <ul>
 *   <li>ADMIN (chủ quán) luôn có MỌI quyền - tránh trường hợp bỏ nhầm tick làm cả quán không ai vào được Cài đặt.</li>
 *   <li>Màn Phân quyền chỉ chủ quán mở được (SecurityConfig: /api/permissions/** = ROLE_ADMIN).</li>
 * </ul>
 * Các khối khác dùng: {@link #of} (bộ lọc JWT), {@link #rolesWith} (NotificationService gửi thông báo cho ai có quyền X).
 */
@Service
public class PermissionService {

    private static final Set<Perm> ALL = Collections.unmodifiableSet(EnumSet.allOf(Perm.class));

    private final RolePermissionRepository repo;
    private final TransactionTemplate tx;

    /** Vai trò -> tập quyền. null = chưa đọc / vừa sửa, lần sau đọc lại từ CSDL. volatile: nhiều luồng request cùng đọc. */
    private volatile Map<Role, Set<Perm>> cache;

    public PermissionService(RolePermissionRepository repo, TransactionTemplate tx) {
        this.repo = repo;
        this.tx = tx;
    }

    // ===================== Hỏi quyền (dùng ở khắp nơi) =====================

    /** Các quyền của 1 vai trò. Chủ quán = tất cả. */
    public Set<Perm> of(Role role) {
        return role == Role.ADMIN ? ALL : table().getOrDefault(role, Set.of());
    }

    /** Các vai trò đang có quyền này (luôn gồm ADMIN). Dùng để chọn người nhận thông báo. */
    public Set<Role> rolesWith(Perm perm) {
        Set<Role> roles = EnumSet.of(Role.ADMIN);
        table().forEach((role, perms) -> {
            if (perms.contains(perm)) {
                roles.add(role);
            }
        });
        return roles;
    }

    // ===================== Màn Phân quyền (chỉ chủ quán) =====================

    /** Bảng tick đầy đủ: danh sách quyền (theo nhóm) + quyền hiện tại của từng vai trò. */
    public Matrix matrix() {
        List<PermInfo> perms = Arrays.stream(Perm.values())
                .map(p -> new PermInfo(p, p.group(), p.label())).toList();
        List<RolePerms> roles = Arrays.stream(Role.values())
                .map(r -> new RolePerms(r, r.label(), r != Role.ADMIN, of(r))).toList();
        return new Matrix(perms, roles);
    }

    /** Ghi lại toàn bộ tick của 1 vai trò (xóa hết rồi ghi danh sách mới - đơn giản, không sợ sót). */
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

    /** "Khôi phục mặc định": ghi lại quyền mặc định khai báo trong enum Perm cho cả 5 vai trò. */
    public Matrix resetDefaults() {
        tx.executeWithoutResult(s -> {
            repo.deleteAllInBatch();
            repo.saveAll(defaultRows());
        });
        cache = null;
        return matrix();
    }

    // ===================== Bộ nhớ đệm =====================

    /**
     * Đọc bảng vào bộ nhớ (lần đầu, hoặc sau khi sửa). Bảng TRỐNG = CSDL mới chạy V4 lần đầu
     * -> ghi quyền mặc định. synchronized: 2 request đến cùng lúc thì chỉ 1 request đọc / ghi.
     */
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

    /** Các dòng quyền mặc định lấy từ enum Perm (mỗi quyền x mỗi vai trò mặc định của nó). */
    private static List<RolePermission> defaultRows() {
        return Arrays.stream(Perm.values())
                .flatMap(p -> p.defaults().stream().map(r -> new RolePermission(r, p)))
                .toList();
    }
}
