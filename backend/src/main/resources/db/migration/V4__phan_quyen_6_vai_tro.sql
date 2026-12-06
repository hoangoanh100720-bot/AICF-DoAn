-- =============================================================================
-- BƯỚC 4 (V4): PHÂN QUYỀN 6 VAI TRÒ + TICK QUYỀN (giống AICF)                     [Khối 2 - TV1]
-- -----------------------------------------------------------------------------
-- 1. Đổi users.role từ 3 vai trò cũ sang 6 vai trò:
--      OWNER   -> ADMIN    (chủ quán)
--      MANAGER -> MANAGER  (quản lý)
--      STAFF   -> CASHIER  (thu ngân: làm đúng các việc nhân viên bán hàng cũ làm)
--    Thêm mới: BARISTA (pha chế), WAITER (phục vụ), DELIVERY (giao hàng).
--
--    SQLite KHÔNG sửa được ràng buộc CHECK của cột có sẵn, và không xóa - tạo lại bảng users được
--    (bảng orders, notifications... đang có khóa ngoại trỏ tới users). Cách làm an toàn:
--      a. đổi tên cột cũ  role -> role_cu   (CHECK cũ đi theo cột cũ)
--      b. thêm cột role MỚI với CHECK 6 vai trò, mặc định CASHIER
--      c. chép giá trị cũ sang theo bảng đổi tên ở trên
--      d. xóa cột cũ (SQLite >= 3.35; sqlite-jdbc trong pom.xml là 3.53)
--
-- 2. Bảng role_permissions: mỗi dòng = "vai trò X được quyền Y" (1 ô được tick trên màn Phân quyền).
--    Chủ quán (ADMIN) luôn có mọi quyền nên KHÔNG có dòng nào trong bảng.
--    Bảng để trống ở đây: lần đầu chạy, PermissionService (Java) ghi quyền mặc định lấy từ enum Perm,
--    để danh sách mặc định chỉ nằm ở MỘT chỗ.
--
--   users n───1 (role) ───n role_permissions
-- =============================================================================

ALTER TABLE users RENAME COLUMN role TO role_cu;

ALTER TABLE users ADD COLUMN role TEXT NOT NULL DEFAULT 'CASHIER'
    CHECK (role IN ('ADMIN', 'MANAGER', 'CASHIER', 'BARISTA', 'WAITER', 'DELIVERY'));

UPDATE users SET role = CASE role_cu
                            WHEN 'OWNER'   THEN 'ADMIN'
                            WHEN 'MANAGER' THEN 'MANAGER'
                            ELSE 'CASHIER'
                        END;

ALTER TABLE users DROP COLUMN role_cu;


CREATE TABLE IF NOT EXISTS role_permissions (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    role       TEXT    NOT NULL
               CHECK (role IN ('MANAGER', 'CASHIER', 'BARISTA', 'WAITER', 'DELIVERY')),  -- không có ADMIN
    perm       TEXT    NOT NULL,                       -- tên hằng trong enum Perm: 'PAYMENT', 'STATS_VIEW'...
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    UNIQUE (role, perm)                                -- mỗi ô tick chỉ 1 dòng
);
