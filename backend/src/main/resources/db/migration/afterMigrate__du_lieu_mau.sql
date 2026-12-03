-- =============================================================================
-- DỮ LIỆU MẪU - chỉ thêm khi bảng còn TRỐNG (lần chạy đầu tiên)
-- -----------------------------------------------------------------------------
-- Tên file "afterMigrate__..." là quy ước của Flyway: chạy SAU MỖI LẦN khởi động, khi các bước V1, V2...
-- đã xong (bảng đã đủ cột). Vì chạy mỗi lần nên mọi câu lệnh phải chạy lại được nhiều lần mà không hỏng dữ liệu.
-- Mẫu câu lệnh:  INSERT INTO bang (...) SELECT ... WHERE NOT EXISTS (SELECT 1 FROM bang);
-- => Lần sau khởi động, bảng đã có dữ liệu nên câu lệnh không thêm gì (không ghi đè sửa đổi của chủ quán).
-- Tài khoản người dùng KHÔNG nằm ở đây vì mật khẩu phải băm BCrypt: xem lớp DataSeeder.java.
-- Ảnh món: đường dẫn tương đối /img/... do backend phục vụ từ thư mục frontend/www/img.
-- =============================================================================

-- ---------- Danh mục (id cố định để các món bên dưới tham chiếu) ----------
INSERT INTO categories (id, name, description, icon, sort_order)
SELECT * FROM (
    SELECT 1, 'Cà phê', 'Cà phê pha phin và pha máy', '☕', 1
    UNION ALL SELECT 2, 'Trà & Trà sữa', 'Trà trái cây, trà sữa', '🍵', 2
    UNION ALL SELECT 3, 'Đá xay', 'Đồ uống đá xay mát lạnh', '🧋', 3
    UNION ALL SELECT 4, 'Bánh ngọt', 'Bánh ăn kèm', '🍰', 4
) WHERE NOT EXISTS (SELECT 1 FROM categories);

-- ---------- Món (category_id, tên, mô tả, giá, ảnh) ----------
-- Gộp nhiều dòng trong 1 câu INSERT ... SELECT ... UNION ALL ... để vẫn giữ điều kiện "bảng trống"
INSERT INTO products (category_id, name, description, price, image_url, available)
SELECT * FROM (
    SELECT 1, 'Cà phê sữa đá',   'Cà phê phin truyền thống pha sữa đặc, đậm vị',      29000, '/img/ca-phe-sua-da.jpg', 1
    UNION ALL SELECT 1, 'Cà phê đen đá', 'Phin robusta nguyên chất, không đường hoặc ít đường', 25000, '/img/ca-phe-den-da.jpg', 1
    UNION ALL SELECT 1, 'Bạc xỉu',       'Nhiều sữa, ít cà phê, hợp người mới uống',          32000, '/img/bac-xiu.jpg', 1
    UNION ALL SELECT 1, 'Latte',         'Espresso với sữa tươi đánh nóng, có latte art',     45000, '/img/latte.jpg', 1
    UNION ALL SELECT 1, 'Cappuccino',    'Espresso, sữa nóng và lớp bọt sữa dày',             45000, '/img/cappuccino.jpg', 1
    UNION ALL SELECT 2, 'Trà đào cam sả','Trà đen, đào ngâm, cam tươi và sả, thanh mát',      39000, '/img/tra-dao-cam-sa.jpg', 1
    UNION ALL SELECT 2, 'Trà sữa trân châu','Trà sữa đài loan với trân châu đường đen',       35000, '/img/tra-sua-tran-chau.jpg', 1
    UNION ALL SELECT 2, 'Trà vải',       'Trà xanh nhài với vải thiều',                       39000, '/img/tra-vai.jpg', 1
    UNION ALL SELECT 3, 'Cookie đá xay', 'Đá xay bánh quy socola, kem tươi',                  49000, '/img/cookie-da-xay.jpg', 1
    UNION ALL SELECT 3, 'Matcha đá xay', 'Bột trà xanh Nhật, sữa tươi, kem tươi',             52000, '/img/matcha-da-xay.jpg', 1
    UNION ALL SELECT 4, 'Bánh tiramisu', 'Bánh mềm vị cà phê và cacao',                       42000, '/img/tiramisu.jpg', 1
    UNION ALL SELECT 4, 'Bánh croissant','Bánh sừng bò bơ Pháp nướng giòn',                   30000, '/img/croissant.jpg', 1
) WHERE NOT EXISTS (SELECT 1 FROM products)
  AND (SELECT COUNT(*) FROM categories WHERE id IN (1, 2, 3, 4)) = 4;  -- chỉ thêm khi còn đủ 4 danh mục mẫu

-- ---------- Ảnh món cho CSDL đã tạo từ bản cũ (trước đây nhiều món chưa có ảnh / dùng chung ảnh) ----------
-- Chỉ điền khi món còn TRỐNG ảnh hoặc đang dùng ảnh mặc định cũ -> không ghi đè ảnh chủ quán đã tự đổi.
UPDATE products SET image_url = '/img/ca-phe-sua-da.jpg' WHERE name = 'Cà phê sữa đá' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/ca-phe-den-da.jpg' WHERE name = 'Cà phê đen đá' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/bac-xiu.jpg' WHERE name = 'Bạc xỉu' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/latte.jpg' WHERE name = 'Latte' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/cappuccino.jpg' WHERE name = 'Cappuccino' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/tra-dao-cam-sa.jpg' WHERE name = 'Trà đào cam sả' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/tra-sua-tran-chau.jpg' WHERE name = 'Trà sữa trân châu' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/tra-vai.jpg' WHERE name = 'Trà vải' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/cookie-da-xay.jpg' WHERE name = 'Cookie đá xay' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/matcha-da-xay.jpg' WHERE name = 'Matcha đá xay' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/tiramisu.jpg' WHERE name = 'Bánh tiramisu' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));
UPDATE products SET image_url = '/img/croissant.jpg' WHERE name = 'Bánh croissant' AND (image_url IS NULL OR image_url IN ('/img/ly-va-hat.jpg', '/img/hat-ca-phe.jpg', '/img/latte.jpg', '/img/pha-che.jpg'));

-- ---------- Bàn ----------
INSERT INTO dining_tables (name, area, seats)
SELECT * FROM (
    SELECT 'Bàn 01', 'Trong nhà', 2
    UNION ALL SELECT 'Bàn 02', 'Trong nhà', 4
    UNION ALL SELECT 'Bàn 03', 'Trong nhà', 4
    UNION ALL SELECT 'Bàn 04', 'Sân vườn', 6
    UNION ALL SELECT 'Bàn 05', 'Sân vườn', 4
    UNION ALL SELECT 'Bàn 06', 'Ban công', 2
) WHERE NOT EXISTS (SELECT 1 FROM dining_tables);

-- ---------- Cấu hình mặc định ----------
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('shop.name', 'AICF Coffee');
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('shop.address', '123 Đường Cà Phê, Quận 1, TP.HCM');
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('shop.hours', '7:00 - 22:00 hằng ngày');

-- ---------- Nguyên liệu (tồn kho ban đầu, mức báo "sắp hết") ----------
INSERT INTO ingredients (name, unit, stock, min_stock)
SELECT * FROM (
    SELECT 'Cà phê bột', 'g', 3000, 800
    UNION ALL SELECT 'Sữa đặc', 'ml', 3000, 800
    UNION ALL SELECT 'Sữa tươi', 'ml', 8000, 2000
    UNION ALL SELECT 'Đường', 'g', 5000, 1000
    UNION ALL SELECT 'Trà đen', 'g', 600, 150
    UNION ALL SELECT 'Trà xanh nhài', 'g', 500, 120
    UNION ALL SELECT 'Đào ngâm', 'miếng', 80, 24
    UNION ALL SELECT 'Cam tươi', 'quả', 20, 6
    UNION ALL SELECT 'Vải ngâm', 'quả', 120, 40
    UNION ALL SELECT 'Bột kem béo', 'g', 1500, 400
    UNION ALL SELECT 'Trân châu đường đen', 'g', 2500, 600
    UNION ALL SELECT 'Bánh quy Oreo', 'cái', 40, 12
    UNION ALL SELECT 'Kem tươi', 'ml', 2000, 500
    UNION ALL SELECT 'Bột matcha', 'g', 300, 80
    UNION ALL SELECT 'Bánh tiramisu', 'cái', 12, 4
    UNION ALL SELECT 'Bánh croissant', 'cái', 15, 5
) WHERE NOT EXISTS (SELECT 1 FROM ingredients);

-- ---------- Công thức: 1 phần món dùng bao nhiêu nguyên liệu (ghép theo TÊN món / nguyên liệu) ----------
WITH r (product, ingredient, qty) AS (VALUES
    ('Cà phê sữa đá', 'Cà phê bột', 25), ('Cà phê sữa đá', 'Sữa đặc', 30),
    ('Cà phê đen đá', 'Cà phê bột', 25), ('Cà phê đen đá', 'Đường', 15),
    ('Bạc xỉu', 'Cà phê bột', 15), ('Bạc xỉu', 'Sữa đặc', 30), ('Bạc xỉu', 'Sữa tươi', 60),
    ('Latte', 'Cà phê bột', 18), ('Latte', 'Sữa tươi', 180),
    ('Cappuccino', 'Cà phê bột', 18), ('Cappuccino', 'Sữa tươi', 120),
    ('Trà đào cam sả', 'Trà đen', 8), ('Trà đào cam sả', 'Đào ngâm', 3), ('Trà đào cam sả', 'Cam tươi', 0.5), ('Trà đào cam sả', 'Đường', 20),
    ('Trà sữa trân châu', 'Trà đen', 8), ('Trà sữa trân châu', 'Bột kem béo', 30), ('Trà sữa trân châu', 'Trân châu đường đen', 50), ('Trà sữa trân châu', 'Đường', 20),
    ('Trà vải', 'Trà xanh nhài', 8), ('Trà vải', 'Vải ngâm', 4), ('Trà vải', 'Đường', 20),
    ('Cookie đá xay', 'Bánh quy Oreo', 2), ('Cookie đá xay', 'Sữa tươi', 100), ('Cookie đá xay', 'Kem tươi', 40), ('Cookie đá xay', 'Đường', 15),
    ('Matcha đá xay', 'Bột matcha', 10), ('Matcha đá xay', 'Sữa tươi', 120), ('Matcha đá xay', 'Kem tươi', 40), ('Matcha đá xay', 'Đường', 15),
    ('Bánh tiramisu', 'Bánh tiramisu', 1),
    ('Bánh croissant', 'Bánh croissant', 1))
INSERT INTO recipe_items (product_id, ingredient_id, quantity)
SELECT p.id, i.id, r.qty FROM r
JOIN products p ON p.name = r.product
JOIN ingredients i ON i.name = r.ingredient
WHERE NOT EXISTS (SELECT 1 FROM recipe_items);

-- ---------- Tùy chọn món mẫu: size, topping (bảng tạo ở V3) - CHỈ TẠO 1 LẦN ----------
-- Đánh dấu 'seed.product_options' trong app_settings: chủ quán xóa hết tùy chọn mẫu thì lần khởi động sau KHÔNG tạo lại.
-- Ghép danh mục / nguyên liệu theo TÊN; nguyên liệu không còn thì tùy chọn vẫn tạo nhưng không trừ kho.
WITH o (category, grp, name, price, single, ingredient, qty, sort) AS (VALUES
    ('Cà phê',        'Thêm',    'Thêm shot cà phê',    10000, 0, 'Cà phê bột',          20, 1),
    ('Cà phê',        'Thêm',    'Thêm sữa đặc',         5000, 0, 'Sữa đặc',             20, 2),
    ('Trà & Trà sữa', 'Size',    'Size M',                  0, 1, NULL,                NULL, 1),
    ('Trà & Trà sữa', 'Size',    'Size L',               8000, 1, NULL,                NULL, 2),
    ('Trà & Trà sữa', 'Topping', 'Trân châu đường đen',  8000, 0, 'Trân châu đường đen', 30, 1),
    ('Trà & Trà sữa', 'Topping', 'Kem tươi',            10000, 0, 'Kem tươi',            30, 2),
    ('Đá xay',        'Topping', 'Kem tươi',            10000, 0, 'Kem tươi',            30, 1),
    ('Đá xay',        'Topping', 'Bánh Oreo',            8000, 0, 'Bánh quy Oreo',        1, 2))
INSERT INTO product_options (group_name, name, price, single_choice, category_id, ingredient_id, ingredient_qty, sort_order)
SELECT o.grp, o.name, o.price, o.single, c.id, i.id, CASE WHEN i.id IS NULL THEN NULL ELSE o.qty END, o.sort FROM o
JOIN categories c ON c.name = o.category
LEFT JOIN ingredients i ON i.name = o.ingredient
WHERE NOT EXISTS (SELECT 1 FROM app_settings WHERE setting_key = 'seed.product_options');

INSERT INTO app_settings (setting_key, setting_value)
SELECT 'seed.product_options', '1'
WHERE NOT EXISTS (SELECT 1 FROM app_settings WHERE setting_key = 'seed.product_options');
