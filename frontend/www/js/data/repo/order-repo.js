/** REPOSITORY KHỐI 4 + 5 - GỌI MÓN, PHA CHẾ, THANH TOÁN (TV3). */
import { api } from '../api.js';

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
  // expectedTotal = tổng tiền đang hiện trên màn Thu tiền; bill vừa đổi thì máy chủ trả 409.
  // Tiền mặt khi chưa mở ca (khối Ca & két) -> 409 "Chưa mở ca"
  pay: (id, paymentMethod, amountReceived, expectedTotal) =>
    api.post(`/api/orders/${id}/pay`, { paymentMethod, amountReceived, expectedTotal }),
  vietQr: (id) => api.get(`/api/orders/${id}/vietqr`),                  // mã VietQR đúng số tiền của bill
  sepayCheck: (id) => api.post(`/api/payments/sepay/check/${id}`),       // SePay: tiền chuyển khoản về chưa
};

/** Cài đặt nhận tiền chuyển khoản (ghép vào settingsRepo ở repositories.js). */
export const paymentSettingsRepo = {
  bank: () => api.get('/api/settings/bank'),                 // tài khoản nhận tiền (VietQR)
  updateBank: (data) => api.put('/api/settings/bank', data),
  sepay: () => api.get('/api/settings/sepay'),               // SePay: tự xác nhận khi tiền về
  updateSepay: (data) => api.put('/api/settings/sepay', data),
};
