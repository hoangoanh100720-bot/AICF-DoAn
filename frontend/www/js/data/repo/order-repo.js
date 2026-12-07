import { api } from '../api.js';

export const orderRepo = {
  create: (data) => api.post('/api/orders', data),
  active: () => api.get('/api/orders/active'),
  ofDay: (date) => api.get('/api/orders', { date }),
  get: (id) => api.get(`/api/orders/${id}`),
  addItems: (id, items, requestId) => api.post(`/api/orders/${id}/items`, { items, requestId }),
  removeItem: (id, itemId) => api.delete(`/api/orders/${id}/items/${itemId}`),
  setStatus: (id, status, cancelReason) => api.patch(`/api/orders/${id}/status`, { status, cancelReason }),
  pay: (id, paymentMethod, amountReceived, expectedTotal) =>
    api.post(`/api/orders/${id}/pay`, { paymentMethod, amountReceived, expectedTotal }),
  vietQr: (id) => api.get(`/api/orders/${id}/vietqr`),
  sepayCheck: (id) => api.post(`/api/payments/sepay/check/${id}`),
};

export const paymentSettingsRepo = {
  bank: () => api.get('/api/settings/bank'),
  updateBank: (data) => api.put('/api/settings/bank', data),
  sepay: () => api.get('/api/settings/sepay'),
  updateSepay: (data) => api.put('/api/settings/sepay', data),
};
