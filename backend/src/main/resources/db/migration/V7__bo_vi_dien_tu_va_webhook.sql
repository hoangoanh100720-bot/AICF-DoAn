-- =============================================================================
-- V7: GỌN LẠI THANH TOÁN
--   - Bỏ cách trả "Ví điện tử" (E_WALLET): MoMo / ZaloPay quét được thẳng mã VietQR nên khách trả bằng ví
--     cũng là Chuyển khoản, SePay tự xác nhận. Bill cũ ghi E_WALLET -> đổi thành BANK_TRANSFER.
--     (Ràng buộc CHECK ở V1 vẫn liệt kê E_WALLET: SQLite không sửa được CHECK nếu không dựng lại bảng; để nguyên vô hại.)
--   - Bỏ webhook SePay: máy chủ chỉ hỏi SePay bằng API Token -> xóa khóa webhook đã lưu.
-- =============================================================================
UPDATE orders SET payment_method = 'BANK_TRANSFER' WHERE payment_method = 'E_WALLET';
DELETE FROM app_settings WHERE setting_key = 'sepay.webhook_key';
