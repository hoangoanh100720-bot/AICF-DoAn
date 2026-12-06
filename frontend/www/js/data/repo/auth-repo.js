/** REPOSITORY KHỐI 1 + 2 - ĐĂNG NHẬP, TÀI KHOẢN, PHÂN QUYỀN (TV1). */
import { api } from '../api.js';

export const authRepo = {
  login: (username, password) => api.post('/api/auth/login', { username, password }),
  firebase: (idToken) => api.post('/api/auth/firebase', { idToken }),
  register: (idToken, fullName, phone) => api.post('/api/auth/register', { idToken, fullName, phone }),
};

export const userRepo = {
  me: () => api.get('/api/users/me'),                        // hồ sơ + permissions (quyền theo vai trò)
  updateMe: (data) => api.put('/api/users/me', data),
  changePassword: (currentPassword, newPassword) => api.put('/api/users/me/password', { currentPassword, newPassword }),
  list: () => api.get('/api/users'),                         // quyền USER_MANAGE
  create: (data) => api.post('/api/users', data),
  adminUpdate: (id, data) => api.put(`/api/users/${id}`, data), // { fullName, phone, role, active, newPassword }
};

/** Phân quyền (chỉ chủ quán): bảng tick 14 quyền x 6 vai trò. */
export const permissionRepo = {
  matrix: () => api.get('/api/permissions'),                           // { perms: [...], roles: [...] }
  update: (role, perms) => api.put(`/api/permissions/${role}`, { perms }), // ghi lại toàn bộ quyền của 1 vai trò
  reset: () => api.post('/api/permissions/reset'),                     // khôi phục mặc định
};
