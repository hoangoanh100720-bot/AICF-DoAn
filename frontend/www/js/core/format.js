const moneyFmt = new Intl.NumberFormat('vi-VN');

export const money = (v) => moneyFmt.format(Math.round(Number(v) || 0)) + 'đ';

export function shortMoney(v) {
  const a = Math.abs(v);
  const trim = (x) => String(Math.round(x * 10) / 10).replace('.', ',');
  return a >= 1e6 ? trim(v / 1e6) + 'tr' : a >= 1e3 ? trim(v / 1e3) + 'k' : String(v);
}

export function parseMoney(text) {
  let s = String(text ?? '').trim().toLowerCase().replace(/\s+/g, '').replace(/(đồng|đ|vnd|₫)$/, '');
  if (!s) return 0;
  let mult = 1;
  if (s.endsWith('tr')) { mult = 1e6; s = s.slice(0, -2); } else if (s.endsWith('k')) { mult = 1e3; s = s.slice(0, -1); }
  if (!/^\d[\d.,]*$/.test(s)) return -1;
  s = mult > 1 ? s.replace(',', '.') : s.replace(/[.,]/g, '');
  const v = Number(s) * mult;
  return Number.isFinite(v) ? Math.round(v) : -1;
}

export const hm = (iso) => (/T(\d{2}:\d{2})/.exec(iso || '') || [])[1] || '';

export function dateTime(iso) {
  if (!iso) return '';
  const day = iso.slice(0, 10);
  return day === todayIso() ? hm(iso) : hm(iso) + ' ' + day.slice(8, 10) + '/' + day.slice(5, 7);
}

export function todayIso() {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
}

export function minutesSince(iso) {
  const t = Date.parse(iso || '');
  return Number.isFinite(t) ? Math.max(0, Math.floor((Date.now() - t) / 60000)) : -1;
}

export const duration = (m) => (m < 60 ? m + ' phút' : Math.floor(m / 60) + 'g' + String(m % 60).padStart(2, '0'));

export const STATUS = {
  NEW: ['Chờ pha', 'bad'],
  PREPARING: ['Đang pha', 'warn'],
  READY: ['Xong · chờ mang ra', 'info'],
  SERVED: ['Đã phục vụ', 'ok'],
  COMPLETED: ['Hoàn tất', 'ok'],
  CANCELLED: ['Đã hủy', ''],
};

export const ITEM_STAGE = {
  PENDING: ['Chờ pha', 'bad'],
  READY: ['Xong · chờ mang ra', 'info'],
  SERVED: ['Đã mang ra', 'ok'],
};

export const CANCEL_REASONS = ['Khách đổi ý', 'Gọi nhầm món', 'Hết nguyên liệu', 'Khách chờ lâu', 'Khách bỏ về'];

export const NEXT_STEP = {
  NEW: { status: 'PREPARING', label: 'Bắt đầu pha', kind: 'primary' },
  PREPARING: { status: 'READY', label: 'Xong', kind: 'ok' },
  READY: { status: 'SERVED', label: 'Đã mang ra', kind: 'ok' },
};

export const PAYMENT_LABEL = { CASH: 'Tiền mặt', BANK_TRANSFER: 'Chuyển khoản' };
export const ROLE_LABEL = {
  ADMIN: 'Chủ quán', MANAGER: 'Quản lý', CASHIER: 'Thu ngân',
  BARISTA: 'Pha chế', WAITER: 'Phục vụ', DELIVERY: 'Giao hàng',
};
export const STAFF_ROLES = ['CASHIER', 'BARISTA', 'WAITER', 'DELIVERY'];

// Chỉ để ẩn / hiện nút trên app; máy chủ luôn kiểm tra lại quyền (403).
export const can = (user, ...perms) => !!user && (user.role === 'ADMIN' || perms.some((p) => user.permissions?.includes(p)));

export const initials = (name) => String(name || '?').trim().split(/\s+/).slice(-2).map((w) => w[0]).join('').toUpperCase();
