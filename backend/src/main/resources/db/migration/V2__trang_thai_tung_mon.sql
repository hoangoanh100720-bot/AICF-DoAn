-- =============================================================================
-- BƯỚC 2 (V2): TRẠNG THÁI TỪNG MÓN + MÃ CHỐNG GỬI TRÙNG
-- -----------------------------------------------------------------------------
-- Vì sao cần:
--   Trước đây chỉ CẢ BILL có trạng thái. Khách gọi thêm món thì cả bill quay về "Chờ pha", nên
--   quầy pha chế thấy lại cả những ly đã mang ra (dễ pha lại), nhân viên bớt / hủy được cả món đã pha.
--   Nay MỖI MÓN tự nhớ đã pha xong chưa và đã mang ra chưa:
--     made_at  = NULL                    -> chưa pha xong (quầy cần làm)
--     made_at  có, served_at = NULL      -> đã xong, chờ mang ra
--     served_at có                       -> đã mang ra cho khách
--   request_id: mã ngẫu nhiên app gửi kèm khi mở bill / gọi thêm. Mạng chậm, app báo lỗi nhưng máy chủ
--   thật ra đã lưu; nhân viên bấm gửi lại CÙNG MÃ thì máy chủ trả kết quả lần trước, không thêm món lần 2.
--
-- Cách viết 1 bước nâng cấp: chỉ THÊM (ALTER TABLE ... ADD COLUMN), không xóa / đổi tên cột đang dùng.
-- SQLite không thêm được cột có UNIQUE bằng ALTER TABLE, nên tạo chỉ mục UNIQUE riêng.
-- =============================================================================

ALTER TABLE order_items ADD COLUMN made_at    TEXT;   -- lúc quầy bấm "Xong" cho món này
ALTER TABLE order_items ADD COLUMN served_at  TEXT;   -- lúc bấm "Đã mang ra" cho món này
ALTER TABLE order_items ADD COLUMN request_id TEXT;   -- mã chống trùng của lần gọi món đã thêm dòng này
ALTER TABLE orders      ADD COLUMN request_id TEXT;   -- mã chống trùng của lần mở bill

-- Mỗi mã chỉ mở được 1 bill. SQLite coi các giá trị NULL là khác nhau nên bill cũ (không có mã) vẫn hợp lệ.
CREATE UNIQUE INDEX IF NOT EXISTS ux_orders_request ON orders (request_id);
CREATE INDEX IF NOT EXISTS idx_order_items_request ON order_items (order_id, request_id);

-- Dữ liệu có từ trước: suy ra trạng thái từng món theo trạng thái bill lúc nâng cấp
UPDATE order_items
   SET made_at = (SELECT o.updated_at FROM orders o WHERE o.id = order_items.order_id)
 WHERE order_id IN (SELECT id FROM orders WHERE status IN ('READY', 'SERVED', 'COMPLETED'));
UPDATE order_items
   SET served_at = made_at
 WHERE order_id IN (SELECT id FROM orders WHERE status IN ('SERVED', 'COMPLETED'));
