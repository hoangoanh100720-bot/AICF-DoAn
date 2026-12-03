/**
 * REPOSITORY - lớp duy nhất biết đường dẫn REST API của backend.
 * Màn hình gọi productRepo.list() thay vì tự viết fetch('/api/products') -> đổi API chỉ sửa 1 chỗ.
 *
 * createCrudRepository() là hàm TÁI SỬ DỤNG (tương ứng CrudController ở backend):
 * mọi tài nguyên CRUD chuẩn (danh mục, món, bàn, nguyên liệu) dùng chung 5 hàm list / get / create / update / remove.
 */
import { PLATFORM } from '../config.js';
import { api } from './api.js';
import { localDb } from './local-db.js';

/**
 * @param {string} resource  tên tài nguyên trên URL, vd 'categories' -> /api/categories
 */
export function createCrudRepository(resource) {
  const base = '/api/' + resource;
  return {
    list: (filters) => api.get(base, filters),          // GET    /api/{resource}?...
    get: (id) => api.get(`${base}/${id}`),              // GET    /api/{resource}/{id}
    create: (data) => api.post(base, data),             // POST   /api/{resource}
    update: (id, data) => api.put(`${base}/${id}`, data), // PUT  /api/{resource}/{id}
    remove: (id) => api.delete(`${base}/${id}`),        // DELETE /api/{resource}/{id}
  };
}

export const categoryRepo = createCrudRepository('categories');
export const tableRepo = createCrudRepository('tables');

/** Tùy chọn món có giá (size, topping): 5 hàm CRUD dùng chung; danh sách kèm soldOut (đang hết). */
export const optionRepo = createCrudRepository('product-options');

const OPTIONS_CACHE_KEY = 'cache.options';

/** Món: thêm khả năng xem thực đơn khi mất mạng (lưu bản sao vào LocalDb / SQLite). */
const productCrud = createCrudRepository('products');
export const productRepo = {
  ...productCrud,
  /**
   * Lấy thực đơn + size / topping: có mạng thì lấy từ máy chủ và lưu bản sao; mất mạng thì trả bản sao.
   * @returns {Promise<{items: object[], options: object[], offline: boolean}>}
   */
  async menu() {
    try {
      const [items, options] = await Promise.all([productCrud.list(), optionRepo.list()]);   // GET /api/products, /api/product-options
      localDb.cacheProducts(items).catch(() => { /* lưu thất bại không ảnh hưởng hiển thị */ });
      localDb.kvSet(OPTIONS_CACHE_KEY, options).catch(() => { /* như trên */ });
      return { items, options, offline: false };
    } catch (e) {
      if (e.status !== 0) throw e;
      const cached = await localDb.cachedProducts();
      if (!cached.length) throw e;
      return { items: cached, options: (await localDb.kvGet(OPTIONS_CACHE_KEY)) || [], offline: true };
    }
  },
};

export const authRepo = {
  login: (username, password) => api.post('/api/auth/login', { username, password }),
  firebase: (idToken) => api.post('/api/auth/firebase', { idToken }),
  register: (idToken, fullName, phone) => api.post('/api/auth/register', { idToken, fullName, phone }),
};

export const userRepo = {
  me: () => api.get('/api/users/me'),
  updateMe: (data) => api.put('/api/users/me', data),
  changePassword: (currentPassword, newPassword) => api.put('/api/users/me/password', { currentPassword, newPassword }),
  list: () => api.get('/api/users'),                         // chủ quán / quản lý
  create: (data) => api.post('/api/users', data),
  adminUpdate: (id, data) => api.put(`/api/users/${id}`, data), // { fullName, phone, role, active, newPassword }
};

export const orderRepo = {
  create: (data) => api.post('/api/orders', data),                       // mở bill mới { orderType, tableId, items, requestId }
  active: () => api.get('/api/orders/active'),                           // bill đang mở
  ofDay: (date) => api.get('/api/orders', { date }),                     // lịch sử 1 ngày
  get: (id) => api.get(`/api/orders/${id}`),
  // gọi thêm món; requestId = mã chống gửi trùng của phiếu (data/cart.js)
  addItems: (id, items, requestId) => api.post(`/api/orders/${id}/items`, { items, requestId }),
  removeItem: (id, itemId) => api.delete(`/api/orders/${id}/items/${itemId}`),
  // hủy đơn (status = CANCELLED) bắt buộc cancelReason
  setStatus: (id, status, cancelReason) => api.patch(`/api/orders/${id}/status`, { status, cancelReason }),
  // expectedTotal = tổng tiền đang hiện trên màn Thu tiền; bill vừa đổi thì máy chủ trả 409
  pay: (id, paymentMethod, amountReceived, expectedTotal) =>
    api.post(`/api/orders/${id}/pay`, { paymentMethod, amountReceived, expectedTotal }),
  vietQr: (id) => api.get(`/api/orders/${id}/vietqr`),                  // mã VietQR đúng số tiền của bill
  sepayCheck: (id) => api.post(`/api/payments/sepay/check/${id}`),       // SePay: tiền chuyển khoản về chưa
};

export const chatRepo = {
  status: () => api.get('/api/chat/status'),
  history: (limit = 50) => api.get('/api/chat', { limit }),
  ask: (message) => api.post('/api/chat', { message }),
  clear: () => api.delete('/api/chat'),
};

export const notificationRepo = {
  list: () => api.get('/api/notifications'),
  unreadCount: () => api.get('/api/notifications/unread-count'),
  read: (id) => api.post(`/api/notifications/${id}/read`),
  readAll: () => api.post('/api/notifications/read-all'),
  registerDevice: (token) => api.post('/api/devices', { token, platform: PLATFORM }),
  unregisterDevice: (token) => api.delete('/api/devices', { token }),
};

export const statsRepo = {
  dashboard: (date) => api.get('/api/stats/dashboard', { date }),
};

export const settingsRepo = {
  health: () => api.get('/api/health'),
  shop: () => api.get('/api/shop'),
  updateShop: (data) => api.put('/api/settings/shop', data),
  ai: () => api.get('/api/settings/ai'),
  updateAi: (data) => api.put('/api/settings/ai', data),
  bank: () => api.get('/api/settings/bank'),                 // tài khoản nhận tiền (VietQR)
  updateBank: (data) => api.put('/api/settings/bank', data),
  sepay: () => api.get('/api/settings/sepay'),               // SePay: tự xác nhận khi tiền về
  updateSepay: (data) => api.put('/api/settings/sepay', data),
};

/** Kho nguyên liệu: 5 hàm CRUD dùng chung + nhập hàng, kiểm kho, lịch sử, gợi ý nhập. */
export const ingredientRepo = {
  ...createCrudRepository('ingredients'),
  importStock: (id, quantity, note) => api.post(`/api/ingredients/${id}/import`, { quantity, note }),
  adjust: (id, actualStock, note) => api.post(`/api/ingredients/${id}/adjust`, { actualStock, note }),
  movements: (ingredientId, limit = 100) => api.get('/api/ingredients/movements', { ingredientId, limit }),
  forecast: () => api.get('/api/ingredients/forecast'),
};

/** Công thức món: 1 phần dùng bao nhiêu nguyên liệu (kho tự trừ khi quầy bấm Xong). */
export const recipeRepo = {
  get: (productId) => api.get(`/api/products/${productId}/recipe`),
  set: (productId, lines) => api.put(`/api/products/${productId}/recipe`, { lines }),
};
