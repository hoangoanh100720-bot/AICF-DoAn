import { IS_NATIVE, UNREAD_POLL_MS } from './config.js';
import { h, mount } from './core/dom.js';
import { can, initials, ROLE_LABEL } from './core/format.js';
import { Router } from './core/router.js';
import { appState } from './core/store.js';
import { initLocalDb } from './data/local-db.js';
import { notificationRepo, settingsRepo, userRepo } from './data/repositories.js';
import { session } from './data/session.js';
import { closeAllSheets, closeTopSheet, errorState, setBackAction } from './ui/components.js';
import { icon } from './ui/icons.js';

const perm = (...perms) => (user) => can(user, ...perms);

const VIEWS = [
  { id: 'dashboard', path: '/dashboard', title: 'Tổng quan', icon: 'home', allow: perm('STATS_VIEW'), load: () => import('./pages/dashboard.js') },
  { id: 'tables', path: '/tables', title: 'Bàn', icon: 'grid', allow: perm('ORDER'), load: () => import('./pages/tables.js') },
  { id: 'kitchen', path: '/kitchen', title: 'Pha chế', icon: 'coffee', allow: perm('KITCHEN'), load: () => import('./pages/kitchen.js') },
  { id: 'history', path: '/history', title: 'Đơn hàng', icon: 'clipboard', allow: perm('ORDER', 'STATS_VIEW'), load: () => import('./pages/history.js') },
  { id: 'shift', path: '/shift', title: 'Ca & két', icon: 'dollar', allow: perm('SHIFT_OPEN', 'SHIFT_MANAGE'), load: () => import('./pages/shift.js') },
  { id: 'attendance', path: '/attendance', title: 'Chấm công', icon: 'clock', allow: perm('ATTENDANCE', 'HR_MANAGE'), load: () => import('./pages/attendance.js') },
  { id: 'hr', path: '/hr', title: 'Lịch ca & đơn', icon: 'calendar', allow: perm('ATTENDANCE', 'HR_MANAGE'), load: () => import('./pages/hr.js') },
  { id: 'chat', path: '/chat', title: 'Trợ lý AI', icon: 'chat', allow: perm('AI_CHAT'), load: () => import('./pages/chat.js') },
  { id: 'manage', path: '/manage', title: 'Thực đơn & bàn', icon: 'book', allow: perm('MENU_MANAGE'), load: () => import('./pages/manage.js') },
  { id: 'inventory', path: '/inventory', title: 'Kho nguyên liệu', icon: 'bag', allow: perm('INVENTORY_MANAGE'), load: () => import('./pages/inventory.js') },
  { id: 'staff', path: '/staff', title: 'Nhân viên', icon: 'users', allow: perm('USER_MANAGE'), load: () => import('./pages/staff.js') },
  { id: 'permissions', path: '/permissions', title: 'Phân quyền', icon: 'shield', allow: (u) => u?.role === 'ADMIN', load: () => import('./pages/permissions.js') },
  { id: 'settings', path: '/settings', title: 'Cài đặt quán & AI', icon: 'settings', allow: perm('SETTINGS'), load: () => import('./pages/settings.js') },
  { id: 'notifications', path: '/notifications', title: 'Thông báo', icon: 'bell', nav: false, load: () => import('./pages/notifications.js') },
  { id: 'more', path: '/more', title: 'Thêm', icon: 'more', nav: false, load: () => import('./pages/more.js') },
];

const routes = [
  { path: '/login', load: () => import('./pages/login.js'), guestOnly: true, bare: true },
  { path: '/register', load: () => import('./pages/register.js'), guestOnly: true, bare: true },
  ...VIEWS.map((v) => ({ path: v.path, load: v.load, auth: true, allow: v.allow, view: v.id })),
];

const allowed = (user) => VIEWS.filter((v) => user && (!v.allow || v.allow(user)));
const navViews = (user) => allowed(user).filter((v) => v.nav !== false);

const homeFor = (user) => {
  if (!user) return '/login';
  if (can(user, 'KITCHEN') && !can(user, 'PAYMENT') && !can(user, 'STATS_VIEW')) return '/kitchen';
  return navViews(user)[0]?.path || '/more';
};

const barViews = (user) => { const all = navViews(user); return all.slice(0, all.length > 5 ? 4 : 5); };

export const moreViews = (user) => navViews(user).slice(barViews(user).length);

let moves = 0;
function backFor(route, user) {
  if (!user || route.bare || route.view === 'more' || barViews(user).some((v) => v.id === route.view)) return null;
  const fallback = moreViews(user).some((v) => v.id === route.view) ? '/more' : homeFor(user);
  const canGoBack = moves > 1;
  return () => { if (canGoBack) history.back(); else location.hash = fallback; };
}

const header = document.getElementById('header');
const tabbar = document.getElementById('tabbar');
const main = document.getElementById('view');
let current = { view: null, bare: true };

function renderHeader() {
  const { user, shop, unread } = appState.get();
  if (!user) return;
  const open = shop?.openNow;
  mount(header,
    h('span', { class: 'logo sm' }, icon('coffee', 16)),
    h('strong', { class: 'st-shop' }, shop?.name || 'AICF Coffee'),
    open == null ? h('span', { class: 'st-pill' }, ROLE_LABEL[user.role])
      : h('span', { class: 'st-pill ' + (open ? 'ok' : 'warn') }, open ? '● Đang mở cửa' : '○ Ngoài giờ mở cửa'),
    h('a', { class: 'st-bell', href: '#/notifications', 'aria-label': 'Thông báo' + (unread ? ` (${unread} chưa đọc)` : '') },
      icon('bell', 22), unread > 0 ? h('span', { class: 'st-badge' }, unread > 9 ? '9+' : unread) : null),
    h('a', { class: 'st-avatar', href: '#/more', 'aria-label': 'Tài khoản' }, initials(user.fullName)));
}

function renderTabs() {
  const user = appState.get().user;
  if (!user) return;
  const onBar = barViews(user);
  const hasMore = navViews(user).length > onBar.length;
  const activeId = onBar.some((v) => v.id === current.view) ? current.view : 'more';
  const btn = (id, path, title, iconName) => h('a', {
    class: 'st-nav-btn' + (id === activeId ? ' active' : ''), href: '#' + path, 'data-tab': id,
    'aria-current': id === activeId ? 'page' : null,
  }, icon(iconName, 22), h('span', null, title));
  mount(tabbar, onBar.map((v) => btn(v.id, v.path, v.title, v.icon)),
    btn('more', '/more', hasMore ? 'Thêm' : 'Tôi', hasMore ? 'more' : 'user'));
}

function renderShell() {
  const show = !current.bare && !!appState.get().user;
  header.hidden = !show;
  tabbar.hidden = !show;
  if (show) {
    renderHeader();
    renderTabs();
  }
}

const router = new Router({
  outlet: main,
  routes,
  getUser: () => appState.get().user,
  homeFor,
  onChange: (route) => {
    closeAllSheets();
    moves++;
    current = { view: route.view || null, bare: !!route.bare };
    setBackAction(backFor(route, appState.get().user));
    renderShell();
  },
  renderError: (err) => errorState(err, () => router.resolve()),
});

async function refreshUnread() {
  if (!appState.get().user || document.hidden) return;
  try {
    const { unread } = await notificationRepo.unreadCount();
    if (unread !== appState.get().unread) appState.set({ unread });
  } catch { /* mất mạng: bỏ qua */ }
}

async function refreshShop() {
  try {
    appState.set({ shop: await settingsRepo.shop() });
  } catch { /* mất mạng: giữ thông tin cũ */ }
}

async function refreshMe() {
  if (!appState.get().user || document.hidden) return;
  try {
    const me = await userRepo.me();
    if (JSON.stringify(me) !== JSON.stringify(appState.get().user)) await session.setUser(me);
  } catch { /* mất mạng: dùng thông tin đã lưu */ }
}

async function start() {
  await initLocalDb();
  await session.load();
  // Phiên cũ (đăng nhập trước khi có phân quyền) chưa có danh sách quyền -> chờ lấy xong mới vẽ;
  // đã có thì vẽ ngay bằng quyền đã lưu, tải lại ở nền (mất mạng không làm app mở chậm)
  if (appState.get().user && !appState.get().user.permissions) await refreshMe();
  else refreshMe();

  let lastUser = appState.get().user;
  const permKey = (u) => (u ? u.role + ':' + (u.permissions || []).join(',') : '');
  appState.subscribe((s) => {
    renderShell();
    if (s.user !== lastUser) {
      const permsChanged = lastUser && s.user && permKey(lastUser) !== permKey(s.user);
      lastUser = s.user;
      if (s.user) refreshUnread();
      if (permsChanged) router.resolve();
    }
  });

  router.resolve();
  refreshShop();
  refreshUnread();
  setInterval(refreshUnread, UNREAD_POLL_MS);
  setInterval(refreshShop, 5 * 60_000);
  document.addEventListener('visibilitychange', refreshUnread);
  document.addEventListener('visibilitychange', refreshMe);

  if ('serviceWorker' in navigator && !IS_NATIVE && window.isSecureContext) {
    navigator.serviceWorker.register('sw.js').catch((e) => console.warn('Không đăng ký được service worker', e));
  }
  window.Capacitor?.Plugins?.App?.addListener('backButton', ({ canGoBack }) => {
    if (closeTopSheet()) return;
    if (canGoBack && location.hash !== '#' + homeFor(appState.get().user)) history.back();
    else window.Capacitor.Plugins.App.minimizeApp();
  });
}

start();
