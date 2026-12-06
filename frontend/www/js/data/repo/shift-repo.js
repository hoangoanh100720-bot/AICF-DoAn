/** REPOSITORY KHỐI 9 - CA LÀM & KÉT (TV2). */
import { api } from '../api.js';

export const shiftRepo = {
  current: () => api.get('/api/shifts/current'),                           // ca đang mở; null = chưa mở ca (204)
  open: (openingCash, note) => api.post('/api/shifts/open', { openingCash, note }),
  addEntry: (type, amount, reason) => api.post('/api/shifts/current/entries', { type, amount, reason }), // IN / OUT
  close: (countedCash, note) => api.post('/api/shifts/current/close', { countedCash, note }),
  history: (limit = 30) => api.get('/api/shifts', { limit }),               // quyền SHIFT_MANAGE
  get: (id) => api.get(`/api/shifts/${id}`),
};
