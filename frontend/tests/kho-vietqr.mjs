// =============================================================================
// KIỂM THỬ GIAO DIỆN: THANH TOÁN VIETQR + KHO NGUYÊN LIỆU (Chrome chạy ẩn, chụp ảnh từng bước)
//   1. Chủ quán cài tài khoản nhận tiền -> thu tiền bằng Chuyển khoản hiện mã VietQR đúng số tiền
//   2. Quầy bấm "Xong" -> kho tự trừ nguyên liệu theo công thức
//   3. Màn Kho nguyên liệu: AI gợi ý nhập hàng, nhập hàng, công thức món, lịch sử; Trợ lý AI trả lời về kho
// Chạy (backend đang chạy):  node tests/kho-vietqr.mjs [--base=http://localhost:8090] [--out=tests/ket-qua-kho]
// =============================================================================
import { spawn, spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const arg = (k, d) => (process.argv.find((a) => a.startsWith(`--${k}=`)) || '').split('=').slice(1).join('=') || d;
const BASE = arg('base', 'http://localhost:8090');
const OUT = arg('out', 'tests/ket-qua-kho');
const CHROME = process.env.CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
mkdirSync(OUT, { recursive: true });

// ---------- Mở Chrome ẩn (hồ sơ mới mỗi lần) + kết nối DevTools ----------
const port = 9500 + Math.floor(Math.random() * 40);
const chrome = spawn(CHROME, ['--headless=new', `--remote-debugging-port=${port}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'aicf-chrome-'))}`,
  '--window-size=412,915', 'about:blank'], { stdio: 'ignore' });
process.on('exit', () => { if (process.platform === 'win32') spawnSync('taskkill', ['/pid', String(chrome.pid), '/T', '/F']); else chrome.kill(); });
let page;
for (let i = 0; i < 40 && !page; i++) {
  await sleep(500);
  page = await fetch(`http://127.0.0.1:${port}/json`).then((r) => r.json()).then((l) => l.find((t) => t.type === 'page')).catch(() => null);
}
if (!page) throw new Error('Không mở được Chrome: ' + CHROME);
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
const text = () => ev('document.body.innerText');
const click = (sel) => ev(`(() => { const b = [...document.querySelectorAll(${JSON.stringify(sel)})].pop(); if (b) b.click(); return !!b; })()`);
const fill = (sel, v) => ev(`(() => { const i = [...document.querySelectorAll(${JSON.stringify(sel)})].pop(); i.value = ${JSON.stringify(v)}; i.dispatchEvent(new Event('input', {bubbles:true})); return true; })()`);
const go = async (hash, wait = 1200) => { await ev(`location.hash = ${JSON.stringify(hash)}; true`); await sleep(wait); };
const waitFor = async (expr, ms = 30000) => {
  for (const end = Date.now() + ms; Date.now() < end; await sleep(300)) if (await ev(expr)) return true;
  return false;
};
const login = async (id, pass) => {
  await go('/login');
  await fill('#username', id);
  await fill('#password', pass);
  await click('#btn-login');
  await waitFor(`location.hash !== '#/login'`);
  await sleep(800);
};
const logout = async () => {
  await go('/more');
  await click('[data-act=logout]');
  await sleep(600);
  await click('.sheet [data-act=confirm]');
  await waitFor(`location.hash === '#/login'`);
};
const api = async (path, method = 'GET', body, token) => {
  const r = await fetch(BASE + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const t = await r.text();
  return { status: r.status, data: t ? JSON.parse(t) : null };
};
const tokenOf = async (u, p) => (await api('/api/auth/login', 'POST', { username: u, password: p })).data.token;
const topSheet = () => ev(`[...document.querySelectorAll('.sheet')].pop()?.innerText || ''`);
const closeSheets = async () => { await ev(`[...document.querySelectorAll('.sheet .sheet-head .icon-btn')].reverse().forEach((b) => b.click()); true`); await sleep(600); };
const stockOf = async (token, name) => (await api('/api/ingredients', 'GET', null, token)).data.find((i) => i.name === name).stock;

const staffT = await tokenOf('nhanvien', 'nhanvien123');
const managerT = await tokenOf('quanly', 'quanly123');
// Giữ lại tài khoản nhận tiền đang có, chạy xong trả lại như cũ (không để tài khoản giả trong CSDL thật)
const ownerT = await tokenOf('chu', 'chu123');
const bankBefore = (await api('/api/settings/bank', 'GET', null, ownerT)).data;
const restoreBank = () => api('/api/settings/bank', 'PUT', { bankBin: bankBefore.bankBin || '', bankName: bankBefore.bankName || '',
  accountNo: bankBefore.accountNo || '', accountName: bankBefore.accountName || '' }, ownerT);
await cdp('Page.navigate', { url: BASE + '/' });
await waitFor(`!!document.querySelector('#login-screen')`);

// =============================== 1. VIETQR ===============================
await login('chu', 'chu123');
await go('/settings', 1500);
await waitFor(`!!document.querySelector('select[name=bankBin]')`);
ok('Cài đặt có mục "Tài khoản nhận tiền (VietQR)"', (await text()).includes('Tài khoản nhận tiền (VietQR)'));
await ev(`(() => { const f = document.querySelector('select[name=bankBin]').closest('form');
  f.querySelector('select[name=bankBin]').value = '970436';
  f.querySelector('input[name=accountNo]').value = '0123456789';
  f.querySelector('input[name=accountName]').value = 'Nguyen Van An';
  f.requestSubmit(); return true; })()`);
ok('Lưu tài khoản nhận tiền', await waitFor(`document.body.innerText.includes('Đã lưu tài khoản nhận tiền')`));
await shot('cai-dat-tai-khoan-nhan-tien');
await logout();

// Nhân viên: bill mang đi 2 Cà phê sữa đá (58.000đ) -> màn Thanh toán -> Chuyển khoản
const coffee0 = await stockOf(staffT, 'Cà phê bột');
const order = (await api('/api/orders', 'POST', { orderType: 'TAKEAWAY', items: [{ productId: 1, quantity: 2 }] }, staffT)).data;
await login('nhanvien', 'nhanvien123');
await ev(`import('/js/pages/payment.js').then((m) => { m.openPayment(${JSON.stringify(order)}); return true; })`);
await sleep(800);
await click('.sheet [data-method=BANK_TRANSFER]');
ok('Chuyển khoản -> hiện mã VietQR',
  await waitFor(`(() => { const i = document.querySelector('.sheet img.st-qr'); return !!i && i.complete && i.naturalWidth > 0; })()`, 20000));
const sheetText = await topSheet();
ok('Mã VietQR kèm ngân hàng, số tài khoản, đúng số tiền, nội dung = mã đơn',
  sheetText.includes('Vietcombank') && sheetText.includes('0123456789') && sheetText.includes('58.000') && sheetText.includes(order.code.replace('-', '')),
  sheetText.replace(/\s+/g, ' ').slice(0, 160));
await shot('thanh-toan-vietqr');
await click('[data-act=do-pay]');
ok('Xác nhận đã nhận chuyển khoản -> Đã thu tiền', await waitFor(`[...document.querySelectorAll('.sheet h2')].some((x) => x.textContent === 'Đã thu tiền')`));
await shot('da-thu-chuyen-khoan');
await closeSheets();

// =============================== 2. TRỪ KHO KHI PHA XONG ===============================
await api(`/api/orders/${order.id}/status`, 'PATCH', { status: 'PREPARING' }, staffT);
ok('Chưa pha xong -> chưa trừ kho', (await stockOf(staffT, 'Cà phê bột')) === coffee0);
await api(`/api/orders/${order.id}/status`, 'PATCH', { status: 'READY' }, staffT);
const coffee1 = await stockOf(staffT, 'Cà phê bột');
ok('Quầy bấm "Xong" -> trừ 2 x 25 g cà phê bột', coffee1 === coffee0 - 50, coffee0 + ' -> ' + coffee1);
await api(`/api/orders/${order.id}/status`, 'PATCH', { status: 'SERVED' }, staffT);
await logout();

// =============================== 3. KHO NGUYÊN LIỆU ===============================
await login('quanly', 'quanly123');
await go('/more', 1200);
ok('Mục Thêm có "Kho nguyên liệu"', await ev(`!!document.querySelector('.st-menu-item[data-menu="Kho nguyên liệu"]')`));
await go('/inventory', 1500);
await waitFor(`!!document.querySelector('.st-forecast')`);
ok('Kho: có thẻ "AI gợi ý nhập hàng"', (await text()).includes('AI gợi ý nhập hàng'));
ok('Kho: danh sách nguyên liệu (>= 16)', (await ev(`document.querySelectorAll('[data-ingredient]').length`)) >= 16);
await shot('kho-ton-kho');
await click('[data-ingredient="Cà phê bột"]');
await sleep(600);
await click('.sheet [data-act=import]');
await sleep(700);
await fill('.sheet input[name=quantity]', '500');
await shot('kho-nhap-hang');
await ev(`[...document.querySelectorAll('.sheet form')].pop().requestSubmit(); true`);
ok('Nhập 500 g cà phê -> báo thành công', await waitFor(`document.body.innerText.includes('Đã nhập 500 g')`));
ok('Tồn kho trên máy chủ tăng đúng 500 g', (await stockOf(managerT, 'Cà phê bột')) === coffee1 + 500);

await click('.st-seg-btn[data-tab=recipes]');
await waitFor(`!!document.querySelector('[data-recipe="Cà phê sữa đá"]')`);
await click('[data-recipe="Cà phê sữa đá"]');
ok('Công thức Cà phê sữa đá có 2 nguyên liệu', await waitFor(`document.querySelectorAll('.sheet .st-recipe-row').length === 2`));
await shot('kho-cong-thuc');
await closeSheets();

await click('.st-seg-btn[data-tab=history]');
ok('Lịch sử kho có dòng "Pha món" của đơn vừa rồi', await waitFor(`document.body.innerText.includes(${JSON.stringify(order.code)})`));
await shot('kho-lich-su');

await go('/chat', 1800);
await fill('textarea.as-input', 'Nên nhập thêm nguyên liệu gì?');
await click('.as-send');
ok('Trợ lý AI trả lời về kho nguyên liệu', await waitFor(`/Gợi ý nhập hàng|đủ dùng/.test(document.body.innerText)`, 20000));
await shot('tro-ly-ai-kho');

// Trả lại tài khoản nhận tiền như trước khi chạy kiểm thử
ok('Trả lại tài khoản nhận tiền như cũ', (await restoreBank()).status === 200);

// =============================== KẾT QUẢ ===============================
console.log('== Kiểm thử VietQR + Kho nguyên liệu ==');
for (const r of results) console.log((r.ok ? 'OK   ' : 'FAIL ') + r.name + (r.detail ? `  [${r.detail}]` : ''));
console.log(jsErrors.length ? 'LỖI JS:\n' + jsErrors.join('\n') : 'Không có lỗi JS');
const failed = results.filter((r) => !r.ok).length + jsErrors.length;
console.log(`${results.length - results.filter((r) => !r.ok).length}/${results.length} bước đạt. Ảnh: ${OUT}`);
ws.close();
process.exit(failed ? 1 : 0);
