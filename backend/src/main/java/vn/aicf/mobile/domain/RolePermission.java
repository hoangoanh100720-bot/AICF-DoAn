package vn.aicf.mobile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.aicf.mobile.common.BaseEntity;

/** Bảng ROLE_PERMISSIONS - 1 dòng = vai trò {@link #role} được quyền {@link #perm} (1 ô tick). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "role_permissions")
public class RolePermission extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Perm perm;

    public RolePermission(Role role, Perm perm) {
        this.role = role;
        this.perm = perm;
    }
}
