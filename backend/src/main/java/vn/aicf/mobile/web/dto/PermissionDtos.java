package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;

import java.util.List;
import java.util.Set;

public final class PermissionDtos {

    private PermissionDtos() {
    }

    public record PermInfo(Perm code, @Schema(example = "Bán hàng") String group,
                           @Schema(example = "Thu tiền (tiền mặt, chuyển khoản)") String label) {
    }

    public record RolePerms(Role role, @Schema(example = "Thu ngân") String label, boolean editable, Set<Perm> perms) {
    }

    public record Matrix(List<PermInfo> perms, List<RolePerms> roles) {
    }

    public record UpdateRequest(
            @Schema(example = "[\"ORDER\",\"KITCHEN\",\"PAYMENT\",\"SHIFT_OPEN\",\"ATTENDANCE\",\"AI_CHAT\"]")
            @NotNull(message = "gửi danh sách quyền (có thể rỗng)") Set<Perm> perms) {
    }
}
