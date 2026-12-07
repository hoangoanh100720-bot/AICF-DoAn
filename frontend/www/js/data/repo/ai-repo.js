import { api } from '../api.js';

export const chatRepo = {
  status: () => api.get('/api/chat/status'),
  history: (limit = 50) => api.get('/api/chat', { limit }),
  ask: (message) => api.post('/api/chat', { message }),
  clear: () => api.delete('/api/chat'),
};

export const statsRepo = {
  dashboard: (date) => api.get('/api/stats/dashboard', { date }),
  operations: () => api.get('/api/stats/operations'),
};

export const aiSettingsRepo = {
  ai: () => api.get('/api/settings/ai'),
  updateAi: (data) => api.put('/api/settings/ai', data),
};
