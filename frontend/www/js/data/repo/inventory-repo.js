/** REPOSITORY KHỐI 6 - KHO & CÔNG THỨC (TV5). */
import { api } from '../api.js';
import { createCrudRepository } from './menu-repo.js';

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
