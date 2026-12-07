// Các khóa dưới đây là khóa CÔNG KHAI phía client (Firebase cho phép đưa vào app), không phải bí mật.
// Để trống apiKey: app vẫn chạy, chỉ tắt đăng nhập Google và thông báo đẩy.
export const firebaseConfig = {
  apiKey: 'AIzaSyBJWLgWAOQgMUS2v1Q_Sdy0zLbG4eAnSNc',
  authDomain: 'aicf-coffee-mobile.firebaseapp.com',
  projectId: 'aicf-coffee-mobile',
  storageBucket: 'aicf-coffee-mobile.firebasestorage.app',
  messagingSenderId: '710716423357',
  appId: '1:710716423357:web:d865fe5fffcf3002ee4bd4',
};

export const VAPID_KEY = 'BGhnhQBmEX6HBwkChaBmMul37xnTuwzXrOmAJa--5H-9oZZkkeH_VcaRgQchodozbC7mZMipjvnNo6DF9rngvQc';

// Chỉ bật khi đã có google-services.json, nếu không app Android lỗi khi đăng ký nhận thông báo.
export const NATIVE_PUSH_ENABLED = true;

export const FIREBASE_SDK_VERSION = '10.14.1';
