/**
 * REPOSITORY KHỐI 3 - THỰC ĐƠN & BÀN (TV2): hàm CRUD dùng chung + danh mục, bàn, size / topping, món.
 *
 * createCrudRepository() là hàm TÁI SỬ DỤNG (tương ứng CrudController ở backend):
 * mọi tài nguyên CRUD chuẩn (danh mục, món, bàn, nguyên liệu, tùy chọn món) dùng chung 5 hàm list / get / create / update / remove.
 */
import { api } from '../api.js';
import { localDb } from '../local-db.js';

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
