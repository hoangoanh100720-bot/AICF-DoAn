import { localDb } from './local-db.js';

const TARGET_KEY = 'draft.target';
const REQUEST_KEY = 'draft.requestId';

/** Mã ngẫu nhiên. crypto.randomUUID chỉ có trên trang https / localhost; mở PWA qua http://192.168... thì tự ghép từ getRandomValues. */
const newRequestId = () => (crypto.randomUUID ? crypto.randomUUID()
  : [...crypto.getRandomValues(new Uint8Array(16))].map((b) => b.toString(16).padStart(2, '0')).join(''));

const changed = () => localDb.kvRemove(REQUEST_KEY);

export const cart = {
  items: () => localDb.cartList(),

  target: () => localDb.kvGet(TARGET_KEY),

  async requestId() {
    let id = await localDb.kvGet(REQUEST_KEY);
    if (!id) {
      id = newRequestId();
      await localDb.kvSet(REQUEST_KEY, id);
    }
    return id;
  },

  async begin(target) {
    if ((await localDb.kvGet(TARGET_KEY)) !== target) {
      await localDb.cartClear();
      await changed();
      await localDb.kvSet(TARGET_KEY, target);
    }
    return localDb.cartList();
  },

  async add(product, chosen = null) {
    await changed();
    const optionIds = chosen?.ids || [];
    const key = lineKey(product.id, optionIds);
    const existing = (await localDb.cartList()).find((i) => i.key === key);
    await localDb.cartPut({
      key,
      productId: product.id,
      name: product.name,
      price: product.price,
      imageUrl: product.imageUrl,
      quantity: Math.min(99, (existing?.quantity || 0) + 1),
      note: existing?.note ?? null,
      optionIds,
      optionsText: chosen?.text || null,
      optionsPrice: chosen?.price || 0,
    });
    return localDb.cartList();
  },

  async setQuantity(key, quantity) {
    const item = (await localDb.cartList()).find((i) => i.key === key);
    if (item) {
      await changed();
      if (quantity <= 0) await localDb.cartRemove(key);
      else await localDb.cartPut({ ...item, quantity: Math.min(99, quantity) });
    }
    return localDb.cartList();
  },

  async setNote(key, note) {
    const item = (await localDb.cartList()).find((i) => i.key === key);
    if (item && (item.note || null) !== (note || null)) {
      await changed();
      await localDb.cartPut({ ...item, note: note || null });
    }
  },

  async clear() {
    await localDb.cartClear();
    await localDb.kvRemove(TARGET_KEY);
    await changed();
  },

  lineTotal: (i) => (i.price + (i.optionsPrice || 0)) * i.quantity,

  totals: (items) => ({
    count: items.reduce((n, i) => n + i.quantity, 0),
    sum: items.reduce((s, i) => s + cart.lineTotal(i), 0),
  }),

  countOf: (items, productId) => items.filter((i) => i.productId === productId).reduce((n, i) => n + i.quantity, 0),

  toRequest: (items) => items.map((i) => ({ productId: i.productId, quantity: i.quantity, note: i.note || null, optionIds: i.optionIds || [] })),
};

export const lineKey = (productId, optionIds = []) => productId + '|' + [...optionIds].sort((a, b) => a - b).join(',');
