package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;

import java.util.List;
import java.util.Set;

/** DTO cho nhóm API phân quyền /api/permissions.                                         [Khối 2 - TV1] */
public final class PermissionDtos {

    private PermissionDtos() {
    }

    /** 1 quyền (1 hàng ô tick): mã, nhóm, mô tả. */
    public record PermInfo(Perm code, @Schema(example = "Bán hàng") String group,
                           @Schema(example = "Thu tiền (tiền mặt, chuyển khoản)") String label) {
    }

    /** Quyền hiện tại của 1 vai trò. editable = false với chủ quán (luôn có mọi quyền). */
    public record RolePerms(Role role, @Schema(example = "Thu ngân") String label, boolean editable, Set<Perm> perms) {
    }

    /** GET /api/permissions: danh sách quyền + tick của 6 vai trò. */
    public record Matrix(List<PermInfo> perms, List<RolePerms> roles) {
    }

    /** PUT /api/permissions/{role}: danh sách quyền MỚI của vai trò (thay toàn bộ danh sách cũ). */
    public record UpdateRequest(
            @Schema(example = "[\"ORDER\",\"KITCHEN\",\"PAYMENT\",\"SHIFT_OPEN\",\"ATTENDANCE\",\"AI_CHAT\"]")
            @NotNull(message = "gửi danh sách quyền (có thể rỗng)") Set<Perm> perms) {
    }
}
