package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.service.PermissionService;
import vn.aicf.mobile.web.dto.PermissionDtos.Matrix;
import vn.aicf.mobile.web.dto.PermissionDtos.RolePerms;
import vn.aicf.mobile.web.dto.PermissionDtos.UpdateRequest;

/**
 * API PHÂN QUYỀN - chỉ CHỦ QUÁN (SecurityConfig: /api/permissions/** = ROLE_ADMIN).            [Khối 2 - TV1]
 * <pre>
 *   GET  /api/permissions          bảng tick: 14 quyền x 6 vai trò
 *   PUT  /api/permissions/{role}   ghi lại danh sách quyền của 1 vai trò (ADMIN -> 400)
 *   POST /api/permissions/reset    khôi phục quyền mặc định của cả 5 vai trò
 * </pre>
 * Quyền của NGƯỜI ĐANG ĐĂNG NHẬP không cần API riêng: nằm sẵn trong trường "permissions"
 * của /api/users/me và của kết quả đăng nhập.
 */
@Tag(name = "14. Phân quyền", description = "Chủ quán tick quyền cho từng vai trò")
@RestController
@RequestMapping("/api/permissions")
public class PermissionController {

    private final PermissionService permissions;

    public PermissionController(PermissionService permissions) {
        this.permissions = permissions;
    }

    @GetMapping
    @Operation(summary = "Bảng phân quyền: danh sách quyền + quyền hiện tại của 6 vai trò (ADMIN)")
    public Matrix matrix() {
        return permissions.matrix();
    }

    @PutMapping("/{role}")
    @Operation(summary = "Ghi lại quyền của 1 vai trò (ADMIN)",
            description = "Gửi TOÀN BỘ danh sách quyền mới (ô nào không có trong danh sách = bỏ tick). "
                    + "Có hiệu lực ngay ở request tiếp theo của nhân viên. role = ADMIN -> 400.")
    public RolePerms update(@PathVariable Role role, @Valid @RequestBody UpdateRequest request) {
        return permissions.update(role, request.perms());
    }

    @PostMapping("/reset")
    @Operation(summary = "Khôi phục quyền mặc định cho cả 5 vai trò (ADMIN)")
    public Matrix reset() {
        return permissions.resetDefaults();
    }
}
