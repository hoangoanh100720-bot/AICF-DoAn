/**
 * KHO NGUYÊN LIỆU (chủ quán / quản lý) - 3 thẻ:
 *  - Tồn kho: thẻ "AI gợi ý nhập hàng" (GET /api/ingredients/forecast: lượng dùng 7 ngày -> còn đủ mấy ngày,
 *    nên nhập bao nhiêu) + danh sách nguyên liệu; chạm 1 nguyên liệu để Nhập hàng / Kiểm kho / Sửa / Xóa / Xem lịch sử.
 *  - Công thức: chọn món -> sửa 1 phần dùng bao nhiêu nguyên liệu (PUT /api/products/{id}/recipe).
 *    Quầy pha chế bấm "Xong" là kho tự trừ theo công thức này.
 *  - Lịch sử: mọi lần xuất (pha món) / nhập hàng / kiểm kho.
 */
import { h, mount } from '../core/dom.js';
import { dateTime } from '../core/format.js';
import { ingredientRepo, productRepo, recipeRepo } from '../data/repositories.js';
import {
  confirmBox, emptyState, errorState, formSheet, pill, productThumb, sheet, spinner, toast, toastError, toolbar,
} from '../ui/components.js';
import { icon } from '../ui/icons.js';

/** 1500 -> "1.500", 0.5 -> "0,5" */
const qty = (v) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(v);
const STATUS = { OUT: ['Hết', 'bad'], LOW: ['Sắp hết', 'warn'] };

const INGREDIENT_FIELDS = (isNew) => [
  { name: 'name', label: 'Tên nguyên liệu', required: true, placeholder: 'Sữa đặc' },
  { name: 'unit', label: 'Đơn vị', required: true, placeholder: 'g, ml, quả, cái...' },
  isNew ? { name: 'stock', label: 'Tồn kho ban đầu', type: 'number', min: 0, step: 'any', required: true } : null,
  { name: 'minStock', label: 'Báo "sắp hết" khi còn dưới', type: 'number', min: 0, step: 'any', required: true,
    hint: 'Xuống dưới mức này, chủ quán và quản lý nhận thông báo' },
].filter(Boolean);

export function render(ctx) {
  const tabs = { stock: 'Tồn kho', recipes: 'Công thức', history: 'Lịch sử' };
  let current = tabs[ctx.query.tab] ? ctx.query.tab : 'stock';
  const seg = h('div', { class: 'st-seg' });
  const box = h('div');
  const draw = () => {
    mount(seg, Object.entries(tabs).map(([k, label]) => h('button', {
      class: 'st-seg-btn' + (k === current ? ' on' : ''), type: 'button', 'data-tab': k,
      onclick: () => { current = k; draw(); },
    }, label)));
    mount(box, current === 'stock' ? stockTab() : current === 'recipes' ? recipesTab() : historyTab());
  };
  draw();
  return h('section', { 'aria-label': 'Kho nguyên liệu' }, toolbar('Kho nguyên liệu'), seg, box);
}

/* ================================ Tồn kho ================================ */

function stockTab() {
  const box = h('div', null, spinner());
  async function load() {
    let list;
    let fc;
    try {
      [list, fc] = await Promise.all([ingredientRepo.list(), ingredientRepo.forecast()]);
    } catch (err) {
      mount(box, errorState(err, load));
      return;
    }
    const byId = new Map(fc.items.map((f) => [f.ingredientId, f]));
    const addBtn = h('button', { class: 'btn btn-primary btn-sm', type: 'button', 'data-act': 'add-ingredient', onclick: () => editSheet(null, load) },
      icon('plus', 16), 'Thêm nguyên liệu');
    if (!list.length) {
      mount(box, emptyState('book', 'Chưa có nguyên liệu nào', 'Thêm nguyên liệu rồi khai báo công thức món để kho tự trừ khi pha.', addBtn));
      return;
    }
    mount(box, forecastCard(fc),
      h('div', { class: 'st-toolbar' }, h('span', { class: 'note' }, list.length + ' nguyên liệu'), addBtn),
      h('div', { class: 'st-cards' }, list.map((i) => ingredientCard(i, byId.get(i.id), load))));
  }
  load();
  return box;
}

/** Thẻ "AI gợi ý nhập hàng": những nguyên liệu hết / sắp hết / nên nhập thêm. */
function forecastCard(fc) {
  const need = fc.items.filter((f) => f.status !== 'OK' || f.suggestImport > 0);
  return h('div', { class: 'card st-forecast', 'data-forecast': need.length },
    h('div', { class: 'st-card-row' }, h('strong', null, icon('chat', 18), ' AI gợi ý nhập hàng'),
      h('span', { class: 'note' }, 'theo lượng dùng ' + fc.basedOnDays + ' ngày qua')),
    need.length
      ? need.slice(0, 6).map((f) => h('div', { class: 'st-forecast-row' },
        h('div', { class: 'grow' },
          h('strong', null, f.name), ' ', pill(...(STATUS[f.status] || ['Nên nhập thêm', 'info'])),
          h('p', { class: 'note' }, 'Còn ' + qty(f.stock) + ' ' + f.unit
            + (f.daysLeft != null ? ' · đủ khoảng ' + qty(f.daysLeft) + ' ngày' : '')
            + (f.usedLast7Days ? ' · 7 ngày dùng ' + qty(f.usedLast7Days) + ' ' + f.unit : ''))),
        f.suggestImport > 0 ? h('span', { class: 'st-suggest' }, '+' + qty(f.suggestImport) + ' ' + f.unit) : null))
      : h('p', { class: 'note' }, 'Kho đang đủ dùng cho 7 ngày tới, chưa cần nhập thêm.'),
    h('p', { class: 'note' }, 'Có thể hỏi Trợ lý AI: "Nên nhập thêm nguyên liệu gì?"'));
}

function ingredientCard(i, f, reload) {
  const st = f && STATUS[f.status];
  const full = Math.max(i.minStock * 3, i.stock, 1);
  return h('button', { class: 'st-card click crud-item', type: 'button', 'data-ingredient': i.name, onclick: () => actionSheet(i, reload) },
    h('div', { class: 'crud-row' },
      h('div', { class: 'grow' },
        h('div', { class: 'st-card-row' }, h('strong', null, i.name), st ? pill(st[0], st[1]) : null),
        h('p', { class: 'note' }, 'Còn ', h('strong', null, qty(i.stock) + ' ' + i.unit),
          ' · báo khi dưới ' + qty(i.minStock) + ' · dùng trong ' + i.usedIn + ' món'),
        h('div', { class: 'st-meter' + (st ? ' ' + st[1] : '') },
          h('i', { style: { width: Math.max(2, Math.min(100, Math.round(100 * Math.max(0, i.stock) / full))) + '%' } }))),
      icon('chevron', 18)));
}

/** Chạm 1 nguyên liệu: chọn việc cần làm. */
function actionSheet(i, reload) {
  const sh = sheet({ title: i.name });
  const item = (ic, label, act, fn) => h('button', { class: 'st-menu-item', type: 'button', 'data-act': act, onclick: () => { sh.close(); fn(); } },
    icon(ic, 20), h('span', null, label), icon('chevron', 16));
  sh.body.append(
    h('p', { class: 'note' }, 'Tồn kho: ' + qty(i.stock) + ' ' + i.unit + ' · báo khi dưới ' + qty(i.minStock) + ' ' + i.unit),
    h('div', { class: 'st-menu' },
      item('plus', 'Nhập hàng', 'import', () => importSheet(i, reload)),
      item('check', 'Kiểm kho (nhập số đếm thực tế)', 'adjust', () => adjustSheet(i, reload)),
      item('edit', 'Sửa tên / đơn vị / mức báo', 'edit', () => editSheet(i, reload)),
      item('clipboard', 'Lịch sử xuất / nhập', 'history', () => historySheet(i)),
      h('button', { class: 'st-menu-item danger', type: 'button', 'data-act': 'delete', onclick: async () => {
        sh.close();
        if (!(await confirmBox({ title: 'Xóa nguyên liệu', message: 'Xóa "' + i.name + '"? Không thể hoàn tác.', okText: 'Xóa', danger: true }))) return;
        try {
          await ingredientRepo.remove(i.id);
          toast('Đã xóa ' + i.name, 'ok');
          reload();
        } catch (err) {
          toastError(err);   // 409: còn trong công thức món
        }
      } }, icon('trash', 20), h('span', null, 'Xóa nguyên liệu'))));
}

function importSheet(i, reload) {
  formSheet({
    title: 'Nhập hàng · ' + i.name,
    fields: [
      { name: 'quantity', label: 'Số lượng nhập (' + i.unit + ')', type: 'number', min: 0, step: 'any', required: true },
      { name: 'note', label: 'Ghi chú', placeholder: 'Mua ở đại lý...' },
    ],
    submitText: 'Nhập vào kho',
    onSubmit: async ({ quantity, note }) => {
      const r = await ingredientRepo.importStock(i.id, quantity, note);
      toast('Đã nhập ' + qty(quantity) + ' ' + i.unit + '. Tồn kho: ' + qty(r.stock) + ' ' + i.unit, 'ok');
      reload();
    },
  });
}

function adjustSheet(i, reload) {
  formSheet({
    title: 'Kiểm kho · ' + i.name,
    fields: [
      { name: 'actualStock', label: 'Số đếm được thực tế (' + i.unit + ')', type: 'number', min: 0, step: 'any', required: true,
        hint: 'Trên máy đang ghi ' + qty(i.stock) + ' ' + i.unit + '. Phần chênh lệch (hao hụt, đổ vỡ) được ghi vào lịch sử.' },
      { name: 'note', label: 'Lý do chênh lệch', placeholder: 'Đổ vỡ, hết hạn...' },
    ],
    initial: { actualStock: Math.max(0, i.stock) },
    submitText: 'Lưu số kiểm kho',
    onSubmit: async ({ actualStock, note }) => {
      await ingredientRepo.adjust(i.id, actualStock, note);
      toast('Đã cập nhật tồn kho ' + i.name, 'ok');
      reload();
    },
  });
}

function editSheet(i, reload) {
  formSheet({
    title: i ? 'Sửa nguyên liệu' : 'Thêm nguyên liệu',
    fields: INGREDIENT_FIELDS(!i),
    initial: i || { stock: 0, minStock: 0 },
    submitText: i ? 'Lưu thay đổi' : 'Thêm nguyên liệu',
    success: i ? 'Đã lưu thay đổi' : 'Đã thêm nguyên liệu',
    onSubmit: async (data) => {
      if (i) await ingredientRepo.update(i.id, data);
      else await ingredientRepo.create(data);
      reload();
    },
  });
}

/* ================================ Lịch sử ================================ */

function movementRow(m) {
  const plus = m.change > 0;
  return h('div', { class: 'st-move' },
    h('span', { class: 'st-move-qty ' + (plus ? 'ok' : 'bad') }, (plus ? '+' : '') + qty(m.change) + ' ' + m.unit),
    h('div', { class: 'grow' },
      h('strong', null, m.ingredientName), ' · ', m.reasonLabel,
      h('p', { class: 'note' }, [dateTime(m.createdAt), m.byName, m.orderCode, m.note].filter(Boolean).join(' · ')
        + ' · còn ' + qty(m.stockAfter))));
}

function historyTab() {
  const box = h('div', null, spinner());
  ingredientRepo.movements(null, 100)
    .then((rows) => mount(box, rows.length
      ? h('div', { class: 'card st-moves' }, rows.map(movementRow))
      : emptyState('clipboard', 'Chưa có lần xuất / nhập nào', 'Khi quầy bấm "Xong", kho tự trừ nguyên liệu theo công thức.')))
    .catch((err) => mount(box, errorState(err, () => mount(box, historyTab()))));
  return box;
}

function historySheet(i) {
  const sh = sheet({ title: 'Lịch sử · ' + i.name, full: true });
  sh.body.append(spinner());
  ingredientRepo.movements(i.id, 100)
    .then((rows) => mount(sh.body, rows.length ? h('div', { class: 'st-moves' }, rows.map(movementRow)) : h('p', { class: 'note' }, 'Chưa có lần xuất / nhập nào.')))
    .catch((err) => mount(sh.body, errorState(err)));
}

/* ================================ Công thức ================================ */

function recipesTab() {
  const box = h('div', null, spinner());
  async function load() {
    try {
      const { items } = await productRepo.menu();
      mount(box,
        h('p', { class: 'note' }, 'Khai báo 1 phần món dùng bao nhiêu nguyên liệu. Quầy bấm "Xong" là kho tự trừ theo công thức.'),
        h('div', { class: 'st-cards' }, items.map((p) => h('button', {
          class: 'st-card click crud-item', type: 'button', 'data-recipe': p.name, onclick: () => recipeSheet(p),
        }, h('div', { class: 'crud-row' }, h('div', { class: 'crud-thumb' }, productThumb(p)),
          h('div', { class: 'grow' }, h('strong', null, p.name), h('p', { class: 'note' }, p.categoryName)), icon('chevron', 18))))));
    } catch (err) {
      mount(box, errorState(err, load));
    }
  }
  load();
  return box;
}

/** Sửa công thức 1 món: mỗi dòng = chọn nguyên liệu + lượng dùng cho 1 phần. */
async function recipeSheet(p) {
  let recipe;
  let all;
  try {
    [recipe, all] = await Promise.all([recipeRepo.get(p.id), ingredientRepo.list()]);
  } catch (err) {
    return toastError(err);
  }
  const sh = sheet({ title: 'Công thức · ' + p.name, full: true });
  const rows = h('div', { class: 'st-recipe' });
  const unitOf = (id) => all.find((x) => String(x.id) === String(id))?.unit || '';
  const addRow = (line) => {
    const sel = h('select', { class: 'st-select', 'aria-label': 'Nguyên liệu' },
      h('option', { value: '' }, '— Chọn nguyên liệu —'),
      all.map((x) => h('option', { value: x.id, selected: line && x.id === line.ingredientId }, x.name)));
    const unit = h('span', { class: 'note st-recipe-unit' }, line ? line.unit : '');
    const amount = h('input', { type: 'number', min: 0, step: 'any', inputmode: 'decimal', value: line ? line.quantity : '', 'aria-label': 'Lượng dùng', placeholder: 'Lượng' });
    sel.addEventListener('change', () => { unit.textContent = unitOf(sel.value); });
    const row = h('div', { class: 'st-recipe-row' }, sel, amount, unit,
      h('button', { class: 'icon-btn', type: 'button', 'aria-label': 'Bỏ dòng này', onclick: () => row.remove() }, icon('x', 18)));
    rows.append(row);
  };
  recipe.lines.forEach(addRow);
  if (!recipe.lines.length) addRow(null);
  const err = h('p', { class: 'form-error', role: 'alert' });
  sh.body.append(
    h('p', { class: 'note' }, 'Lượng nguyên liệu cho 1 phần ' + p.name + '. Để trống hết = món không trừ kho.'),
    rows,
    h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'add-line', onclick: () => addRow(null) }, icon('plus', 16), 'Thêm nguyên liệu'),
    err);
  const save = h('button', { class: 'btn btn-primary btn-lg btn-block', type: 'button', 'data-act': 'save-recipe' }, 'Lưu công thức');
  save.addEventListener('click', async () => {
    const lines = [...rows.children].map((r) => ({ ingredientId: Number(r.querySelector('select').value), quantity: Number(r.querySelector('input').value) }))
      .filter((l) => l.ingredientId || l.quantity);
    if (lines.some((l) => !l.ingredientId || !(l.quantity > 0))) { err.textContent = 'Mỗi dòng cần chọn nguyên liệu và nhập lượng lớn hơn 0.'; return; }
    err.textContent = '';
    save.disabled = true;
    try {
      await recipeRepo.set(p.id, lines);
      sh.close();
      toast('Đã lưu công thức ' + p.name, 'ok');
    } catch (ex) {
      err.textContent = ex.message;
      save.disabled = false;
    }
  });
  sh.setFooter(save);
}
