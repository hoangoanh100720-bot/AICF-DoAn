export const IS_NATIVE = !!(window.Capacitor && typeof window.Capacitor.isNativePlatform === 'function'
  && window.Capacitor.isNativePlatform());

export const PLATFORM = IS_NATIVE ? (window.Capacitor.getPlatform() === 'ios' ? 'IOS' : 'ANDROID') : 'WEB';

// 10.0.2.2 = máy tính đang chạy máy ảo Android; điện thoại thật đổi ở màn Đăng nhập thành IP máy tính cùng Wi-Fi.
export const DEFAULT_SERVER_URL = IS_NATIVE ? 'http://10.0.2.2:8090' : '';

export const APP_NAME = 'AICF Coffee';

export const UNREAD_POLL_MS = 30_000;

export const BOARD_REFRESH_MS = 5_000;
