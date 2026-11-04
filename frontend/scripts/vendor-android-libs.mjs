/**
 * Chép thư viện Android của Capacitor (lõi + plugin) từ node_modules vào frontend/android/capacitor-libs/.
 *
 * Vì sao: dự án Android mặc định của Capacitor đọc các thư viện này trong node_modules (không có trên Git),
 * nên clone về mở bằng Android Studio sẽ lỗi. Chép sẵn vào android/ thì mở thẳng frontend/android là build được,
 * không cần cài Node.js.
 *
 * Chỉ cần chạy lại (npm run android:libs) khi nâng cấp / thêm plugin Capacitor.
 */
import { copyFileSync, existsSync, mkdirSync, readdirSync, rmSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const out = join(root, 'android', 'capacitor-libs');

// tên project Gradle -> thư mục android của gói npm
const LIBS = {
  'capacitor-android': 'node_modules/@capacitor/android/capacitor',
  'capacitor-app': 'node_modules/@capacitor/app/android',
  'capacitor-push-notifications': 'node_modules/@capacitor/push-notifications/android',
  'capacitor-community-sqlite': 'node_modules/@capacitor-community/sqlite/android',
};
// bỏ thư mục build, cấu hình IDE, mã kiểm thử của thư viện
const SKIP = new Set(['build', '.gradle', '.settings', '.classpath', '.project', 'android', 'test', 'androidTest']);

/** Chép thư mục, bỏ các tên trong SKIP (tự viết vì cpSync của Node trên Windows bỏ qua tham số filter). */
function copyDir(src, dest) {
  mkdirSync(dest, { recursive: true });
  for (const e of readdirSync(src, { withFileTypes: true })) {
    if (SKIP.has(e.name)) continue;
    const from = join(src, e.name);
    const to = join(dest, e.name);
    if (e.isDirectory()) copyDir(from, to);
    else copyFileSync(from, to);
  }
}

rmSync(out, { recursive: true, force: true });
for (const [name, rel] of Object.entries(LIBS)) {
  const src = join(root, rel);
  if (!existsSync(src)) throw new Error(`Không thấy ${rel} - hãy chạy "npm install" trước`);
  copyDir(src, join(out, name));
  console.log('đã chép', name, '<-', rel);
}
console.log('Xong:', readdirSync(out).join(', '));
