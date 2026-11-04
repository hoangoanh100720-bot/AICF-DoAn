/**
 * FIREBASE JS SDK (phía app) - tải ĐỘNG từ CDN của Google chỉ khi cần, nên app khởi động không bị chậm
 * và vẫn chạy khi chưa cấu hình Firebase.
 *
 * GOOGLE FIREBASE AUTHENTICATION - 3 chức năng chính (chạy cả PWA lẫn app Android):
 *   1. Đăng ký      : emailSignUp()   -> Firebase createUserWithEmailAndPassword -> ID token -> POST /api/auth/register
 *   2. Đăng nhập    : emailSignIn()   -> Firebase signInWithEmailAndPassword     -> ID token -> POST /api/auth/firebase
 *   3. Quên mật khẩu: sendResetEmail() -> Firebase sendPasswordResetEmail: Firebase GỬI EMAIL có liên kết đặt lại mật khẩu
 * Mật khẩu do Firebase giữ và kiểm tra; backend chỉ nhận ID token, kiểm tra bằng Firebase Admin SDK rồi cấp JWT.
 *
 * Thêm: đăng nhập Google (googleSignIn) - chỉ trên trình duyệt, vì WebView của app Android chặn cửa sổ Google.
 */
import { IS_NATIVE } from '../config.js';
import { FIREBASE_SDK_VERSION, firebaseConfig } from './firebase-config.js';

const CDN = `https://www.gstatic.com/firebasejs/${FIREBASE_SDK_VERSION}`;
let appPromise = null;

/** Đã điền cấu hình Firebase chưa. */
export const isFirebaseConfigured = () => !!firebaseConfig.apiKey && !!firebaseConfig.projectId;

/** Đăng nhập Google chạy được ở PWA/trình duyệt. (Trong app Android, cửa sổ Google bị WebView chặn.) */
export const canUseGoogleSignIn = () => isFirebaseConfigured() && !IS_NATIVE;

/** Khởi tạo FirebaseApp 1 lần. */
async function firebaseApp() {
  if (!isFirebaseConfigured()) throw new Error('Chưa cấu hình Firebase (js/firebase/firebase-config.js)');
  if (!appPromise) {
    appPromise = import(`${CDN}/firebase-app.js`).then(({ initializeApp }) => initializeApp(firebaseConfig));
  }
  return appPromise;
}

/** Firebase Auth đã khởi tạo + các hàm của SDK. Email gửi từ Firebase (đặt lại mật khẩu) dùng tiếng Việt. */
async function firebaseAuth() {
  const app = await firebaseApp();
  const sdk = await import(`${CDN}/firebase-auth.js`);
  const auth = sdk.getAuth(app);
  auth.languageCode = 'vi';
  return { auth, sdk };
}

/** Mã lỗi Firebase Auth -> câu tiếng Việt dễ hiểu. */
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

/** Đổi lỗi của Firebase thành Error có câu tiếng Việt (giữ lại mã lỗi ở .code). */
function friendly(e) {
  const msg = ERRORS[e?.code] || (e?.code ? 'Lỗi Firebase: ' + e.code : e?.message || 'Lỗi không xác định');
  return Object.assign(new Error(msg), { code: e?.code });
}

/**
 * 1. ĐĂNG KÝ: tạo tài khoản email + mật khẩu trên Firebase, ghi họ tên vào hồ sơ Firebase.
 * Email đã đăng ký trên Firebase nhưng chưa có trong app (lần trước bị ngắt giữa chừng) -> thử đăng nhập bằng
 * mật khẩu vừa nhập để hoàn tất đăng ký.
 * @returns {Promise<string>} Firebase ID token để gửi POST /api/auth/register
 */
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

/**
 * 2. ĐĂNG NHẬP bằng email + mật khẩu Firebase.
 * @returns {Promise<string>} Firebase ID token để gửi POST /api/auth/firebase
 */
export async function emailSignIn(email, password) {
  const { auth, sdk } = await firebaseAuth();
  try {
    const cred = await sdk.signInWithEmailAndPassword(auth, email, password);
    return cred.user.getIdToken();
  } catch (e) {
    throw friendly(e);
  }
}

/**
 * 3. QUÊN MẬT KHẨU: Firebase gửi email chứa liên kết đặt lại mật khẩu tới địa chỉ này.
 * (Để không lộ email nào đã đăng ký, Firebase báo thành công cả khi email chưa có tài khoản.)
 */
export async function sendResetEmail(email) {
  const { auth, sdk } = await firebaseAuth();
  try {
    await sdk.sendPasswordResetEmail(auth, email);
  } catch (e) {
    throw friendly(e);
  }
}

/**
 * Mở cửa sổ đăng nhập Google, trả về Firebase ID token để gửi cho backend.
 * @returns {Promise<string>}
 */
export async function googleSignIn() {
  const app = await firebaseApp();
  const { getAuth, GoogleAuthProvider, signInWithPopup } = await import(`${CDN}/firebase-auth.js`);
  const auth = getAuth(app);
  const result = await signInWithPopup(auth, new GoogleAuthProvider());
  return result.user.getIdToken();
}

/** Đăng xuất khỏi Firebase (nếu đã đăng nhập Google). */
export async function firebaseSignOut() {
  if (!appPromise) return;
  const { getAuth, signOut } = await import(`${CDN}/firebase-auth.js`);
  await signOut(getAuth(await appPromise)).catch(() => {});
}

/**
 * Lấy mã FCM của trình duyệt (Web Push) dùng service worker của app.
 * @param {ServiceWorkerRegistration} registration
 * @param {string} vapidKey
 */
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
