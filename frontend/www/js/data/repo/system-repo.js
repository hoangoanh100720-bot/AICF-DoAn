/** REPOSITORY KHỐI 7 - THÔNG BÁO, THÔNG TIN QUÁN (TV4). */
import { PLATFORM } from '../../config.js';
import { api } from '../api.js';

export const notificationRepo = {
  list: () => api.get('/api/notifications'),
  unreadCount: () => api.get('/api/notifications/unread-count'),
  read: (id) => api.post(`/api/notifications/${id}/read`),
  readAll: () => api.post('/api/notifications/read-all'),
  registerDevice: (token) => api.post('/api/devices', { token, platform: PLATFORM }),
  unregisterDevice: (token) => api.delete('/api/devices', { token }),
};

/** Máy chủ + thông tin quán (ghép vào settingsRepo ở repositories.js). */
export const shopSettingsRepo = {
  health: () => api.get('/api/health'),
  shop: () => api.get('/api/shop'),
  updateShop: (data) => api.put('/api/settings/shop', data),
};
