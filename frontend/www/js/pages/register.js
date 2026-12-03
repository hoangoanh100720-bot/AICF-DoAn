/**
 * MÀN HÌNH ĐĂNG KÝ TÀI KHOẢN - dùng GOOGLE FIREBASE AUTHENTICATION.
 *
 *   1. Kiểm tra dữ liệu ngay trên máy (họ tên, email, mật khẩu >= 6 ký tự, nhập lại khớp).
 *   2. Firebase createUserWithEmailAndPassword: Firebase lưu email + mật khẩu (mật khẩu KHÔNG gửi lên backend).
 *   3. Gửi ID token + họ tên lên POST /api/auth/register -> backend tạo tài khoản Nhân viên, trả JWT.
 *   4. Vào app luôn. Chủ quán / quản lý nhận thông báo "Tài khoản mới đăng ký" (khóa được ở mục Nhân viên).
 */
import { h } from '../core/dom.js';
import { navigate } from '../core/router.js';
import { authRepo } from '../data/repositories.js';
import { emailSignUp, isFirebaseConfigured } from '../firebase/firebase.js';
import { field, passwordBox } from '../ui/components.js';
import { icon } from '../ui/icons.js';
import { finishSignIn } from './login.js';

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Kiểm tra form đăng ký, trả về câu báo lỗi đầu tiên (hoặc '' nếu hợp lệ). Tách riêng để dễ kiểm thử. */
export function validateRegister({ fullName, email, password, confirm }) {
  if (!fullName.trim()) return 'Vui lòng nhập họ tên';
  if (!EMAIL_RE.test(email.trim())) return 'Email không hợp lệ';
  if (password.length < 6) return 'Mật khẩu cần ít nhất 6 ký tự';
  if (password !== confirm) return 'Mật khẩu nhập lại không khớp';
  return '';
}

export function render() {
  const input = (id, attrs) => h('input', { id, name: id, ...attrs });
  const fullName = input('reg-name', { autocomplete: 'name', placeholder: 'Nguyễn Văn An' });
  const email = input('reg-email', { type: 'email', autocomplete: 'email', autocapitalize: 'none', spellcheck: 'false', placeholder: 'ban@gmail.com' });
  const phone = input('reg-phone', { type: 'tel', autocomplete: 'tel', placeholder: '0901 234 567' });
  const password = input('reg-password', { type: 'password', autocomplete: 'new-password', placeholder: 'Ít nhất 6 ký tự' });
  const confirm = input('reg-confirm', { type: 'password', autocomplete: 'new-password' });
  const err = h('p', { class: 'form-error', id: 'register-error', role: 'alert' });
  const btn = h('button', { class: 'btn btn-primary btn-lg btn-block', id: 'btn-register', type: 'submit' }, 'Đăng ký');

  const form = h('form', { class: 'form', id: 'register-form', novalidate: true },
    field('Họ và tên', fullName), field('Email', email), field('Số điện thoại (không bắt buộc)', phone),
    field('Mật khẩu', passwordBox(password)), field('Nhập lại mật khẩu', passwordBox(confirm)), err, btn);

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = { fullName: fullName.value, email: email.value, password: password.value, confirm: confirm.value };
    const problem = validateRegister(data);
    if (problem) { err.textContent = problem; return; }
    err.textContent = '';
    btn.disabled = true;
    btn.textContent = 'Đang đăng ký…';
    try {
      const idToken = await emailSignUp(data.email.trim(), data.password, data.fullName.trim());
      await finishSignIn(await authRepo.register(idToken, data.fullName.trim(), phone.value.trim() || null));
    } catch (ex) {
      err.textContent = ex.message;
      btn.disabled = false;
      btn.textContent = 'Đăng ký';
    }
  });

  return h('div', { class: 'st-login', id: 'register-screen' },
    h('div', { class: 'st-login-brand' },
      h('span', { class: 'logo' }, icon('user', 28)),
      h('h1', null, 'Đăng ký tài khoản'),
      h('p', null, 'Tài khoản mới có vai trò Nhân viên')),
    h('div', { class: 'card track-card' },
      isFirebaseConfigured() ? form : h('p', { class: 'form-error' }, 'Chưa cấu hình Firebase (js/firebase/firebase-config.js) nên chưa đăng ký được.'),
      h('p', { class: 'st-register' }, 'Đã có tài khoản? ',
        h('button', { class: 'st-link', id: 'login-link', type: 'button', onclick: () => navigate('/login') }, 'Đăng nhập'))));
}
