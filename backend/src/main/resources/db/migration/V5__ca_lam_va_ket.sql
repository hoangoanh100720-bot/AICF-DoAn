-- =============================================================================
-- BƯỚC 5 (V5): CA LÀM & KÉT TIỀN (giống AICF, rút gọn)                              [Khối 9 - TV2]
-- -----------------------------------------------------------------------------
-- Quán có 1 két tiền mặt -> tại 1 thời điểm chỉ có TỐI ĐA 1 ca đang mở.
--   Mở ca   : thu ngân đếm tiền lẻ để sẵn trong két (tiền đầu ca).
--   Trong ca: bán tiền mặt (lấy từ bảng orders theo giờ thu tiền), thu thêm / chi ra ngoài bán hàng
--             (vd chi mua đá 50.000, thu tiền khách trả nợ) -> ghi vào shift_cash_entries, BẮT BUỘC lý do.
--   Đóng ca : đếm tiền thật trong két -> so với số máy tính:
--             két phải có = tiền đầu ca + bán tiền mặt + thu thêm - chi ra
--             chênh lệch  = tiền đếm được - két phải có   (âm = thiếu, dương = thừa)
--             lệch khác 0 thì báo quản lý (thông báo trong app + FCM).
-- Thu tiền mặt khi CHƯA mở ca bị từ chối (OrderService.pay -> ShiftService.requireOpenForCash).
--
--   users 1───n shifts 1───n shift_cash_entries n───1 users
-- =============================================================================

CREATE TABLE IF NOT EXISTS shifts (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    status        TEXT    NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    opened_by     INTEGER NOT NULL REFERENCES users (id),  -- ai mở ca
    opened_at     TEXT    NOT NULL,                        -- giờ mở ca: bán tiền mặt tính từ giờ này
    opening_cash  INTEGER NOT NULL CHECK (opening_cash >= 0),  -- tiền đầu ca (đồng)
    closed_by     INTEGER REFERENCES users (id),           -- ai đóng ca (NULL = ca đang mở)
    closed_at     TEXT,
    -- 5 cột dưới CHỤP LẠI lúc đóng ca (sau này sửa đơn cũ cũng không làm đổi báo cáo ca đã chốt)
    cash_sales    INTEGER,                                 -- tổng bill thu tiền mặt trong ca
    cash_in       INTEGER,                                 -- tổng thu thêm
    cash_out      INTEGER,                                 -- tổng chi ra
    expected_cash INTEGER,                                 -- két phải có
    counted_cash  INTEGER CHECK (counted_cash IS NULL OR counted_cash >= 0),  -- tiền đếm thực tế
    difference    INTEGER,                                 -- đếm được - phải có
    note          TEXT,                                    -- ghi chú lúc mở / đóng ca
    created_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
-- Chỉ MỘT ca mở cùng lúc: chỉ mục UNIQUE "một phần" (partial index) chỉ xét các dòng status = 'OPEN'.
-- Hai máy cùng bấm Mở ca thì máy thứ hai bị CSDL từ chối, không thể sinh 2 ca mở.
CREATE UNIQUE INDEX IF NOT EXISTS ux_shifts_one_open ON shifts (status) WHERE status = 'OPEN';
CREATE INDEX IF NOT EXISTS idx_shifts_closed_at ON shifts (closed_at);

CREATE TABLE IF NOT EXISTS shift_cash_entries (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    shift_id    INTEGER NOT NULL REFERENCES shifts (id) ON DELETE CASCADE,
    type        TEXT    NOT NULL CHECK (type IN ('IN', 'OUT')),   -- IN: thu thêm vào két; OUT: chi ra từ két
    amount      INTEGER NOT NULL CHECK (amount > 0),
    reason      TEXT    NOT NULL,                                  -- lý do (bắt buộc): 'Mua đá', 'Trả tiền ship'...
    created_by  INTEGER NOT NULL REFERENCES users (id),
    created_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE INDEX IF NOT EXISTS idx_cash_entries_shift ON shift_cash_entries (shift_id);
