// Chép thư viện Android của Capacitor từ node_modules (không có trên Git) vào android/capacitor-libs/ để clone về
// mở thẳng frontend/android là build được. Chạy lại (npm run android:libs) khi nâng cấp / thêm plugin Capacitor.
import { copyFileSync, existsSync, mkdirSync, readdirSync, rmSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const out = join(root, 'android', 'capacitor-libs');

const LIBS = {
  'capacitor-android': 'node_modules/@capacitor/android/capacitor',
  'capacitor-app': 'node_modules/@capacitor/app/android',
  'capacitor-push-notifications': 'node_modules/@capacitor/push-notifications/android',
  'capacitor-community-sqlite': 'node_modules/@capacitor-community/sqlite/android',
};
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
