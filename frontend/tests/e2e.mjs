// =============================================================================
// KIỂM THỬ ĐẦU-CUỐI (end-to-end) GIAO DIỆN APP bằng Chrome chạy ẩn (headless), điều khiển qua
// Chrome DevTools Protocol - không cần cài thêm thư viện, chỉ cần Node.js 22+ và Google Chrome.
//
// Kịch bản bán hàng 1 ca: thu ngân đăng nhập -> mở ca (Ca & két) -> chạm bàn trống, chọn món (phiếu nháp còn sau khi đóng)
// -> gửi pha chế -> màn Pha chế: Bắt đầu / Xong -> mang ra -> thu tiền mặt, tính tiền thối -> bàn trống lại
// -> gọi thêm sau khi đã mang ra (quầy chỉ thấy món mới, không bớt được món cũ) -> bill đổi lúc đang thu tiền
// -> đơn mang về rồi hủy (bắt buộc lý do) -> Trợ lý AI -> pha chế vào ca / nghỉ / ra ca (Chấm công), gửi đơn xin nghỉ
// -> quản lý xem Tổng quan (Vận hành hôm nay), duyệt đơn, xếp lịch ca, sửa thực đơn / bàn, tạo tài khoản nhân viên
// -> chủ quán mở Cài đặt, Phân quyền (tick quyền theo vai trò).
// Mỗi bước chụp ảnh màn hình vào thư mục kết quả để đưa vào báo cáo.
//
// Chạy (backend đang chạy với dữ liệu mẫu):
//   node tests/e2e.mjs [http://localhost:8090] [thu-muc-anh]
// =============================================================================
import { spawn, spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const BASE = process.argv[2] || 'http://localhost:8090';
const OUT = process.argv[3] || 'tests/ket-qua';
const CHROME = process.env.CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
mkdirSync(OUT, { recursive: true });

// ---------- Mở Chrome ẩn + kết nối DevTools ----------
const port = 9400 + Math.floor(Math.random() * 50);
const chrome = spawn(CHROME, ['--headless=new', `--remote-debugging-port=${port}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'aicf-chrome-'))}`,
  '--window-size=412,915', 'about:blank'], { stdio: 'ignore' });
process.on('exit', () => { if (process.platform === 'win32') spawnSync('taskkill', ['/pid', String(chrome.pid), '/T', '/F']); else chrome.kill(); });
await sleep(5000);
const page = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find((t) => t.type === 'page');
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((r) => ws.addEventListener('open', r));
let seq = 0;
const pending = new Map();
const jsErrors = [];
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data);
  if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); }
  if (m.method === 'Runtime.exceptionThrown') jsErrors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text);
});
const cdp = (method, params = {}) => new Promise((r) => { const id = ++seq; pending.set(id, r); ws.send(JSON.stringify({ id, method, params })); });
await cdp('Runtime.enable');
await cdp('Page.enable');
await cdp('Emulation.setDeviceMetricsOverride', { width: 412, height: 915, deviceScaleFactor: 1, mobile: true });

/** Chạy JS trong trang, trả kết quả. */
const ev = async (expr) => {
  const r = await cdp('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
  if (r.result?.exceptionDetails) throw new Error(r.result.exceptionDetails.exception?.description || r.result.exceptionDetails.text);
  return r.result?.result?.value;
};
let shotNo = 0;
const shot = async (name) => {
  const r = await cdp('Page.captureScreenshot', { format: 'png' });
  writeFileSync(join(OUT, `${String(++shotNo).padStart(2, '0')}-${name}.png`), Buffer.from(r.result.data, 'base64'));
};
const results = [];
const ok = (name, cond, detail = '') => results.push({ name, ok: !!cond, detail: String(detail ?? '') });
const go = async (hash, wait = 1500) => { await ev(`location.hash = ${JSON.stringify(hash)}; true`); await sleep(wait); };
const text = () => ev('document.body.innerText');
const count = (sel) => ev(`document.querySelectorAll(${JSON.stringify(sel)}).length`);
const click = (sel) => ev(`(() => { const b = document.querySelector(${JSON.stringify(sel)}); if (b) b.click(); return !!b; })()`);
/** Bấm phần tử khớp selector có chứa chữ t (lấy cái CUỐI CÙNG = hộp thoại trên cùng). */
const clickText = (sel, t) => ev(`(() => { const b = [...document.querySelectorAll(${JSON.stringify(sel)})].filter((x) => x.textContent.includes(${JSON.stringify(t)})).pop(); if (b) b.click(); return !!b; })()`);
const fill = (sel, v) => ev(`(() => { const i = [...document.querySelectorAll(${JSON.stringify(sel)})].pop(); i.value = ${JSON.stringify(v)}; i.dispatchEvent(new Event('input', {bubbles:true})); i.dispatchEvent(new Event('change', {bubbles:true})); return true; })()`);
const topSheet = () => ev(`[...document.querySelectorAll('.sheet')].pop()?.innerText || ''`);
const closeSheets = async () => { await ev(`[...document.querySelectorAll('.sheet .sheet-head .icon-btn')].reverse().forEach((b) => b.click()); true`); await sleep(600); };
const api = async (path, method = 'GET', body, token) => {
  const r = await fetch(BASE + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const t = await r.text();
  return { status: r.status, data: t ? JSON.parse(t) : null };
};
/** Đăng nhập bằng giao diện. */
const uiLogin = async (user, pass) => {
  await go('/login', 1200);
  await fill('input[name=username]', user);
  await fill('input[name=password]', pass);
  await ev(`document.querySelector('.st-login form button[type=submit]').click(); true`);
  // chờ tới khi rời màn đăng nhập (máy chậm có thể mất vài giây), tối đa 20 giây
  for (let i = 0; i < 40 && (await ev('location.hash')) === '#/login'; i++) await sleep(500);
  await sleep(800);
};
/** Đăng xuất: Thêm / Tôi -> Đăng xuất -> xác nhận. */
const uiLogout = async () => {
  await go('/more', 1200);
  await click('[data-act=logout]');
  await sleep(600);
  await click('.sheet [data-act=confirm]');
  await sleep(1500);
  ok('Đăng xuất -> về màn Đăng nhập', (await ev('location.hash')) === '#/login');
};
/** Chạm vào món trong màn chọn món; món có size / topping thì hộp chọn hiện ra -> giữ lựa chọn mặc định, bấm "Thêm vào phiếu". */
const tapProduct = async (name) => {
  await click(`.sheet .st-prod[data-product="${name}"]`);
  await sleep(300);
  await click('.sheet [data-act=add-option]');
};

// Bàn dùng cho kịch bản: chọn 1 bàn đang trống (chạy test nhiều lần vẫn đúng)
const staffToken = (await api('/api/auth/login', 'POST', { username: 'nhanvien', password: 'nhanvien123' })).data.token;
const openNow = (await api('/api/orders/active', 'GET', null, staffToken)).data;
const tables = (await api('/api/tables', 'GET', null, staffToken)).data.filter((t) => t.active);
const TABLE = tables.find((t) => !openNow.some((o) => o.tableId === t.id)).name;

// =============================== KỊCH BẢN ===============================
// --- Đăng nhập ---
await cdp('Page.navigate', { url: BASE + '/' });
await sleep(5000);
ok('Mở app chưa đăng nhập -> màn Đăng nhập', (await ev('location.hash')) === '#/login');
ok('Màn đăng nhập không có thanh điều hướng, có nút hiện mật khẩu', await ev(`document.getElementById('tabbar').hidden && !!document.querySelector('#login-form .pw-toggle')`));
await ev(`document.querySelector('#login-form .pw-toggle').click(); true`);
ok('Bấm con mắt -> hiện mật khẩu', (await ev(`document.getElementById('password').type`)) === 'text');
await ev(`document.querySelector('#login-form .pw-toggle').click(); true`);
await shot('dang-nhap');
await fill('input[name=username]', 'nhanvien');
await fill('input[name=password]', 'sai-mat-khau');
await ev(`document.querySelector('.st-login form button[type=submit]').click(); true`);
await sleep(1200);
ok('Sai mật khẩu -> báo lỗi', (await text()).includes('Sai tên đăng nhập hoặc mật khẩu'));

await uiLogin('nhanvien', 'nhanvien123');
ok('Nhân viên đăng nhập -> Sơ đồ bàn', (await ev('location.hash')) === '#/tables');
ok('Thanh dưới của thu ngân: Bàn, Pha chế, Đơn hàng, Ca & két, Thêm (không có Tổng quan)',
  (await ev(`[...document.querySelectorAll('.st-nav-btn')].map((b) => b.dataset.tab).join(',')`)) === 'tables,kitchen,history,shift,more');
ok('Sơ đồ bàn nhóm theo khu vực', (await count('.st-area')) >= 2 && (await count('.st-table')) >= 6);
await shot('so-do-ban');
ok('Màn trên thanh dưới (Bàn) không có nút quay lại', (await count('[data-act=back]')) === 0);
await click('.st-header .st-bell');
await sleep(1200);
ok('Mở Thông báo từ chuông -> có nút quay lại', (await ev('location.hash')) === '#/notifications' && (await count('[data-act=back]')) === 1);
await click('[data-act=back]');
await sleep(1200);
ok('Bấm quay lại -> về đúng Sơ đồ bàn', (await ev('location.hash')) === '#/tables');

// --- Chạm bàn trống -> chọn món; phiếu nháp còn sau khi đóng (LocalDb) ---
await click(`.st-table[data-table="${TABLE}"]`);
await sleep(1500);
ok('Chạm bàn trống -> mở thẳng màn chọn món', (await count('.sheet .st-prod')) >= 10);
await fill('#pick-search', 'latte');
await sleep(300);
ok('Tìm "latte" lọc đúng 1 món', (await ev(`[...document.querySelectorAll('.sheet .st-prod')].filter((p) => p.offsetParent).length`)) === 1);
await fill('#pick-search', '');
await sleep(300);
await tapProduct('Cà phê sữa đá'); await sleep(300);
await tapProduct('Cà phê sữa đá'); await sleep(300);
await tapProduct('Latte'); await sleep(500);
ok('Chạm món -> góc ảnh hiện ×2, nút giỏ "3 món"', (await ev(`document.querySelector('.st-prod[data-product="Cà phê sữa đá"] .st-badge').textContent`)) === '×2'
  && (await ev(`document.querySelector('[data-act=view-cart]').textContent`)).includes('3 món'));
await shot('chon-mon');
await closeSheets();
ok('Đóng mà chưa gửi -> về sơ đồ bàn, bàn vẫn trống', (await count('.sheet')) === 0);
await click(`.st-table[data-table="${TABLE}"]`);
await sleep(1500);
ok('Mở lại cùng bàn -> phiếu nháp vẫn còn 3 món (lưu trong LocalDb)', (await ev(`document.querySelector('[data-act=view-cart]').textContent`)).includes('3 món'));

await click('[data-act=view-cart]');
await sleep(600);
await fill('.sheet .st-cart-line[data-line="Latte"] .st-note-input', 'ít ngọt');
await shot('mon-da-chon');
await click('[data-act=send]');
await sleep(2000);
const bill = await topSheet();
ok('Gửi pha chế -> bill: tổng 103.000đ (2×29.000 + 45.000), trạng thái Chờ pha', bill.includes('103.000đ') && bill.includes('Chờ pha'), bill.slice(0, 120));
ok('Ghi chú món hiện trên bill', bill.includes('ít ngọt'));
await shot('bill-ban');
await closeSheets();
await sleep(800);
ok('Bàn chuyển sang "có khách" và hiện tổng tiền', await ev(`(() => { const t = document.querySelector('.st-table[data-table="${TABLE}"]'); return t.classList.contains('busy') && t.textContent.includes('103.000đ'); })()`));

// --- Pha chế ---
await go('/kitchen', 1800);
ok('Pha chế: bill mới nằm ở cột Chờ pha', (await text()).includes(TABLE + ' · 3 ly'));
await shot('pha-che');
const code = await ev(`[...document.querySelectorAll('.st-card')].find((c) => c.textContent.includes(${JSON.stringify(TABLE)})).dataset.order`);
await click(`.st-card[data-order="${code}"] [data-act=start]`);
await sleep(1500);
await click('.st-seg-btn[data-tab=PREPARING]');
await sleep(300);
await click(`.st-card[data-order="${code}"] [data-act=done]`);
await sleep(1500);
const ready = (await api('/api/orders/active', 'GET', null, staffToken)).data.find((o) => o.code === code);
ok('Bắt đầu -> Xong: bill sang "Đã xong, chờ mang ra"', ready?.status === 'READY', ready?.status);

// --- Ca & két: thu tiền mặt cần có ca đang mở (khối 9) ---
await go('/shift', 1500);
if (await count('[data-act=open-shift]')) {
  ok('Chưa mở ca -> màn Ca & két báo "Chưa mở ca" và có nút Mở ca', (await text()).includes('Chưa mở ca'));
  await click('[data-act=open-shift]');
  await sleep(500);
  await fill('.sheet input[name=openingCash]', '500000');
  await fill('.sheet input[name=note]', 'Ca kiểm thử');
  await shot('mo-ca');
  await ev(`document.querySelector('.sheet form').requestSubmit(); true`);
  await sleep(1500);
}
ok('Ca & két: có ca đang mở, hiện "Két phải có" và nút Thu thêm / Chi ra / Đóng ca',
  (await text()).includes('Két phải có') && (await count('[data-act=close-shift]')) === 1);
const cashBefore = (await api('/api/shifts/current', 'GET', null, staffToken)).data.cashSales;
await shot('ca-ket');

// --- Mang ra + thu tiền mặt ---
await go('/tables', 1800);
ok('Sơ đồ bàn báo "Đồ đã xong · mang ra"', await ev(`document.querySelector('.st-table[data-table="${TABLE}"]').classList.contains('pending')`));
await click(`.st-table[data-table="${TABLE}"]`);
await sleep(1500);
await click('.sheet [data-act=next]');
await sleep(1500);
ok('Bấm "Đã mang ra" -> Đã phục vụ', (await topSheet()).includes('Đã phục vụ'));
await click('.sheet [data-act=pay]');
await sleep(800);
await clickText('.sheet .st-chip', '200.000');
await sleep(300);
ok('Thanh toán: chọn 200.000 -> hiện tiền thối 97.000đ', (await topSheet()).includes('Tiền thối: 97.000đ'));
await shot('thanh-toan');
await click('[data-act=do-pay]');
await sleep(1500);
ok('Thu tiền xong -> màn "Đã thu tiền", bill hoàn tất', (await topSheet()).includes('Bill đã hoàn tất'));
await shot('da-thu-tien');
await click('[data-act=pay-done]');
await sleep(500);
await closeSheets();
await sleep(1000);
ok('Bàn trống trở lại', await ev(`document.querySelector('.st-table[data-table="${TABLE}"]').textContent.includes('Trống')`));
ok('Thu tiền mặt 103.000đ -> tiền mặt bán được của ca tăng đúng 103.000đ',
  (await api('/api/shifts/current', 'GET', null, staffToken)).data.cashSales - cashBefore === 103000);

// --- Gọi thêm sau khi đã mang ra: mỗi món giữ trạng thái riêng (chuẩn bị bill qua API cho nhanh) ---
const menu = (await api('/api/products', 'GET', null, staffToken)).data;
const pid = (name) => menu.find((p) => p.name === name).id;
const more = (await api('/api/orders', 'POST', { orderType: 'TAKEAWAY', requestId: 'e2e-' + Date.now(),
  items: [{ productId: pid('Cà phê sữa đá'), quantity: 2 }] }, staffToken)).data;
await api(`/api/orders/${more.id}/status`, 'PATCH', { status: 'READY' }, staffToken);
await api(`/api/orders/${more.id}/status`, 'PATCH', { status: 'SERVED' }, staffToken);
await api(`/api/orders/${more.id}/items`, 'POST', { items: [{ productId: pid('Trà đào cam sả'), quantity: 1 }] }, staffToken);
await go('/kitchen', 1800);
await click('.st-seg-btn[data-tab=NEW]');
await sleep(300);
const moreCard = await ev(`document.querySelector('.st-card[data-order="${more.code}"]')?.innerText || ''`);
ok('Gọi thêm sau khi mang ra -> quầy chỉ thấy món mới (1 ly Trà đào), không thấy lại 2 ly đã mang ra',
  moreCard.includes('· 1 ly') && moreCard.includes('Trà đào cam sả') && !moreCard.includes('Cà phê sữa đá') && moreCard.includes('đã mang ra trước 2 ly'),
  moreCard.replace(/\s+/g, ' ').slice(0, 160));
await shot('pha-che-goi-them');
await click(`.st-card[data-order="${more.code}"] .st-card-title`);
await sleep(1500);
const removable = await ev(`[...document.querySelectorAll('.sheet .st-item')].map((r) => r.dataset.item + ':' + !!r.querySelector('button')).join(',')`);
ok('Bill gọi thêm: chỉ món chưa pha có nút bớt, 2 ly cũ ghi "Đã mang ra"',
  removable === 'Cà phê sữa đá:false,Trà đào cam sả:true' && (await topSheet()).includes('Đã mang ra'), removable);
ok('Nhân viên không thấy nút Hủy đơn khi bill có món đã mang ra', (await count('.sheet [data-act=cancel]')) === 0);
await shot('bill-goi-them');

// --- Đang mở Thu tiền thì người khác thêm món: không được ghi "đã thu" theo tổng cũ ---
await click('.sheet [data-act=pay]');
await sleep(800);
await api(`/api/orders/${more.id}/items`, 'POST', { items: [{ productId: pid('Bạc xỉu'), quantity: 1 }] }, staffToken);
await click('[data-act=do-pay]');
await sleep(1500);
const stale = (await api(`/api/orders/${more.id}`, 'GET', null, staffToken)).data;
ok('Bill vừa đổi trong lúc mở Thu tiền -> báo "Bill vừa thay đổi", không ghi đã thu, hộp Thu tiền tự đóng',
  !stale.paid && (await ev(`document.getElementById('toasts').innerText`)).includes('Bill vừa thay đổi')
  && (await count('[data-act=do-pay]')) === 0, 'paid=' + stale.paid);
await closeSheets();
const managerToken = (await api('/api/auth/login', 'POST', { username: 'quanly', password: 'quanly123' })).data.token;
await api(`/api/orders/${more.id}/status`, 'PATCH', { status: 'CANCELLED', cancelReason: 'Dọn dữ liệu kiểm thử' }, managerToken);
await go('/tables', 1500);

// --- Đơn mang về có size / topping, rồi hủy ---
await click('[data-act=takeaway]');
await sleep(1500);
await click('.sheet .st-prod[data-product="Trà sữa trân châu"]');
await sleep(600);
const optSheet = await topSheet();
ok('Chạm món có tùy chọn -> hộp chọn Size (chọn 1, Size M chọn sẵn) + Topping',
  optSheet.includes('Size (chọn 1)') && optSheet.includes('Topping (chọn nhiều)')
  && await ev(`document.querySelector('.st-opt-row[data-option="Size M"] input').checked`), optSheet.replace(/\s+/g, ' ').slice(0, 120));
await click('.st-opt-row[data-option="Size L"] input');
await click('.st-opt-row[data-option="Trân châu đường đen"] input');
await sleep(200);
ok('Chọn Size L + Trân châu -> nút ghi giá đã cộng 51.000đ (35.000 + 8.000 + 8.000)',
  (await ev(`document.querySelector('[data-act=add-option]').textContent`)).includes('51.000đ'));
await shot('chon-topping');
await click('.sheet [data-act=add-option]');
await sleep(500);
await click('[data-act=view-cart]'); await sleep(500);
ok('Phiếu nháp ghi topping đã chọn', (await topSheet()).includes('Size L, Trân châu đường đen'));
await click('[data-act=send]'); await sleep(2000);
const toppingBill = await topSheet();
ok('Đơn mang về -> bill mới có topping, tổng 51.000đ do máy chủ tính',
  toppingBill.includes('Trà sữa trân châu') && toppingBill.includes('Size L, Trân châu đường đen') && toppingBill.includes('51.000đ'));
await shot('bill-topping');
await click('.sheet [data-act=cancel]');
await sleep(500);
ok('Hủy đơn -> hỏi lý do; chưa chọn lý do thì nút "Hủy đơn" bị khóa', await ev(`document.querySelector('.sheet [data-act=confirm]')?.disabled === true`));
await clickText('.sheet [data-reason]', 'Khách đổi ý');
await sleep(200);
await shot('ly-do-huy');
await click('.sheet [data-act=confirm]');
await sleep(1500);
ok('Nhân viên hủy được đơn chưa pha, bill ghi lý do', (await topSheet()).includes('Đã hủy: Khách đổi ý'));
await closeSheets();

// --- Lịch sử đơn ---
await go('/history', 1800);
ok('Đơn hàng hôm nay có bill vừa thu tiền', await ev(`!!document.querySelector('.st-card[data-order="${code}"]')`));
await shot('don-hang');

// --- Trợ lý AI (chế độ cơ bản khi chưa có khóa API) ---
await go('/chat', 2000);
await fill('.as-input', 'Còn bàn trống không?');
await click('.as-send');
await sleep(5000);
ok('Trợ lý trả lời về bàn trống', (await ev(`[...document.querySelectorAll('.as-msg.bot')].pop().textContent`)).includes('bàn trống'));
await shot('tro-ly-ai');

// Nhân viên không vào được màn của quản lý
await go('/dashboard', 1500);
ok('Nhân viên bị chặn khỏi Tổng quan', (await ev('location.hash')) === '#/tables');
ok('Nhân viên gọi API thống kê bị từ chối 403', (await api('/api/stats/dashboard', 'GET', null, staffToken)).status === 403);

// --- PHA CHẾ: chấm công + gửi đơn xin nghỉ (khối 10) ---
await uiLogout();
await uiLogin('phache', 'phache123');
ok('Pha chế đăng nhập -> vào thẳng quầy Pha chế; thanh dưới: Bàn, Pha chế, Đơn hàng, Chấm công, Thêm',
  (await ev('location.hash')) === '#/kitchen'
  && (await ev(`[...document.querySelectorAll('.st-nav-btn')].map((b) => b.dataset.tab).join(',')`)) === 'tables,kitchen,history,attendance,more');
await go('/attendance', 1800);
if (await count('[data-act=check-in]')) {
  await click('[data-act=check-in]');
  await sleep(1500);
  ok('Bấm Vào ca -> "Đang làm việc", có nút Nghỉ giữa ca / Ra ca',
    (await text()).includes('Đang làm việc') && (await count('[data-act=check-out]')) === 1);
  await shot('cham-cong');
  await click('[data-act=break]');
  await sleep(1200);
  ok('Nghỉ giữa ca -> "Đang nghỉ giữa ca", nút Tiếp tục làm', (await text()).includes('Đang nghỉ giữa ca'));
  await click('[data-act=break]');
  await sleep(1200);
}
ok('Bảng công của tôi: 1 dòng của chính mình', (await count('.st-card[data-user]')) === 1);
await go('/hr', 1800);
ok('Lịch ca: 7 ngày trong tuần', (await count('.hr-day')) === 7);
await click('.st-seg-btn[data-tab=mine]');
await sleep(1200);
await click('[data-act=new-request]');
await sleep(500);
const leaveReason = 'Về quê E2E ' + Date.now().toString().slice(-5);
await fill('.sheet textarea[name=reason]', leaveReason);
await shot('gui-don');
await ev(`document.querySelector('.sheet form').requestSubmit(); true`);
await sleep(1500);
ok('Gửi đơn xin nghỉ ngày mai -> đơn "Chờ duyệt" trong Đơn của tôi', (await text()).includes(leaveReason) && (await text()).includes('Chờ duyệt'));
await shot('don-cua-toi');

// --- QUẢN LÝ ---
await uiLogout();
await uiLogin('quanly', 'quanly123');
ok('Quản lý đăng nhập -> Tổng quan', (await ev('location.hash')) === '#/dashboard');
await sleep(1000);
const dash = await text();
ok('Tổng quan có doanh thu (tách tiền mặt) và món bán chạy', dash.includes('Doanh thu hôm nay') && dash.includes('Tiền mặt') && dash.includes('Cà phê sữa đá'));
ok('Tổng quan có thẻ "Vận hành hôm nay" (ca & két, người đang làm, đơn chờ duyệt)',
  (await text()).includes('Vận hành hôm nay') && (await count('.st-op')) === 3);
await shot('tong-quan');
ok('Chuông thông báo có số chưa đọc (đơn mới từ nhân viên)', !!(await ev(`document.querySelector('.st-bell .st-badge')?.textContent`)));

await go('/hr', 1800);
await click('.st-seg-btn[data-tab=inbox]');
await sleep(1500);
ok('Duyệt đơn: thấy đơn xin nghỉ của pha chế', (await text()).includes(leaveReason));
await shot('duyet-don');
await ev(`[...document.querySelectorAll('.st-card[data-request]')].find((c) => c.innerText.includes(${JSON.stringify(leaveReason)})).querySelector('[data-act=approve]').click(); true`);
await sleep(600);
await ev(`document.querySelector('.sheet form').requestSubmit(); true`);
await sleep(1500);
ok('Duyệt đơn -> đơn rời khỏi danh sách chờ duyệt', !(await text()).includes(leaveReason));
await click('.st-seg-btn[data-tab=schedule]');
await sleep(1500);
ok('Quản lý có nút Xếp ca và Chép sang tuần sau', (await count('[data-act=add-schedule]')) === 1 && (await count('[data-act=copy-week]')) === 1);
const slots0 = await count('.hr-slot');
await click('[data-act=add-schedule]');
await sleep(600);
ok('Form Xếp ca: chọn nhân viên, ngày, giờ bắt đầu / kết thúc', (await count('.sheet select[name=userId] option')) >= 5 && (await count('.sheet input[type=time]')) === 2);
await ev(`(() => { const s = document.querySelector('.sheet select[name=userId]'); s.value = [...s.options].find((o) => o.text.startsWith('Nhân viên bán hàng')).value; return true; })()`);
await fill('.sheet input[name=startTime]', '06:30');
await fill('.sheet input[name=endTime]', '14:00');
await fill('.sheet input[name=note]', 'Ca sáng');
await ev(`document.querySelector('.sheet form').requestSubmit(); true`);
await sleep(1500);
ok('Xếp ca xong -> lịch tuần hiện ca 06:30 – 14:00 của thu ngân', (await count('.hr-slot')) === slots0 + 1 && (await text()).includes('06:30 – 14:00'));
await shot('lich-ca');
await go('/attendance', 1800);
ok('Quản lý xem bảng công cả quán (nhiều người) + nút Lương giờ', (await count('.st-card[data-user]')) >= 5 && (await count('[data-act=rates]')) === 1);
await shot('bang-cong');

await go('/manage', 2000);
ok('Thực đơn & bàn: danh sách món có ảnh', (await count('.crud-item')) >= 10);
await shot('quan-ly-mon');
await click('.st-seg-btn[data-tab=options]');
await sleep(1500);
ok('Thẻ Topping: có size / topping mẫu, ghi nhóm, giá cộng thêm, nguyên liệu trừ kho',
  (await ev(`!!document.querySelector('.crud-item[data-row="Trân châu đường đen"]')`))
  && (await text()).includes('Topping · +8.000đ · Trà & Trà sữa · trừ 30 g Trân châu đường đen'));
await click('[data-act=add]');
await sleep(800);
ok('Form thêm tùy chọn có nhóm, giá, chọn 1, danh mục, nguyên liệu trừ kho',
  (await count('.sheet [data-field=groupName]')) === 1 && (await count('.sheet [data-field=singleChoice]')) === 1
  && (await count('.sheet [data-field=ingredientId]')) === 1);
await shot('quan-ly-topping');
await closeSheets();
await click('.st-seg-btn[data-tab=tables]');
await sleep(1500);
await click('[data-act=add]');
await sleep(600);
await fill('.sheet input[name=name]', 'Bàn E2E');
await fill('.sheet input[name=area]', 'Sân thượng');
await fill('.sheet input[name=seats]', '3');
await shot('them-ban');
await ev(`document.querySelector('.sheet form').requestSubmit(); true`);
await sleep(1500);
ok('Thêm bàn mới qua form CRUD tổng quát', (await text()).includes('Bàn E2E'));
await click('.crud-item[data-row="Bàn E2E"]');
await sleep(600);
await click('.sheet [data-act=delete]');
await sleep(500);
await click('.sheet [data-act=confirm]');
await sleep(1500);
ok('Xóa bàn (có hộp xác nhận)', !(await text()).includes('Bàn E2E'));

await go('/staff', 1800);
const newUser = 'nv' + Date.now().toString().slice(-6);
await click('[data-act=add-user]');
await sleep(500);
await fill('.sheet input[name=fullName]', 'Nhân viên E2E');
await fill('.sheet input[name=username]', newUser);
await fill('.sheet input[name=password]', 'matkhau1');
ok('Quản lý chỉ chọn được 4 vai trò nhân viên (Thu ngân, Pha chế, Phục vụ, Giao hàng)',
  (await ev(`[...document.querySelectorAll('.sheet select[name=role] option')].map((o) => o.value).join(',')`)) === 'CASHIER,BARISTA,WAITER,DELIVERY');
await ev(`document.querySelector('.sheet form').requestSubmit(); true`);
await sleep(1500);
ok('Tạo tài khoản nhân viên mới', await ev(`!!document.querySelector('.st-card[data-user="${newUser}"]')`));
ok('Tài khoản mới đăng nhập được', (await api('/api/auth/login', 'POST', { username: newUser, password: 'matkhau1' })).status === 200);
await shot('nhan-vien');

await go('/settings', 1500);
ok('Quản lý không vào được Cài đặt (chỉ chủ quán)', (await ev('location.hash')) === '#/dashboard');

// --- CHỦ QUÁN ---
await uiLogout();
await uiLogin('chu', 'chu123');
await go('/more', 1200);
const moreItems = await ev(`[...document.querySelectorAll('.st-menu-item[data-menu]')].map((b) => b.dataset.menu)`);
ok('Chủ quán: mục Thêm có Trợ lý AI, Thực đơn & bàn, Nhân viên, Phân quyền, Cài đặt',
  ['Trợ lý AI', 'Thực đơn & bàn', 'Nhân viên', 'Phân quyền', 'Cài đặt quán & AI'].every((t) => moreItems.includes(t)), moreItems.join(', '));
ok('Không còn chữ "null" / "undefined" lọt ra màn hình', !/\bnull\b|\bundefined\b/.test(await text()));
await shot('them-chu-quan');
await click('.st-menu-item[data-menu="Cài đặt quán & AI"]');
await sleep(2000);
ok('Mở Cài đặt từ mục Thêm -> có nút quay lại', (await ev('location.hash')) === '#/settings' && (await count('[data-act=back]')) === 1);
await shot('cai-dat-nut-quay-lai');
await click('[data-act=back]');
await sleep(1200);
ok('Bấm quay lại -> về mục Thêm', (await ev('location.hash')) === '#/more');
await click('.st-menu-item[data-menu="Nhân viên"]');
await sleep(1500);
ok('Nhân viên (mở từ Thêm) cũng có nút quay lại', (await count('[data-act=back]')) === 1);
await go('/settings', 2000);
ok('Trang cài đặt quán & AI', (await text()).includes('Trợ lý AI') && (await text()).includes('Thông tin quán'));
await shot('cai-dat');

// --- Phân quyền (khối 2): chọn vai trò -> tick quyền; chủ quán khóa sẵn mọi quyền ---
await go('/permissions', 1800);
ok('Phân quyền: 6 vai trò, 14 ô quyền', (await count('.st-role-chip[data-role]')) === 6 && (await count('input[data-perm]')) === 14);
await click('.st-role-chip[data-role=WAITER]');
await sleep(300);
ok('Phục vụ mặc định: có Gọi món + Thu tiền, không có Pha chế',
  await ev(`document.querySelector('input[data-perm=ORDER]').checked && document.querySelector('input[data-perm=PAYMENT]').checked && !document.querySelector('input[data-perm=KITCHEN]').checked`));
await click('input[data-perm=KITCHEN]');
await sleep(300);
ok('Tick thêm quyền -> nút Lưu bật, vai trò có dấu "chưa lưu"',
  await ev(`!document.querySelector('[data-act=save-perms]').disabled`) && (await text()).includes('Chưa lưu'));
await shot('phan-quyen');
await click('.st-role-chip[data-role=ADMIN]');
await sleep(300);
ok('Chủ quán: mọi ô tick sẵn và khóa', await ev(`[...document.querySelectorAll('input[data-perm]')].every((i) => i.checked && i.disabled)`));

// =============================== KẾT QUẢ ===============================
console.log('== Kiểm thử giao diện AICF Coffee · app bán hàng ==');
for (const r of results) console.log((r.ok ? 'OK   ' : 'FAIL ') + r.name + (r.detail ? `  [${r.detail}]` : ''));
console.log(jsErrors.length ? 'LỖI JS:\n' + jsErrors.join('\n') : 'Không có lỗi JS');
const failed = results.filter((r) => !r.ok).length + jsErrors.length;
console.log(`${results.length - results.filter((r) => !r.ok).length}/${results.length} bước đạt. Ảnh: ${OUT}`);
ws.close();
process.exit(failed ? 1 : 0);
