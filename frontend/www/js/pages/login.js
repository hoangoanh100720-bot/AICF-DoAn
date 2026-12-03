/**
 * MÀN HÌNH ĐĂNG NHẬP - màn hình chính khi mở app (chưa đăng nhập).
 *
 * Làm việc với GOOGLE FIREBASE AUTHENTICATION:
 *  - Đăng nhập bằng EMAIL + mật khẩu -> Firebase signInWithEmailAndPassword -> ID token -> POST /api/auth/firebase
 *  - "Quên mật khẩu?"                -> nhập email -> Firebase sendPasswordResetEmail (Firebase gửi email đặt lại)
 *  - "Đăng ký"                       -> màn Đăng ký (pages/register.js)
 *  - Đăng nhập Google (chỉ trên trình duyệt)
 * Ngoài ra vẫn đăng nhập được bằng TÊN ĐĂNG NHẬP + mật khẩu của hệ thống (tài khoản mẫu chu / quanly / nhanvien)
 *  -> POST /api/auth/login. Ô đầu tiên có chữ "@" thì coi là email (Firebase), không có thì là tên đăng nhập.
 *  - App Android: nhập địa chỉ máy chủ, bấm "Kiểm tra" gọi GET /api/health
 */
import { IS_NATIVE } from '../config.js';
import { h } from '../core/dom.js';
import { navigate } from '../core/router.js';
import { appState } from '../core/store.js';
import { authRepo, settingsRepo } from '../data/repositories.js';
import { session } from '../data/session.js';
import { canUseGoogleSignIn, emailSignIn, googleSignIn, isFirebaseConfigured, sendResetEmail } from '../firebase/firebase.js';
import { field, formSheet, toast } from '../ui/components.js';
import { icon } from '../ui/icons.js';

const DEMO = [['chu', 'chu123', 'Chủ quán'], ['quanly', 'quanly123', 'Quản lý'], ['nhanvien', 'nhanvien123', 'Nhân viên']];

/** Đăng nhập xong (cách nào cũng vậy): lưu phiên, chào, về màn đầu tiên theo vai trò. */
export async function finishSignIn(auth) {
  await session.signIn(auth);
  toast('Xin chào, ' + auth.user.fullName + '!', 'ok');
  navigate('/');
}

export function render(ctx) {
  const shop = appState.get().shop;
  const firebaseOn = isFirebaseConfigured();
  const user = h('input', { id: 'username', name: 'username', type: 'text', inputmode: 'email', autocomplete: 'username',
    autocapitalize: 'none', spellcheck: 'false', placeholder: firebaseOn ? 'ban@gmail.com hoặc nhanvien' : 'nhanvien' });
  const pass = h('input', { id: 'password', name: 'password', type: 'password', autocomplete: 'current-password' });
  const err = h('p', { class: 'form-error', id: 'login-error', role: 'alert' },
    ctx.query.expired ? 'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.' : '');
  const btn = h('button', { class: 'btn btn-primary btn-lg btn-block', id: 'btn-login', type: 'submit' }, 'Đăng nhập');

  const forgot = h('button', { class: 'st-link st-forgot', id: 'forgot-link', type: 'button',
    onclick: () => forgotSheet(user.value.includes('@') ? user.value.trim() : '') }, 'Quên mật khẩu?');

  const form = h('form', { class: 'form', id: 'login-form', novalidate: true },
    field(firebaseOn ? 'Email hoặc tên đăng nhập' : 'Tên đăng nhập', user), field('Mật khẩu', pass), forgot, err, btn);
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const id = user.value.trim();
    if (!id || !pass.value) { err.textContent = 'Vui lòng nhập email (hoặc tên đăng nhập) và mật khẩu.'; return; }
    err.textContent = '';
    btn.disabled = true;
    btn.textContent = 'Đang đăng nhập…';
    try {
      // Có "@" -> đăng nhập bằng Firebase Authentication; không có -> tên đăng nhập của hệ thống
      const auth = id.includes('@') && firebaseOn
        ? await authRepo.firebase(await emailSignIn(id, pass.value))
        : await authRepo.login(id, pass.value);
      await finishSignIn(auth);
    } catch (ex) {
      err.textContent = ex.message;
      btn.disabled = false;
      btn.textContent = 'Đăng nhập';
    }
  });

  // Đăng nhập Google qua Firebase (chỉ trên trình duyệt: WebView của app Android chặn cửa sổ Google)
  const google = canUseGoogleSignIn() ? h('button', {
    class: 'btn btn-ghost btn-lg btn-block', type: 'button',
    onclick: async (e) => {
      const b = e.currentTarget;
      b.disabled = true;
      try {
        await finishSignIn(await authRepo.firebase(await googleSignIn()));
      } catch (ex) {
        if (ex?.code !== 'auth/popup-closed-by-user') err.textContent = ex.message;
      } finally {
        b.disabled = false;
      }
    },
  }, h('strong', { style: { color: '#4285f4' } }, 'G'), 'Đăng nhập bằng Google') : null;

  const register = firebaseOn
    ? h('p', { class: 'st-register' }, 'Chưa có tài khoản? ',
      h('button', { class: 'st-link', id: 'register-link', type: 'button', onclick: () => navigate('/register') }, 'Đăng ký'))
    : null;

  // Bấm nhanh tài khoản mẫu (đồ án demo)
  const demo = h('div', { class: 'st-chips', 'aria-label': 'Tài khoản mẫu' }, DEMO.map(([u, p, label]) =>
    h('button', { class: 'st-chip', type: 'button', onclick: () => { user.value = u; pass.value = p; btn.focus(); } }, label)));

  return h('div', { class: 'st-login', id: 'login-screen' },
    h('div', { class: 'st-login-brand' },
      h('span', { class: 'logo' }, icon('coffee', 28)),
      h('h1', null, shop?.name || 'AICF Coffee'),
      h('p', null, 'Đăng nhập để bắt đầu ca làm việc')),
    h('div', { class: 'card track-card' }, form, google ? h('div', { class: 'st-or' }, 'hoặc') : null, google, register),
    h('div', { class: 'st-demo' }, h('p', { class: 'note' }, 'Tài khoản mẫu (bấm để điền):'), demo),
    IS_NATIVE ? h('div', { class: 'st-login-links' },
      h('button', { class: 'st-link', type: 'button', onclick: serverSheet }, 'Địa chỉ máy chủ')) : null);
}

/** QUÊN MẬT KHẨU: nhập email -> Firebase gửi email có liên kết đặt lại mật khẩu. */
export function forgotSheet(email = '') {
  if (!isFirebaseConfigured()) {
    toast('Tài khoản không có email: nhờ chủ quán cấp lại mật khẩu ở mục Nhân viên.', 'error');
    return;
  }
  formSheet({
    title: 'Quên mật khẩu',
    fields: [{ name: 'email', label: 'Email đã đăng ký', type: 'email', required: true,
      hint: 'Firebase sẽ gửi email có liên kết để bạn đặt mật khẩu mới. Tài khoản không có email (vd. nhanvien) thì nhờ chủ quán cấp lại.' }],
    initial: { email },
    submitText: 'Gửi email đặt lại mật khẩu',
    onSubmit: async ({ email: to }) => {
      await sendResetEmail(to.trim());
      toast('Đã gửi email đặt lại mật khẩu tới ' + to.trim() + '. Mở hộp thư (cả mục Spam / Quảng cáo) và bấm vào liên kết.', 'ok');
    },
  });
}

/** App Android: đổi địa chỉ máy chủ (máy ảo: http://10.0.2.2:8090, điện thoại thật: IP máy tính trong cùng Wi-Fi). */
export function serverSheet() {
  formSheet({
    title: 'Địa chỉ máy chủ',
    fields: [{ name: 'url', label: 'URL máy chủ', type: 'url', required: true,
      hint: 'Máy ảo Android: http://10.0.2.2:8090 · Điện thoại thật: http://<IP máy tính>:8090' }],
    initial: { url: session.serverUrl() },
    submitText: 'Kiểm tra & lưu',
    onSubmit: async ({ url }) => {
      await session.setServerUrl(url);
      await settingsRepo.health();
      appState.set({ shop: await settingsRepo.shop().catch(() => null) });
    },
    success: 'Kết nối máy chủ thành công',
  });
}
