package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.RolePermission;

/** Truy vấn bảng ROLE_PERMISSIONS (ô tick quyền của từng vai trò). */
public interface RolePermissionRepository extends JpaRepository<RolePermission, Long> {

    /** Bỏ hết tick của 1 vai trò (trước khi ghi lại danh sách mới). */
    @Modifying
    @Query("DELETE FROM RolePermission rp WHERE rp.role = :role")
    void deleteByRole(@Param("role") Role role);
}
