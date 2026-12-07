-- =============================================================================
-- BƯỚC 8 (V8): TÀI KHOẢN + CHẤM CÔNG
-- -----------------------------------------------------------------------------
-- users.password_enc : mật khẩu hiện tại, mã hóa AES (khóa ở data/password.key) để CHỦ QUÁN xem lại được
--                      khi nhân viên quên. Đăng nhập vẫn chỉ so với password_hash (BCrypt).
--                      NULL = tài khoản tạo trước bản này, chưa biết mật khẩu (cấp lại 1 lần là có).
--
-- attendance.shift_start / shift_end : giờ ca đã phân lúc vào ca (NULL = hôm đó không có lịch ca),
--                      để biết vào "Đúng giờ" hay "Không có lịch ca", và được "Vào ca lại" tới mấy giờ.
-- attendance.reopen_count : số lần bấm nhầm Ra ca rồi Vào ca lại (quản lý xem để tránh lạm dụng).
-- =============================================================================

ALTER TABLE users ADD COLUMN password_enc TEXT;

ALTER TABLE attendance ADD COLUMN shift_start TEXT;
ALTER TABLE attendance ADD COLUMN shift_end TEXT;
ALTER TABLE attendance ADD COLUMN reopen_count INTEGER NOT NULL DEFAULT 0;

UPDATE attendance
SET shift_start = (SELECT w.start_time FROM work_schedules w
                   WHERE w.user_id = attendance.user_id AND w.work_date = attendance.work_date),
    shift_end   = (SELECT w.end_time FROM work_schedules w
                   WHERE w.user_id = attendance.user_id AND w.work_date = attendance.work_date);
