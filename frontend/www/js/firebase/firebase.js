import { IS_NATIVE } from '../config.js';
import { FIREBASE_SDK_VERSION, firebaseConfig } from './firebase-config.js';

const CDN = `https://www.gstatic.com/firebasejs/${FIREBASE_SDK_VERSION}`;
let appPromise = null;

export const isFirebaseConfigured = () => !!firebaseConfig.apiKey && !!firebaseConfig.projectId;

/** Đăng nhập Google chạy được ở PWA/trình duyệt. (Trong app Android, cửa sổ Google bị WebView chặn.) */
export const canUseGoogleSignIn = () => isFirebaseConfigured() && !IS_NATIVE;

async function firebaseApp() {
  if (!isFirebaseConfigured()) throw new Error('Chưa cấu hình Firebase (js/firebase/firebase-config.js)');
  if (!appPromise) {
    appPromise = import(`${CDN}/firebase-app.js`).then(({ initializeApp }) => initializeApp(firebaseConfig));
  }
  return appPromise;
}

async function firebaseAuth() {
  const app = await firebaseApp();
  const sdk = await import(`${CDN}/firebase-auth.js`);
  const auth = sdk.getAuth(app);
  auth.languageCode = 'vi';
  return { auth, sdk };
}

const ERRORS = {
  'auth/invalid-email': 'Email không hợp lệ',
  'auth/missing-email': 'Vui lòng nhập email',
  'auth/missing-password': 'Vui lòng nhập mật khẩu',
  'auth/email-already-in-use': 'Email này đã được đăng ký, hãy đăng nhập hoặc bấm Quên mật khẩu',
  'auth/weak-password': 'Mật khẩu quá yếu, cần ít nhất 6 ký tự',
  'auth/invalid-credential': 'Sai email hoặc mật khẩu',
  'auth/invalid-login-credentials': 'Sai email hoặc mật khẩu',
  'auth/wrong-password': 'Sai email hoặc mật khẩu',
  'auth/user-not-found': 'Sai email hoặc mật khẩu',
  'auth/user-disabled': 'Tài khoản Firebase này đã bị khóa',
  'auth/too-many-requests': 'Thử sai quá nhiều lần, vui lòng đợi vài phút rồi thử lại',
  'auth/network-request-failed': 'Không kết nối được Firebase, kiểm tra Internet',
  'auth/operation-not-allowed': 'Dự án Firebase chưa bật đăng nhập Email/Mật khẩu (Firebase Console > Authentication > Sign-in method)',
};

function friendly(e) {
  const msg = ERRORS[e?.code] || (e?.code ? 'Lỗi Firebase: ' + e.code : e?.message || 'Lỗi không xác định');
  return Object.assign(new Error(msg), { code: e?.code });
}

export async function emailSignUp(email, password, fullName) {
  const { auth, sdk } = await firebaseAuth();
  try {
    const cred = await sdk.createUserWithEmailAndPassword(auth, email, password);
    await sdk.updateProfile(cred.user, { displayName: fullName }).catch(() => {});
    return cred.user.getIdToken();
  } catch (e) {
    if (e?.code === 'auth/email-already-in-use') {
      try {
        const cred = await sdk.signInWithEmailAndPassword(auth, email, password);
        return cred.user.getIdToken();
      } catch { /* mật khẩu khác -> báo email đã được đăng ký */ }
    }
    throw friendly(e);
  }
}

export async function emailSignIn(email, password) {
  const { auth, sdk } = await firebaseAuth();
  try {
    const cred = await sdk.signInWithEmailAndPassword(auth, email, password);
    return cred.user.getIdToken();
  } catch (e) {
    throw friendly(e);
  }
}

// Firebase báo thành công cả khi email chưa có tài khoản (để không lộ email nào đã đăng ký).
export async function sendResetEmail(email) {
  const { auth, sdk } = await firebaseAuth();
  try {
    await sdk.sendPasswordResetEmail(auth, email);
  } catch (e) {
    throw friendly(e);
  }
}

export async function googleSignIn() {
  const app = await firebaseApp();
  const { getAuth, GoogleAuthProvider, signInWithPopup } = await import(`${CDN}/firebase-auth.js`);
  const auth = getAuth(app);
  const result = await signInWithPopup(auth, new GoogleAuthProvider());
  return result.user.getIdToken();
}

export async function firebaseSignOut() {
  if (!appPromise) return;
  const { getAuth, signOut } = await import(`${CDN}/firebase-auth.js`);
  await signOut(getAuth(await appPromise)).catch(() => {});
}

export async function getWebPushToken(registration, vapidKey) {
  const app = await firebaseApp();
  const { getMessaging, getToken, isSupported } = await import(`${CDN}/firebase-messaging.js`);
  if (!(await isSupported())) throw new Error('Trình duyệt này không hỗ trợ thông báo đẩy');
  return getToken(getMessaging(app), { vapidKey, serviceWorkerRegistration: registration });
}

/** Nghe thông báo đến khi app ĐANG MỞ (lúc đó trình duyệt không tự hiện thông báo hệ thống). */
export async function onForegroundMessage(handler) {
  const app = await firebaseApp();
  const { getMessaging, onMessage } = await import(`${CDN}/firebase-messaging.js`);
  onMessage(getMessaging(app), handler);
}
