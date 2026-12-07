import { api } from '../api.js';

export const shiftRepo = {
  current: () => api.get('/api/shifts/current'),
  open: (openingCash, note) => api.post('/api/shifts/open', { openingCash, note }),
  addEntry: (type, amount, reason) => api.post('/api/shifts/current/entries', { type, amount, reason }),
  close: (countedCash, note) => api.post('/api/shifts/current/close', { countedCash, note }),
  history: (limit = 30) => api.get('/api/shifts', { limit }),
  get: (id) => api.get(`/api/shifts/${id}`),
};
