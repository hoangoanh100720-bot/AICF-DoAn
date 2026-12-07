import { IS_NATIVE } from '../config.js';
import { localDb } from '../data/local-db.js';
import { notificationRepo } from '../data/repositories.js';
import { toast } from '../ui/components.js';
import { getWebPushToken, isFirebaseConfigured, onForegroundMessage } from './firebase.js';
import { NATIVE_PUSH_ENABLED, VAPID_KEY } from './firebase-config.js';

export function pushAvailable() {
  if (IS_NATIVE) return NATIVE_PUSH_ENABLED && !!window.Capacitor?.Plugins?.PushNotifications;
  return isFirebaseConfigured() && !!VAPID_KEY && 'serviceWorker' in navigator && 'Notification' in window;
}

// Trên trình duyệt phải gọi từ thao tác của người dùng (bấm nút).
export async function enablePush(onOpenOrder) {
  if (!pushAvailable()) return false;
  return IS_NATIVE ? enableNative(onOpenOrder) : enableWeb();
}

export async function disablePush() {
  const token = await localDb.kvGet('push.token');
  if (token) {
    await notificationRepo.unregisterDevice(token).catch(() => {});
    await localDb.kvRemove('push.token');
  }
}

async function saveToken(token) {
  await notificationRepo.registerDevice(token);
  await localDb.kvSet('push.token', token);
}

async function enableNative(onOpenOrder) {
  const Push = window.Capacitor.Plugins.PushNotifications;
  let perm = await Push.checkPermissions();
  if (perm.receive === 'prompt' || perm.receive === 'prompt-with-rationale') perm = await Push.requestPermissions();
  if (perm.receive !== 'granted') {
    toast('Bạn chưa cho phép app gửi thông báo', 'error');
    return false;
  }
  await Push.removeAllListeners();
  Push.addListener('registration', (t) => saveToken(t.value).catch((e) => console.warn(e)));
  Push.addListener('registrationError', (e) => toast('Không đăng ký được thông báo: ' + (e.error || ''), 'error'));
  Push.addListener('pushNotificationReceived', (n) => toast(`${n.title || ''}: ${n.body || ''}`));
  Push.addListener('pushNotificationActionPerformed', (a) => {
    const id = a.notification?.data?.orderId;
    if (id) onOpenOrder(id);
  });
  await Push.register();
  return true;
}

async function enableWeb() {
  const permission = await Notification.requestPermission();
  if (permission !== 'granted') {
    toast('Bạn chưa cho phép trình duyệt gửi thông báo', 'error');
    return false;
  }
  const registration = await navigator.serviceWorker.ready;
  const token = await getWebPushToken(registration, VAPID_KEY);
  await saveToken(token);
  onForegroundMessage((payload) => {
    const n = payload.notification || {};
    toast(`${n.title || 'Thông báo'}: ${n.body || ''}`);
  });
  return true;
}
