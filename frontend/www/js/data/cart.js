/**
 * MÓN ĐANG CHỌN (phiếu gọi món nháp) - lưu trong LocalDb (SQLite trên Android / localStorage trên PWA).
 * Nhân viên đang chọn món cho Bàn 03 mà app bị tắt / mất mạng / có khách gọi giữa chừng thì lần mở lại
 * vẫn còn nguyên các món đã chọn. Mỗi lúc chỉ có 1 phiếu nháp, gắn với 1 "đích" (bàn / bill / mang đi).
 * Giá trên phiếu chỉ để xem tạm; giá thật do máy chủ tính khi gửi đơn.
 *
 * MÃ CHỐNG GỬI TRÙNG (requestId): mỗi phiếu có 1 mã ngẫu nhiên, gửi kèm khi "Gửi pha chế" / "Thêm vào bill".
 * Mạng chậm: app báo lỗi nhưng máy chủ thật ra đã lưu; nhân viên bấm gửi lại thì CÙNG MÃ được gửi,
 * máy chủ nhận ra và không thêm món lần 2. Mã lưu cùng phiếu nên tắt app mở lại vẫn giữ.
 * Sửa phiếu (thêm / bớt / ghi chú) = phiếu khác -> mã mới.
 */
import { localDb } from './local-db.js';

const TARGET_KEY = 'draft.target';
const REQUEST_KEY = 'draft.requestId';

/** Mã ngẫu nhiên. crypto.randomUUID chỉ có trên trang https / localhost; mở PWA qua http://192.168... thì tự ghép từ getRandomValues. */
const newRequestId = () => (crypto.randomUUID ? crypto.randomUUID()
  : [...crypto.getRandomValues(new Uint8Array(16))].map((b) => b.toString(16).padStart(2, '0')).join(''));

/** Phiếu vừa bị sửa: bỏ mã cũ, lần gửi tới dùng mã mới. */
const changed = () => localDb.kvRemove(REQUEST_KEY);

export const cart = {
  items: () => localDb.cartList(),

  /** Đích của phiếu nháp hiện tại, vd "table:3", "order:12", "takeaway". */
  target: () => localDb.kvGet(TARGET_KEY),

  /** Mã chống gửi trùng của phiếu hiện tại (chưa có thì tạo và lưu lại). */
  async requestId() {
    let id = await localDb.kvGet(REQUEST_KEY);
    if (!id) {
      id = newRequestId();
      await localDb.kvSet(REQUEST_KEY, id);
    }
    return id;
  },

  /** Bắt đầu chọn món cho 1 đích; phiếu nháp của đích khác bị bỏ. Trả về các món còn lại (nếu cùng đích). */
  async begin(target) {
    if ((await localDb.kvGet(TARGET_KEY)) !== target) {
      await localDb.cartClear();
      await changed();
      await localDb.kvSet(TARGET_KEY, target);
    }
    return localDb.cartList();
  },

  /**
   * Thêm 1 phần (cùng món + cùng tùy chọn đã có thì cộng số lượng, tối đa 99).
   * @param {object} product
   * @param {{ids: number[], text: string, price: number}|null} [chosen]  size / topping đã chọn (null = không có)
   */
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

  /** Đặt lại số lượng của 1 dòng (theo khóa dòng); về 0 thì bỏ khỏi phiếu. */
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

  /** Gửi thành công: bỏ phiếu và mã của phiếu. */
  async clear() {
    await localDb.cartClear();
    await localDb.kvRemove(TARGET_KEY);
    await changed();
  },

  /** Thành tiền tạm của 1 dòng = (giá món + giá tùy chọn) x số lượng. */
  lineTotal: (i) => (i.price + (i.optionsPrice || 0)) * i.quantity,

  /** Tạm tính và tổng số phần. */
  totals: (items) => ({
    count: items.reduce((n, i) => n + i.quantity, 0),
    sum: items.reduce((s, i) => s + cart.lineTotal(i), 0),
  }),

  /** Tổng số phần của 1 món trên phiếu (cộng mọi dòng: Size M + Size L...) - số ×N trên ảnh món. */
  countOf: (items, productId) => items.filter((i) => i.productId === productId).reduce((n, i) => n + i.quantity, 0),

  /** Đổi sang dữ liệu gửi API: [{ productId, quantity, note, optionIds }]. Giá do máy chủ tính lại. */
  toRequest: (items) => items.map((i) => ({ productId: i.productId, quantity: i.quantity, note: i.note || null, optionIds: i.optionIds || [] })),
};

/** Khóa 1 dòng phiếu: cùng món + cùng bộ tùy chọn thì cộng dồn; "7|4,5" = món 7 với tùy chọn 4 và 5. */
export const lineKey = (productId, optionIds = []) => productId + '|' + [...optionIds].sort((a, b) => a - b).join(',');
