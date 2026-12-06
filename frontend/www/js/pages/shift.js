/**
 * CA LÀM & KÉT - KHỐI 9, TV2. Cả quán có tối đa 1 ca đang mở (giống quầy thu ngân có 1 két tiền).
 *
 *   Chưa mở ca : thu ngân đếm tiền lẻ trong két -> "Mở ca"             POST /api/shifts/open
 *                (chưa mở ca thì màn Thu tiền KHÔNG thu được tiền mặt - máy chủ trả 409 "Chưa mở ca")
 *   Đang mở ca : xem két phải có bao nhiêu (tự cộng bill tiền mặt)      GET  /api/shifts/current (204 = chưa mở ca)
 *                ghi "Thu thêm" / "Chi ra" ngoài bán hàng, bắt buộc lý do POST /api/shifts/current/entries
 *                "Đóng ca": nhập số tiền đếm được -> máy chủ chốt chênh lệch, lệch thì báo quản lý
 *                                                                    POST /api/shifts/current/close
 *   Lịch sử ca (quyền SHIFT_MANAGE): danh sách ca + chi tiết từng ca  GET  /api/shifts · GET /api/shifts/{id}
 *
 * Công thức (máy chủ tính, app chỉ hiện): két phải có = đầu ca + bán tiền mặt + thu thêm - chi ra;
 *                                          chênh lệch = tiền đếm được - két phải có (âm = thiếu).
 * Quyền: SHIFT_OPEN = mở / đóng ca, ghi thu chi; SHIFT_MANAGE = xem lịch sử mọi ca. Tự làm mới mỗi 30 giây.
 */
import { h, mount } from '../core/dom.js';
import { can, dateTime, money } from '../core/format.js';
import { appState } from '../core/store.js';
import { shiftRepo } from '../data/repositories.js';
import { emptyState, errorState, formSheet, pill, poll, sheet, spinner, toast, toolbar } from '../ui/components.js';
import { icon } from '../ui/icons.js';

/** Tem chênh lệch két: 0 = Khớp, âm = Thiếu, dương = Thừa. */
function diffPill(diff) {
  if (diff === null || diff === undefined) return pill('Đang mở', 'info');
  if (diff === 0) return pill('Khớp', 'ok');
  return diff < 0 ? pill('Thiếu ' + money(-diff), 'bad') : pill('Thừa ' + money(diff), 'warn');
}

/** 1 dòng thu / chi trong ca. */
const entryRow = (e) => h('div', { class: 'st-stock-row' },
  h('div', null,
    h('strong', null, (e.type === 'IN' ? '+' : '−') + money(e.amount) + ' · ' + e.reason),
    h('p', { class: 'note' }, e.createdByName + ' · ' + dateTime(e.createdAt))),
  pill(e.typeLabel, e.type === 'IN' ? 'ok' : 'warn'));

/** Ô số tiền: thẻ KPI nhỏ. */
const kpi = (label, value, note, hero = false) => h('div', { class: 'st-kpi' + (hero ? ' hero' : '') },
  h('span', null, label), h('strong', null, value), note ? h('small', null, note) : null);

export function render(ctx) {
  const me = appState.get().user;
  const canOpen = can(me, 'SHIFT_OPEN');
  const canManage = can(me, 'SHIFT_MANAGE');
  const box = h('div', null, spinner());
  const historyBox = canManage ? h('div', null, spinner()) : null;

  async function load() {
    try {
      const cur = await shiftRepo.current();   // null = chưa mở ca
      mount(box, cur ? openView(cur) : closedView());
    } catch (err) {
      mount(box, errorState(err, load));
    }
    if (canManage) loadHistory();
  }

  /* ------------------------------ Chưa mở ca ------------------------------ */

  function closedView() {
    return emptyState('dollar', 'Chưa mở ca',
      'Chưa mở ca thì không thu được tiền mặt (chuyển khoản vẫn thu được). Đếm tiền lẻ có sẵn trong két rồi bấm Mở ca.',
      canOpen ? h('button', { class: 'btn btn-primary', type: 'button', 'data-act': 'open-shift', onclick: openSheet },
        icon('plus', 18), 'Mở ca') : h('p', { class: 'note' }, 'Bạn không có quyền mở ca.'));
  }

  const openSheet = () => formSheet({
    title: 'Mở ca',
    fields: [
      { name: 'openingCash', label: 'Tiền đầu ca (đồng)', type: 'number', min: 0, required: true,
        hint: 'Tiền lẻ để sẵn trong két để thối cho khách' },
      { name: 'note', label: 'Ghi chú', placeholder: 'Ca sáng' },
    ],
    initial: { openingCash: 0 },
    submitText: 'Mở ca',
    success: 'Đã mở ca. Bắt đầu thu tiền mặt được rồi.',
    onSubmit: async (d) => { await shiftRepo.open(d.openingCash, d.note); load(); },
  });

  /* ------------------------------ Đang mở ca ------------------------------ */

  function openView(s) {
    const actions = canOpen ? h('div', { class: 'st-actions wrap' },
      h('button', { class: 'btn btn-ghost', type: 'button', 'data-act': 'cash-in', onclick: () => entrySheet('IN') }, icon('plus', 16), 'Thu thêm'),
      h('button', { class: 'btn btn-ghost', type: 'button', 'data-act': 'cash-out', onclick: () => entrySheet('OUT') }, icon('minus', 16), 'Chi ra'),
      h('button', { class: 'btn btn-danger wide', type: 'button', 'data-act': 'close-shift', onclick: () => closeSheet(s) }, icon('lock', 16), 'Đóng ca'))
      : null;
    return h('div', null,
      h('div', { class: 'card' },
        h('div', { class: 'st-card-row' }, h('strong', null, 'Ca đang mở'), pill('Đang mở', 'ok')),
        h('p', { class: 'note' }, 'Mở lúc ' + dateTime(s.openedAt) + ' bởi ' + s.openedByName + (s.note ? ' · ' + s.note : ''))),
      h('div', { class: 'st-kpis' },
        kpi('Két phải có', money(s.expectedCash), 'đầu ca + bán tiền mặt + thu thêm − chi ra', true),
        kpi('Tiền đầu ca', money(s.openingCash)),
        kpi('Bán tiền mặt', money(s.cashSales), 'bill thu tiền mặt trong ca'),
        kpi('Thu thêm', money(s.cashIn)),
        kpi('Chi ra', money(s.cashOut))),
      actions,
      h('div', { class: 'card' }, h('strong', null, 'Thu / chi trong ca'),
        s.entries.length ? s.entries.map(entryRow) : h('p', { class: 'note' }, 'Chưa có khoản thu / chi nào ngoài bán hàng.')));
  }

  /** Thu thêm (IN) / Chi ra (OUT) ngoài bán hàng: số tiền > 0 và bắt buộc lý do. */
  const entrySheet = (type) => formSheet({
    title: type === 'IN' ? 'Thu thêm vào két' : 'Chi tiền từ két',
    fields: [
      { name: 'amount', label: 'Số tiền (đồng)', type: 'number', min: 1, required: true },
      { name: 'reason', label: 'Lý do', required: true, placeholder: type === 'IN' ? 'Khách trả nợ' : 'Mua đá viên' },
    ],
    submitText: type === 'IN' ? 'Ghi khoản thu' : 'Ghi khoản chi',
    success: 'Đã ghi vào két',
    onSubmit: async (d) => { await shiftRepo.addEntry(type, d.amount, d.reason); load(); },
  });

  /** Đóng ca: nhập tiền đếm được; hiện ngay chênh lệch tạm tính để thu ngân đếm lại nếu lệch. */
  function closeSheet(s) {
    const preview = h('p', { class: 'st-change' });
    const sh = formSheet({
      title: 'Đóng ca',
      fields: [
        { name: 'countedCash', label: 'Tiền đếm được trong két (đồng)', type: 'number', min: 0, required: true,
          hint: 'Két phải có ' + money(s.expectedCash) + ' (máy chủ tính lại lúc bấm Đóng ca)' },
        { name: 'note', label: 'Ghi chú', placeholder: 'Vd: thối nhầm cho khách' },
      ],
      submitText: 'Đóng ca',
      kind: 'danger',
      extra: preview,
      onSubmit: async (d) => {
        const closed = await shiftRepo.close(d.countedCash, d.note);
        if (closed.difference === 0) toast('Đã đóng ca. Két khớp.', 'ok');
        else toast('Đã đóng ca. Két ' + (closed.difference < 0 ? 'THIẾU ' : 'THỪA ') + money(Math.abs(closed.difference))
          + ' - đã báo quản lý.', 'error');
        load();
      },
    });
    const input = sh.body.querySelector('input[name=countedCash]');
    input.addEventListener('input', () => {
      if (input.value === '') { mount(preview); preview.className = 'st-change'; return; }
      const diff = Number(input.value) - s.expectedCash;
      preview.className = 'st-change ' + (diff === 0 ? 'ok' : 'bad');
      mount(preview, diff === 0 ? 'Khớp két' : (diff < 0 ? 'Thiếu ' : 'Thừa ') + money(Math.abs(diff)));
    });
  }

  /* ------------------------------ Lịch sử ca (SHIFT_MANAGE) ------------------------------ */

  async function loadHistory() {
    let list;
    try {
      list = await shiftRepo.history(30);
    } catch (err) {
      mount(historyBox, errorState(err, loadHistory));
      return;
    }
    mount(historyBox, h('h2', null, 'Lịch sử ca'), list.length ? h('div', { class: 'st-cards' }, list.map((s) =>
      h('button', { class: 'st-card click', type: 'button', 'data-shift': s.id, onclick: () => detail(s.id) },
        h('div', { class: 'st-card-row' },
          h('strong', null, 'Ca #' + s.id + ' · ' + dateTime(s.openedAt)),
          diffPill(s.status === 'OPEN' ? null : s.difference)),
        h('p', { class: 'note' }, 'Mở: ' + s.openedByName + (s.closedByName ? ' · Đóng: ' + s.closedByName + ' ' + dateTime(s.closedAt) : '')),
        h('p', { class: 'note' }, 'Két phải có ' + money(s.expectedCash)
          + (s.countedCash !== null ? ' · Đếm được ' + money(s.countedCash) : ''))))) : emptyState('dollar', 'Chưa có ca nào'));
  }

  /** Chi tiết 1 ca: các con số đã chốt + mọi khoản thu / chi. */
  async function detail(id) {
    const sh = sheet({ title: 'Ca #' + id, body: spinner() });
    try {
      const s = await shiftRepo.get(id);
      const row = (k, v) => h('div', { class: 'st-card-row' }, h('span', { class: 'note' }, k), h('strong', null, v));
      mount(sh.body,
        row('Mở ca', dateTime(s.openedAt) + ' · ' + s.openedByName),
        s.closedAt ? row('Đóng ca', dateTime(s.closedAt) + ' · ' + s.closedByName) : null,
        row('Tiền đầu ca', money(s.openingCash)),
        row('Bán tiền mặt', money(s.cashSales)),
        row('Thu thêm', money(s.cashIn)),
        row('Chi ra', money(s.cashOut)),
        row('Két phải có', money(s.expectedCash)),
        s.countedCash !== null ? row('Đếm được', money(s.countedCash)) : null,
        h('div', { class: 'st-card-row' }, h('span', { class: 'note' }, 'Chênh lệch'), diffPill(s.status === 'OPEN' ? null : s.difference)),
        s.note ? h('p', { class: 'note' }, 'Ghi chú: ' + s.note) : null,
        h('h3', null, 'Thu / chi trong ca'),
        s.entries.length ? s.entries.map(entryRow) : h('p', { class: 'note' }, 'Không có.'));
    } catch (err) {
      mount(sh.body, errorState(err));
    }
  }

  const handle = poll(load, 30_000);
  ctx.onLeave(() => handle.stop());

  return h('section', { 'aria-label': 'Ca & két' },
    toolbar('Ca & két'),
    box,
    historyBox);
}
