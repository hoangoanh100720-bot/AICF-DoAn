/**
 * PHÂN QUYỀN (chỉ chủ quán) - KHỐI 2, TV1. Bảng tick 14 quyền x 6 vai trò, giống màn Phân quyền của AICF.
 *
 *   1. GET  /api/permissions          -> { perms: [{code, group, label}], roles: [{role, label, editable, perms}] }
 *   2. Chọn 1 vai trò ở hàng nút trên cùng -> các ô tick chia nhóm "Bán hàng", "Ca & két", "Nhân sự", "Quản lý", "Trợ lý AI".
 *   3. Bấm Lưu: PUT /api/permissions/{role} { perms: [...] } ghi lại TOÀN BỘ quyền của vai trò đó.
 *      Có hiệu lực ngay ở request tiếp theo (JwtAuthFilter nạp quyền mới mỗi request, không cần đăng nhập lại);
 *      app của nhân viên đổi menu khi gọi lại /api/users/me (lúc quay lại app - app.js refreshMe).
 *   4. "Khôi phục mặc định": POST /api/permissions/reset.
 * Chủ quán (ADMIN) luôn có mọi quyền: hiện tick sẵn và khóa, không sửa được.
 * Tick dở mà chuyển vai trò khác thì vẫn giữ (dấu • trên nút vai trò = có thay đổi chưa lưu).
 */
import { h, mount } from '../core/dom.js';
import { permissionRepo } from '../data/repositories.js';
import { confirmBox, errorState, pill, spinner, toast, toastError, toolbar } from '../ui/components.js';
import { icon } from '../ui/icons.js';

export function render() {
  const host = h('div', { class: 'st-perms' }, spinner());
  let matrix = null;          // dữ liệu máy chủ trả (bản ĐÃ LƯU)
  let current = 'MANAGER';    // vai trò đang xem
  const drafts = new Map();   // vai trò -> Set quyền đang tick (bản NHÁP, chưa lưu)

  const roleOf = (role) => matrix.roles.find((r) => r.role === role);
  const savedSet = (role) => new Set(roleOf(role).perms);
  const draftOf = (role) => {
    if (!drafts.has(role)) drafts.set(role, savedSet(role));
    return drafts.get(role);
  };
  /** Bản nháp khác bản đã lưu không (để bật nút Lưu và hiện dấu •). */
  const isDirty = (role) => {
    if (!drafts.has(role)) return false;
    const a = drafts.get(role);
    const b = savedSet(role);
    return a.size !== b.size || [...a].some((p) => !b.has(p));
  };

  async function load() {
    try {
      matrix = await permissionRepo.matrix();
      drafts.clear();
      draw();
    } catch (err) {
      mount(host, errorState(err, load));
    }
  }

  /** Gom quyền theo nhóm, giữ đúng thứ tự máy chủ trả. */
  function groups() {
    const out = [];
    for (const p of matrix.perms) {
      let g = out.find((x) => x.name === p.group);
      if (!g) out.push(g = { name: p.group, perms: [] });
      g.perms.push(p);
    }
    return out;
  }

  function draw() {
    const info = roleOf(current);
    const draft = draftOf(current);
    const locked = !info.editable;   // ADMIN

    const chips = h('div', { class: 'st-roles', role: 'tablist', 'aria-label': 'Vai trò' }, matrix.roles.map((r) =>
      h('button', {
        class: 'st-role-chip' + (r.role === current ? ' on' : ''), type: 'button', role: 'tab',
        'aria-selected': String(r.role === current), 'data-role': r.role,
        onclick: () => { current = r.role; draw(); },
      }, r.label + (isDirty(r.role) ? ' •' : ''))));

    const boxes = groups().map((g) => h('div', { class: 'card st-perm-group' },
      h('h3', null, g.name),
      g.perms.map((p) => {
        const input = h('input', {
          type: 'checkbox', checked: locked || draft.has(p.code), disabled: locked, 'data-perm': p.code,
          onchange: (e) => {
            if (e.target.checked) draft.add(p.code); else draft.delete(p.code);
            draw();
          },
        });
        return h('label', { class: 'st-perm-row' }, input,
          h('span', null, h('strong', null, p.label), h('small', null, p.code)));
      })));

    const dirty = isDirty(current);
    const saveBtn = h('button', {
      class: 'btn btn-primary', type: 'button', 'data-act': 'save-perms', disabled: locked || !dirty,
      onclick: () => save(saveBtn),
    }, icon('check', 18), 'Lưu quyền ' + info.label);
    const undoBtn = h('button', {
      class: 'btn btn-ghost', type: 'button', disabled: !dirty,
      onclick: () => { drafts.delete(current); draw(); },
    }, 'Bỏ thay đổi');

    mount(host,
      chips,
      h('p', { class: 'note' }, locked
        ? 'Chủ quán luôn có mọi quyền, không bỏ tick được.'
        : info.label + ': đang tick ' + draft.size + '/' + matrix.perms.length + ' quyền.',
      dirty ? ' ' : null, dirty ? pill('Chưa lưu', 'warn') : null),
      boxes,
      locked ? null : h('div', { class: 'st-actions' }, undoBtn, saveBtn));
  }

  /** Lưu quyền của vai trò đang xem; máy chủ trả lại bản đã lưu -> thay vào matrix. */
  async function save(btn) {
    btn.disabled = true;
    try {
      const saved = await permissionRepo.update(current, [...draftOf(current)]);
      matrix.roles = matrix.roles.map((r) => (r.role === saved.role ? saved : r));
      drafts.delete(current);
      toast('Đã lưu quyền ' + saved.label + '. Có hiệu lực ngay.', 'ok');
      draw();
    } catch (err) {
      toastError(err);
      btn.disabled = false;
    }
  }

  async function reset() {
    const ok = await confirmBox({
      title: 'Khôi phục mặc định?',
      message: 'Quyền của 5 vai trò (trừ chủ quán) trở về như lúc mới cài. Những gì đã tick tay sẽ mất.',
      okText: 'Khôi phục', danger: true,
    });
    if (!ok) return;
    try {
      matrix = await permissionRepo.reset();
      drafts.clear();
      toast('Đã khôi phục quyền mặc định', 'ok');
      draw();
    } catch (err) {
      toastError(err);
    }
  }

  load();
  return h('section', { 'aria-label': 'Phân quyền' },
    toolbar('Phân quyền', h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'reset-perms', onclick: reset },
      'Khôi phục mặc định')),
    h('p', { class: 'note' }, 'Tick quyền cho từng vai trò. Nhân viên thuộc vai trò đó thấy / dùng được chức năng tương ứng.'),
    host);
}
