-- =============================================================================
-- LƯỢC ĐỒ CƠ SỞ DỮ LIỆU SQLITE - AICF Coffee Mobile
-- BƯỚC 1 (V1) CỦA FLYWAY: 13 bảng ban đầu của app.
-- -----------------------------------------------------------------------------
-- Flyway chạy file này 1 LẦN cho mỗi CSDL rồi ghi vào bảng flyway_schema_history.
-- KHÔNG sửa file này nữa: muốn đổi bảng thì thêm file mới V2__..., V3__... (xem V2 để biết cách viết).
-- Các cột thêm ở bước sau được ghi chú tại bảng tương ứng bên dưới ("thêm ở V2").
-- Mọi lệnh đều là "CREATE ... IF NOT EXISTS": CSDL tạo từ bản cũ (trước khi dùng Flyway) đã có bảng
-- thì lệnh không làm gì, dữ liệu cũ không bị xóa (application.yml: baseline-version 0).
--
-- Quy ước chung:
--   * Khóa chính: id INTEGER PRIMARY KEY AUTOINCREMENT (SQLite tự tăng, không dùng lại id đã xóa).
--   * Ngày giờ: lưu dạng TEXT 'YYYY-MM-DD HH:MM:SS' (giờ Việt Nam). SQLite không có kiểu DATETIME
--     riêng; lưu chuỗi theo định dạng này thì so sánh / sắp xếp theo chữ cũng đúng theo thời gian.
--     Phía Java đổi qua lại bằng lớp LocalDateTimeConverter.
--   * Đúng/Sai (boolean): INTEGER 0 = sai, 1 = đúng (SQLite không có kiểu BOOLEAN).
--   * Tiền: INTEGER, đơn vị đồng (VND không có số lẻ nên không cần kiểu thập phân).
--   * Giá trị liệt kê (vai trò, trạng thái...): TEXT + ràng buộc CHECK để chỉ nhận giá trị hợp lệ.
--   * Khóa ngoại cần PRAGMA foreign_keys=ON (đã bật trên URL kết nối trong application.yml).
--
-- Sơ đồ quan hệ (ERD rút gọn):
--
--   users 1───n orders n───1 dining_tables      (users = nhân viên tạo đơn: orders.created_by)
--     │            │
--     │            1
--     │            │
--     │            n
--     │       order_items n───1 products n───1 categories
--     │            │                │
--     │            │                1
--     │            │                │
--     │            │                n
--     │            │          recipe_items n───1 ingredients 1───n stock_movements
--     │            └──────────────────────────────────────────────────────┘ (order_item_id: trừ kho khi pha xong)
--     │
--     ├──1───n chat_messages     (lịch sử chat AI của từng người)
--     ├──1───n device_tokens     (mã FCM của từng điện thoại để gửi thông báo đẩy)
--     └──1───n notifications     (hộp thư thông báo trong app)
--
--   app_settings: bảng khóa - giá trị, lưu cấu hình đổi được lúc chạy (khóa API AI, tài khoản nhận tiền VietQR...)
--   * Số lượng nguyên liệu: REAL (có số lẻ, vd 0.5 quả cam, 12.5 g).
-- =============================================================================


-- -----------------------------------------------------------------------------
-- 1. USERS - Tài khoản người dùng của quán (chủ quán, quản lý, nhân viên bán hàng).
--    Không có tài khoản khách: tài khoản do chủ quán / quản lý tạo trong app.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    username      TEXT    NOT NULL UNIQUE,              -- tên đăng nhập
    password_hash TEXT,                                 -- mật khẩu đã băm BCrypt; NULL nếu chỉ đăng nhập bằng Google
    full_name     TEXT    NOT NULL,                     -- họ tên hiển thị
    email         TEXT    UNIQUE,                       -- email; trùng email tài khoản Google thì đăng nhập Google được
    phone         TEXT,                                 -- số điện thoại liên hệ
    avatar_url    TEXT,                                 -- ảnh đại diện (Google trả về khi đăng nhập Firebase)
    role          TEXT    NOT NULL DEFAULT 'STAFF'
                  CHECK (role IN ('OWNER', 'MANAGER', 'STAFF')),
                                                        -- OWNER: chủ quán; MANAGER: quản lý; STAFF: nhân viên bán hàng
    firebase_uid  TEXT    UNIQUE,                       -- mã người dùng bên Firebase Authentication (đăng nhập Google)
    active        INTEGER NOT NULL DEFAULT 1,           -- 0 = bị khóa, không đăng nhập được
    created_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);


-- -----------------------------------------------------------------------------
-- 2. CATEGORIES - Danh mục món (Cà phê, Trà, Bánh...)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS categories (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT    NOT NULL UNIQUE,                -- tên danh mục, không trùng
    description TEXT,                                   -- mô tả ngắn
    icon        TEXT,                                   -- biểu tượng (emoji) hiển thị trên app, ví dụ '☕'
    sort_order  INTEGER NOT NULL DEFAULT 0,             -- thứ tự hiển thị, số nhỏ đứng trước
    created_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);


-- -----------------------------------------------------------------------------
-- 3. PRODUCTS - Món trong thực đơn
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS products (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    category_id INTEGER NOT NULL
                REFERENCES categories (id) ON DELETE RESTRICT,
                                                        -- thuộc danh mục nào; KHÔNG cho xóa danh mục còn món
    name        TEXT    NOT NULL,                       -- tên món
    description TEXT,                                   -- mô tả (AI dùng để tư vấn món)
    price       INTEGER NOT NULL CHECK (price >= 0),    -- giá bán, đơn vị đồng
    image_url   TEXT,                                   -- link ảnh món
    available   INTEGER NOT NULL DEFAULT 1,             -- 1 = đang bán, 0 = tạm hết (vẫn giữ trong đơn cũ)
    created_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
-- Chỉ mục giúp lọc món theo danh mục nhanh hơn
CREATE INDEX IF NOT EXISTS idx_products_category ON products (category_id);


-- -----------------------------------------------------------------------------
-- 4. DINING_TABLES - Bàn trong quán (sơ đồ bàn trên app: bàn trống / đang có khách)
--    Tên bảng không dùng "tables" vì dễ nhầm với từ khóa / khái niệm "bảng" của CSDL.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS dining_tables (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL UNIQUE,                 -- tên bàn, ví dụ 'Bàn 01'
    area       TEXT,                                    -- khu vực: 'Trong nhà', 'Sân vườn'...
    seats      INTEGER NOT NULL DEFAULT 4 CHECK (seats > 0), -- số ghế
    active     INTEGER NOT NULL DEFAULT 1,              -- 0 = bàn tạm không dùng
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);


-- -----------------------------------------------------------------------------
-- 5. ORDERS - Đơn hàng = "bill" của 1 bàn hoặc 1 đơn mang đi, do NHÂN VIÊN tạo khi khách gọi món.
--    Chi tiết từng món nằm ở order_items.
--    Vòng đời trạng thái:
--      NEW (chờ pha) -> PREPARING (đang pha) -> READY (xong, chờ mang ra) -> SERVED (đã phục vụ)
--      Đã phục vụ + đã thanh toán -> COMPLETED (hoàn tất, bàn trống trở lại)
--      Chưa thanh toán thì có thể -> CANCELLED (hủy)
--    Mỗi bàn chỉ có tối đa 1 đơn đang mở (chưa COMPLETED / CANCELLED): kiểm tra ở OrderService.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS orders (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    code            TEXT    NOT NULL UNIQUE,            -- mã đơn cho người đọc, ví dụ 'DH20261015-0007'
    created_by      INTEGER NOT NULL
                    REFERENCES users (id) ON DELETE RESTRICT,   -- nhân viên tạo đơn
    table_id        INTEGER
                    REFERENCES dining_tables (id) ON DELETE SET NULL, -- bàn (NULL nếu mang đi)
    order_type      TEXT    NOT NULL DEFAULT 'TAKEAWAY'
                    CHECK (order_type IN ('DINE_IN', 'TAKEAWAY')), -- tại bàn / mang đi
    status          TEXT    NOT NULL DEFAULT 'NEW'
                    CHECK (status IN ('NEW', 'PREPARING', 'READY', 'SERVED', 'COMPLETED', 'CANCELLED')),
    total_amount    INTEGER NOT NULL DEFAULT 0 CHECK (total_amount >= 0), -- tổng tiền = tổng (đơn giá x số lượng) các món
    payment_method  TEXT
                    CHECK (payment_method IN ('CASH', 'BANK_TRANSFER', 'E_WALLET')), -- NULL khi chưa thanh toán
    paid            INTEGER NOT NULL DEFAULT 0,         -- 1 = đã thanh toán
    paid_at         TEXT,                               -- lúc thu tiền (doanh thu tính theo ngày thu tiền)
    amount_received INTEGER CHECK (amount_received >= 0), -- tiền mặt khách đưa (tính tiền thối)
    note            TEXT,                               -- ghi chú cho cả đơn (vd 'khách ngồi ngoài ban công')
    cancel_reason   TEXT,                               -- lý do hủy (nếu có)
    created_at      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
    -- thêm ở V2: request_id (mã chống gửi trùng khi mở bill)
);
CREATE INDEX IF NOT EXISTS idx_orders_creator ON orders (created_by);
CREATE INDEX IF NOT EXISTS idx_orders_status  ON orders (status);
CREATE INDEX IF NOT EXISTS idx_orders_created ON orders (created_at);  -- lịch sử đơn theo ngày
CREATE INDEX IF NOT EXISTS idx_orders_paid    ON orders (paid_at);     -- thống kê doanh thu theo ngày


-- -----------------------------------------------------------------------------
-- 6. ORDER_ITEMS - Từng dòng món trong đơn
--    Lưu lại product_name và unit_price TẠI THỜI ĐIỂM ĐẶT: sau này quán đổi giá / đổi tên món
--    thì đơn cũ vẫn đúng số tiền đã bán (nguyên tắc "chụp lại dữ liệu" - snapshot).
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS order_items (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    order_id     INTEGER NOT NULL
                 REFERENCES orders (id) ON DELETE CASCADE,   -- xóa đơn thì xóa luôn các dòng món
    product_id   INTEGER
                 REFERENCES products (id) ON DELETE SET NULL, -- món gốc (NULL nếu món đã bị xóa khỏi thực đơn)
    product_name TEXT    NOT NULL,                     -- tên món lúc đặt
    unit_price   INTEGER NOT NULL CHECK (unit_price >= 0), -- đơn giá lúc đặt
    quantity     INTEGER NOT NULL CHECK (quantity > 0),  -- số lượng
    note         TEXT                                  -- ghi chú riêng cho món: 'ít đá', 'không đường'...
    -- thêm ở V2: made_at (lúc pha xong), served_at (lúc mang ra), request_id (mã chống gửi trùng khi gọi thêm)
);
CREATE INDEX IF NOT EXISTS idx_order_items_order ON order_items (order_id);


-- -----------------------------------------------------------------------------
-- 7. CHAT_MESSAGES - Lịch sử trò chuyện với Trợ lý AI (mỗi người dùng một luồng riêng)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_messages (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER NOT NULL
               REFERENCES users (id) ON DELETE CASCADE,
    role       TEXT    NOT NULL CHECK (role IN ('USER', 'ASSISTANT')), -- ai nói: người dùng hay AI
    content    TEXT    NOT NULL,                       -- nội dung tin nhắn
    mode       TEXT,                                   -- với tin của AI: 'LLM' (AI thật) | 'OFFLINE' (chế độ cơ bản)
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE INDEX IF NOT EXISTS idx_chat_user ON chat_messages (user_id, id);


-- -----------------------------------------------------------------------------
-- 8. DEVICE_TOKENS - Mã thiết bị Firebase Cloud Messaging (FCM)
--    Mỗi điện thoại / trình duyệt cài app sẽ có 1 mã; backend gửi thông báo đẩy tới các mã của người dùng.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS device_tokens (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER NOT NULL
               REFERENCES users (id) ON DELETE CASCADE,
    token      TEXT    NOT NULL UNIQUE,                -- mã FCM (1 mã chỉ thuộc 1 người: đăng nhập tài khoản khác thì chuyển chủ)
    platform   TEXT    NOT NULL DEFAULT 'WEB'
               CHECK (platform IN ('WEB', 'ANDROID', 'IOS')),
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);


-- -----------------------------------------------------------------------------
-- 9. NOTIFICATIONS - Hộp thư thông báo trong app
--    Luôn được lưu kể cả khi chưa cấu hình Firebase -> app vẫn xem được thông báo.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notifications (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER NOT NULL
               REFERENCES users (id) ON DELETE CASCADE,  -- người nhận
    title      TEXT    NOT NULL,                       -- tiêu đề, ví dụ 'Đơn DH...-0007 đã xong'
    body       TEXT    NOT NULL,                       -- nội dung
    order_id   INTEGER
               REFERENCES orders (id) ON DELETE SET NULL, -- đơn liên quan (để bấm vào mở đơn)
    is_read    INTEGER NOT NULL DEFAULT 0,             -- 1 = đã đọc
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications (user_id, is_read);


-- -----------------------------------------------------------------------------
-- 10. APP_SETTINGS - Cấu hình dạng khóa / giá trị, chủ quán đổi được ngay trên app
--     Ví dụ: 'shop.name' = 'AICF Coffee', 'ai.provider' = 'gemini', 'ai.gemini_api_key' = '...'
--     Khóa nào chưa có ở đây thì backend dùng giá trị mặc định trong application.yml.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS app_settings (
    setting_key   TEXT PRIMARY KEY,                    -- tên cấu hình
    setting_value TEXT,                                -- giá trị (luôn lưu dạng chữ)
    updated_at    TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);


-- -----------------------------------------------------------------------------
-- 11. INGREDIENTS - Nguyên liệu trong kho (cà phê bột, sữa đặc, trân châu...)
--     stock tự giảm khi quầy pha xong món (theo công thức), tăng khi nhập hàng.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ingredients (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL UNIQUE,                -- tên nguyên liệu
    unit       TEXT    NOT NULL,                       -- đơn vị: g, ml, quả, cái...
    stock      REAL    NOT NULL DEFAULT 0,             -- tồn kho hiện tại (âm = dùng quá số đã nhập, cần kiểm kho)
    min_stock  REAL    NOT NULL DEFAULT 0 CHECK (min_stock >= 0), -- dưới mức này thì báo "sắp hết"
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);


-- -----------------------------------------------------------------------------
-- 12. RECIPE_ITEMS - Công thức: 1 phần món dùng bao nhiêu nguyên liệu
--     Ví dụ: 1 ly Cà phê sữa đá = 25 g cà phê bột + 30 ml sữa đặc.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS recipe_items (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id    INTEGER NOT NULL
                  REFERENCES products (id) ON DELETE CASCADE,     -- xóa món thì xóa luôn công thức
    ingredient_id INTEGER NOT NULL
                  REFERENCES ingredients (id) ON DELETE RESTRICT, -- nguyên liệu đang có trong công thức thì không xóa được
    quantity      REAL    NOT NULL CHECK (quantity > 0),          -- lượng dùng cho 1 phần
    created_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    UNIQUE (product_id, ingredient_id)
);
CREATE INDEX IF NOT EXISTS idx_recipe_product ON recipe_items (product_id);


-- -----------------------------------------------------------------------------
-- 13. STOCK_MOVEMENTS - Lịch sử xuất / nhập kho (mỗi lần tồn kho thay đổi là 1 dòng)
--     SALE: trừ khi pha xong món (gắn order_item_id -> mỗi món chỉ bị trừ 1 lần)
--     IMPORT: nhập hàng · ADJUST: kiểm kho (đếm thực tế, ghi chênh lệch: hao hụt, đổ vỡ...)
--     Lượng dùng 7 ngày gần nhất (SALE) là cơ sở để Trợ lý AI gợi ý lượng cần nhập.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS stock_movements (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    ingredient_id INTEGER NOT NULL
                  REFERENCES ingredients (id) ON DELETE CASCADE,
                  -- InventoryService KHÔNG cho xóa nguyên liệu đã có lịch sử (giữ số liệu báo cáo / dự báo),
                  -- nên CASCADE chỉ xảy ra khi sửa tay CSDL
    change_qty    REAL    NOT NULL,                     -- âm = xuất, dương = nhập
    reason        TEXT    NOT NULL CHECK (reason IN ('SALE', 'IMPORT', 'ADJUST')),
    order_item_id INTEGER
                  REFERENCES order_items (id) ON DELETE SET NULL, -- món đã làm (với SALE)
    order_code    TEXT,                                 -- mã đơn (giữ lại để xem lịch sử)
    note          TEXT,
    created_by    INTEGER
                  REFERENCES users (id) ON DELETE SET NULL,
    stock_after   REAL    NOT NULL,                     -- tồn kho ngay sau lần thay đổi này
    created_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE INDEX IF NOT EXISTS idx_stock_ingredient ON stock_movements (ingredient_id, id);
CREATE INDEX IF NOT EXISTS idx_stock_order_item ON stock_movements (order_item_id);
