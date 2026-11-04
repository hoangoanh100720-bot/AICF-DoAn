// =============================================================================
// KIỂM THỬ ĐĂNG KÝ / ĐĂNG NHẬP / QUÊN MẬT KHẨU (Google Firebase Authentication) bằng Chrome chạy ẩn.
// Đúng phần "B. Testing ứng dụng" của đề:
//   4. Ứng dụng có màn hình chính hiển thị màn hình đăng nhập
//   5. Nhập thông tin để đăng nhập, có thể chọn vào quên mật khẩu hoặc đăng ký tài khoản mới
// Mỗi bước chụp ảnh vào thư mục kết quả (dùng cho báo cáo).
//
// Chạy (backend đang chạy):
//   node tests/auth.mjs                                   chỉ kiểm tra giao diện + tài khoản mẫu, KHÔNG tạo gì trên Firebase
//   node tests/auth.mjs --email=ban@gmail.com --password=matkhau123
//        -> làm THẬT với Firebase: đăng ký email này, đăng xuất, đăng nhập lại bằng email, gửi email quên mật khẩu
//           (mở hộp thư của email đó để thấy thư đặt lại mật khẩu). Cần bật Email/Password trong Firebase Console.
//   Tùy chọn: --base=http://localhost:8090 --out=tests/ket-qua-auth
// =============================================================================
import { spawn, spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const arg = (k, d) => (process.argv.find((a) => a.startsWith(`--${k}=`)) || '').split('=').slice(1).join('=') || d;
const BASE = arg('base', 'http://localhost:8090');
const OUT = arg('out', 'tests/ket-qua-auth');
const EMAIL = arg('email', '');
const PASSWORD = arg('password', '');
const CHROME = process.env.CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
mkdirSync(OUT, { recursive: true });

// ---------- Mở Chrome ẩn (hồ sơ mới mỗi lần -> chưa đăng nhập) + kết nối DevTools ----------
const port = 9450 + Math.floor(Math.random() * 40);
const chrome = spawn(CHROME, ['--headless=new', `--remote-debugging-port=${port}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), 'aicf-chrome-'))}`,
  '--window-size=412,915', 'about:blank'], { stdio: 'ignore' });
// Tắt cả cây tiến trình Chrome (Windows: chrome.kill() chỉ tắt tiến trình chính)
process.on('exit', () => { if (process.platform === 'win32') spawnSync('taskkill', ['/pid', String(chrome.pid), '/T', '/F']); else chrome.kill(); });
let page;
for (let i = 0; i < 40 && !page; i++) {   // chờ Chrome mở cổng DevTools (máy chậm có thể mất vài giây)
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
const has = (sel) => ev(`!!document.querySelector(${JSON.stringify(sel)})`);
const click = (sel) => ev(`(() => { const b = [...document.querySelectorAll(${JSON.stringify(sel)})].pop(); if (b) b.click(); return !!b; })()`);
const fill = (sel, v) => ev(`(() => { const i = [...document.querySelectorAll(${JSON.stringify(sel)})].pop(); i.value = ${JSON.stringify(v)}; i.dispatchEvent(new Event('input', {bubbles:true})); return true; })()`);
const valueOf = (sel) => ev(`[...document.querySelectorAll(${JSON.stringify(sel)})].pop()?.value ?? null`);
const go = async (hash, wait = 1200) => { await ev(`location.hash = ${JSON.stringify(hash)}; true`); await sleep(wait); };
/** Chờ tới khi điều kiện (biểu thức JS) đúng, tối đa ms. */
const waitFor = async (expr, ms = 30000) => {
  for (const end = Date.now() + ms; Date.now() < end; await sleep(300)) if (await ev(expr)) return true;
  return false;
};
const login = async (id, pass) => {
  await go('/login');
  await fill('#username', id);
  await fill('#password', pass);
  await click('#btn-login');
};
const logout = async () => {
  await go('/more');
  await click('[data-act=logout]');
  await sleep(600);
  await click('.sheet [data-act=confirm]');
  await waitFor(`location.hash === '#/login'`);
};

// =============================== 4. MÀN HÌNH CHÍNH = ĐĂNG NHẬP ===============================
await cdp('Page.navigate', { url: BASE + '/' });
await waitFor(`!!document.querySelector('#login-screen')`);
ok('4. Mở app chưa đăng nhập -> màn hình chính là màn Đăng nhập', (await ev('location.hash')) === '#/login' && await has('#login-screen'));
ok('4. Có ô Email / tên đăng nhập, Mật khẩu, nút Đăng nhập', await has('#username') && await has('#password') && await has('#btn-login'));
ok('4. Có liên kết "Quên mật khẩu?" và "Đăng ký"', await has('#forgot-link') && await has('#register-link'));
await shot('man-hinh-dang-nhap');

// =============================== 5. NHẬP THÔNG TIN ĐỂ ĐĂNG NHẬP ===============================
await click('#btn-login');
await sleep(400);
ok('5. Bỏ trống -> báo "Vui lòng nhập..."', (await ev(`document.querySelector('#login-error').textContent`)).includes('Vui lòng nhập'));
await login('nhanvien', 'sai-mat-khau');
await waitFor(`document.querySelector('#login-error')?.textContent.length > 0`);
ok('5. Sai mật khẩu -> báo lỗi', (await ev(`document.querySelector('#login-error').textContent`)).includes('Sai'));
await shot('dang-nhap-sai');
await login('nhanvien', 'nhanvien123');
ok('5. Đăng nhập đúng (tài khoản mẫu) -> vào sơ đồ bàn', await waitFor(`location.hash === '#/tables'`));
await shot('dang-nhap-thanh-cong');
await logout();

// =============================== 5. ... CHỌN QUÊN MẬT KHẨU ===============================
await fill('#username', EMAIL || 'ban@gmail.com');
await click('#forgot-link');
await sleep(700);
ok('5. Bấm "Quên mật khẩu?" -> hộp thoại nhập email', (await ev(`[...document.querySelectorAll('.sheet h2')].pop()?.textContent`)) === 'Quên mật khẩu');
ok('5. Email vừa nhập được điền sẵn', (await valueOf('.sheet input[name=email]')) === (EMAIL || 'ban@gmail.com'));
await shot('quen-mat-khau');
await ev(`[...document.querySelectorAll('.sheet .sheet-head .icon-btn')].forEach((b) => b.click()); true`);
await sleep(500);

// =============================== 5. ... CHỌN ĐĂNG KÝ TÀI KHOẢN MỚI ===============================
await click('#register-link');
await waitFor(`!!document.querySelector('#register-screen')`);
ok('5. Bấm "Đăng ký" -> màn Đăng ký', (await ev('location.hash')) === '#/register');
ok('5. Màn Đăng ký có họ tên, email, SĐT, mật khẩu, nhập lại', ['#reg-name', '#reg-email', '#reg-phone', '#reg-password', '#reg-confirm'].every(Boolean)
  && await ev(`['#reg-name','#reg-email','#reg-phone','#reg-password','#reg-confirm'].every((s) => document.querySelector(s))`));
await shot('man-hinh-dang-ky');
const tryRegister = async (name, email, pw, confirm) => {
  await fill('#reg-name', name); await fill('#reg-email', email); await fill('#reg-password', pw); await fill('#reg-confirm', confirm);
  await click('#btn-register');
  await sleep(400);
  return ev(`document.querySelector('#register-error')?.textContent || ''`);
};
ok('5. Đăng ký: email sai -> báo lỗi', (await tryRegister('An', 'an@', '123456', '123456')).includes('Email không hợp lệ'));
ok('5. Đăng ký: mật khẩu < 6 ký tự -> báo lỗi', (await tryRegister('An', 'an@gmail.com', '123', '123')).includes('ít nhất 6'));
ok('5. Đăng ký: nhập lại không khớp -> báo lỗi', (await tryRegister('An', 'an@gmail.com', '123456', '654321')).includes('không khớp'));
await shot('dang-ky-bao-loi');
await click('#login-link');
ok('5. "Đã có tài khoản? Đăng nhập" -> quay lại màn Đăng nhập', await waitFor(`location.hash === '#/login'`));

// =============================== LÀM THẬT VỚI FIREBASE (khi có --email) ===============================
if (EMAIL && PASSWORD) {
  await go('/register');
  await fill('#reg-name', 'Người Kiểm Thử');
  await fill('#reg-email', EMAIL);
  await fill('#reg-password', PASSWORD);
  await fill('#reg-confirm', PASSWORD);
  await click('#btn-register');
  const registered = await waitFor(`location.hash === '#/tables' || (document.querySelector('#register-error')?.textContent || '').length > 0`, 20000)
    && (await ev('location.hash')) === '#/tables';
  ok('A1. Đăng ký bằng Firebase -> vào app luôn', registered, await ev(`document.querySelector('#register-error')?.textContent || ''`));
  await shot('dang-ky-firebase');
  if (registered) await logout();

  await login(EMAIL, PASSWORD);
  const loggedIn = await waitFor(`location.hash === '#/tables'`, 20000);
  ok('A2. Đăng nhập bằng email (Firebase) -> vào app', loggedIn, await ev(`document.querySelector('#login-error')?.textContent || ''`));
  await shot('dang-nhap-firebase');
  if (loggedIn) await logout();

  await fill('#username', EMAIL);
  await click('#forgot-link');
  await sleep(600);
  await click('.sheet-panel .st-sheet-foot button');
  const sent = await waitFor(`document.body.innerText.includes('Đã gửi email đặt lại mật khẩu')`, 15000);
  ok('A3. Quên mật khẩu -> Firebase gửi email đặt lại mật khẩu', sent, sent ? EMAIL : await ev(`[...document.querySelectorAll('.sheet .form-error')].pop()?.textContent || ''`));
  await shot('quen-mat-khau-da-gui');
} else {
  console.log('(Bỏ qua phần làm thật với Firebase: chạy kèm --email=... --password=... để đăng ký / đăng nhập / gửi email thật)');
}

// =============================== KẾT QUẢ ===============================
console.log('== Kiểm thử Đăng ký / Đăng nhập / Quên mật khẩu (Firebase) ==');
for (const r of results) console.log((r.ok ? 'OK   ' : 'FAIL ') + r.name + (r.detail ? `  [${r.detail}]` : ''));
console.log(jsErrors.length ? 'LỖI JS:\n' + jsErrors.join('\n') : 'Không có lỗi JS');
const failed = results.filter((r) => !r.ok).length + jsErrors.length;
console.log(`${results.length - results.filter((r) => !r.ok).length}/${results.length} bước đạt. Ảnh: ${OUT}`);
ws.close();
process.exit(failed ? 1 : 0);
