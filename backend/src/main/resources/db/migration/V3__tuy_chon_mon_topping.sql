-- =============================================================================
-- BƯỚC 3 (V3): TÙY CHỌN MÓN CÓ GIÁ - SIZE, TOPPING... (giống AICF: bảng product_options)
-- -----------------------------------------------------------------------------
-- Chủ quán / quản lý tạo ở "Thực đơn & bàn" -> thẻ "Topping". Nhân viên chạm món có tùy chọn thì app hỏi:
--   nhóm "chọn 1" (vd Size M / L)      : nút tròn, mặc định lựa chọn đầu tiên còn bán
--   nhóm chọn nhiều (vd Topping)       : ô tick, không chọn gì cũng được
-- Giá tùy chọn CỘNG vào giá món. Tùy chọn có thể trừ kho 1 nguyên liệu (vd Trân châu 30 g / phần) khi quầy bấm Xong;
-- nguyên liệu còn ít hơn 1 phần thì tùy chọn hiện "Hết", không gọi được.
--
--   product_options 1───n order_item_options n───1 order_items
--   categories 1───n product_options (NULL = áp cho mọi món)   ingredients 1───n product_options
-- =============================================================================

CREATE TABLE IF NOT EXISTS product_options (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    group_name     TEXT    NOT NULL,                      -- nhóm: 'Size', 'Topping', 'Thêm'...
    name           TEXT    NOT NULL,                      -- tên lựa chọn: 'Size L', 'Trân châu đường đen'
    price          INTEGER NOT NULL DEFAULT 0 CHECK (price >= 0),  -- giá cộng thêm cho 1 phần (đồng)
    single_choice  INTEGER NOT NULL DEFAULT 0,            -- 1 = trong nhóm chỉ được chọn 1 (Size); 0 = chọn nhiều (Topping)
    category_id    INTEGER
                   REFERENCES categories (id) ON DELETE CASCADE,
                                                          -- áp cho món thuộc danh mục này; NULL = áp cho MỌI món
    ingredient_id  INTEGER
                   REFERENCES ingredients (id) ON DELETE RESTRICT,
                                                          -- nguyên liệu trừ kho khi pha xong (NULL = không trừ kho)
    ingredient_qty REAL    CHECK (ingredient_qty IS NULL OR ingredient_qty > 0),  -- lượng nguyên liệu cho 1 phần
    available      INTEGER NOT NULL DEFAULT 1,            -- 0 = ngừng bán (không hiện khi gọi món, đơn cũ vẫn giữ)
    sort_order     INTEGER NOT NULL DEFAULT 0,            -- thứ tự trong nhóm, số nhỏ trước (lựa chọn đầu = mặc định của nhóm chọn 1)
    created_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE INDEX IF NOT EXISTS idx_options_category ON product_options (category_id);

-- Dòng món: CHỤP LẠI tùy chọn lúc gọi (đổi giá / tên topping sau này không làm sai bill cũ)
ALTER TABLE order_items ADD COLUMN options_text  TEXT;                         -- 'Size L, Trân châu đường đen'
ALTER TABLE order_items ADD COLUMN options_price INTEGER NOT NULL DEFAULT 0;   -- tổng giá tùy chọn của 1 phần
                                                                               -- thành tiền = (unit_price + options_price) x quantity

-- Món nào đã chọn tùy chọn nào (để trừ kho topping khi pha xong, và biết tùy chọn đã có trong đơn thì không xóa)
CREATE TABLE IF NOT EXISTS order_item_options (
    order_item_id INTEGER NOT NULL
                  REFERENCES order_items (id) ON DELETE CASCADE,       -- bớt món thì bỏ luôn tùy chọn của món
    option_id     INTEGER NOT NULL
                  REFERENCES product_options (id) ON DELETE RESTRICT,  -- tùy chọn đã có trong đơn: không xóa, chỉ ngừng bán
    PRIMARY KEY (order_item_id, option_id)
);
CREATE INDEX IF NOT EXISTS idx_item_options_option ON order_item_options (option_id);
