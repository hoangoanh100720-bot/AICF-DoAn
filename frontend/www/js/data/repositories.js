/**
 * REPOSITORY - lớp duy nhất biết đường dẫn REST API của backend.
 * Màn hình gọi productRepo.list() thay vì tự viết fetch('/api/products') -> đổi API chỉ sửa 1 chỗ.
 *
 * File này chỉ GOM LẠI (barrel): mỗi khối chức năng (Lego) có 1 file riêng trong data/repo/ do người làm khối đó viết.
 * Màn hình vẫn import từ '../data/repositories.js' như cũ.
 *   repo/auth-repo.js       Khối 1, 2  Đăng nhập, tài khoản, phân quyền     TV1
 *   repo/menu-repo.js       Khối 3     Thực đơn, bàn, size / topping (CRUD)  TV2
 *   repo/shift-repo.js      Khối 9     Ca làm & két                          TV2
 *   repo/order-repo.js      Khối 4, 5  Gọi món, pha chế, thanh toán          TV3
 *   repo/system-repo.js     Khối 7     Thông báo, thông tin quán             TV4
 *   repo/hr-repo.js         Khối 10    Chấm công, lịch ca, đơn từ            TV4
 *   repo/inventory-repo.js  Khối 6     Kho, công thức                        TV5
 *   repo/ai-repo.js         Khối 8     Chat AI, thống kê, báo cáo            TV5
 */
import { aiSettingsRepo } from './repo/ai-repo.js';
import { paymentSettingsRepo } from './repo/order-repo.js';
import { shopSettingsRepo } from './repo/system-repo.js';

export * from './repo/auth-repo.js';
export * from './repo/menu-repo.js';
export * from './repo/shift-repo.js';
export { orderRepo } from './repo/order-repo.js';
export { notificationRepo } from './repo/system-repo.js';
export * from './repo/hr-repo.js';
export * from './repo/inventory-repo.js';
export { chatRepo, statsRepo } from './repo/ai-repo.js';

/** Màn Cài đặt dùng 1 đối tượng: ghép phần cài đặt của 3 khối (quán - TV4, ngân hàng / SePay - TV3, AI - TV5). */
export const settingsRepo = { ...shopSettingsRepo, ...paymentSettingsRepo, ...aiSettingsRepo };
