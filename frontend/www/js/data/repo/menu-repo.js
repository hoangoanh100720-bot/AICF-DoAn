import { api } from '../api.js';
import { localDb } from '../local-db.js';

export function createCrudRepository(resource) {
  const base = '/api/' + resource;
  return {
    list: (filters) => api.get(base, filters),
    get: (id) => api.get(`${base}/${id}`),
    create: (data) => api.post(base, data),
    update: (id, data) => api.put(`${base}/${id}`, data),
    remove: (id) => api.delete(`${base}/${id}`),
  };
}

export const categoryRepo = createCrudRepository('categories');
export const tableRepo = createCrudRepository('tables');

export const optionRepo = createCrudRepository('product-options');

const OPTIONS_CACHE_KEY = 'cache.options';

const productCrud = createCrudRepository('products');
export const productRepo = {
  ...productCrud,
  async menu() {
    try {
      const [items, options] = await Promise.all([productCrud.list(), optionRepo.list()]);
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
