import { api } from '../api.js';

export const authRepo = {
  login: (username, password) => api.post('/api/auth/login', { username, password }),
  firebase: (idToken) => api.post('/api/auth/firebase', { idToken }),
  register: (idToken, fullName, phone) => api.post('/api/auth/register', { idToken, fullName, phone }),
};

export const userRepo = {
  me: () => api.get('/api/users/me'),
  updateMe: (data) => api.put('/api/users/me', data),
  changePassword: (currentPassword, newPassword) => api.put('/api/users/me/password', { currentPassword, newPassword }),
  list: () => api.get('/api/users'),
  create: (data) => api.post('/api/users', data),
  adminUpdate: (id, data) => api.put(`/api/users/${id}`, data),
};

export const permissionRepo = {
  matrix: () => api.get('/api/permissions'),
  update: (role, perms) => api.put(`/api/permissions/${role}`, { perms }),
  reset: () => api.post('/api/permissions/reset'),
};
