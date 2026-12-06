/**
 * LỊCH CA & ĐƠN TỪ - KHỐI 10, TV4. 3 thẻ:
 *
 *   Lịch ca (mọi người xem)        GET /api/hr/schedule?from=&to=   - xem theo tuần (thứ 2 -> chủ nhật), ca của mình có tem "Bạn"
 *     người có HR_MANAGE: "Xếp ca"   PUT /api/hr/schedule             (cùng người cùng ngày = sửa ca cũ)
 *                         chạm 1 ca -> sửa giờ / "Bỏ ca"  DELETE /api/hr/schedule/{id}
 *                         "Chép sang tuần sau"  POST /api/hr/schedule/copy-week (ngày đã có ca thì giữ nguyên)
 *   Đơn của tôi (ATTENDANCE)       GET /api/hr/requests/mine · POST /api/hr/requests · POST /api/hr/requests/{id}/cancel
 *     Xin nghỉ (LEAVE: từ ngày - đến ngày) hoặc tạm ứng (ADVANCE: số tiền); rút được khi chưa duyệt.
 *   Duyệt đơn (HR_MANAGE)          GET /api/hr/requests?status= · POST /api/hr/requests/{id}/decide
 *     Duyệt đơn nghỉ -> máy chủ bỏ các ca của người đó trong những ngày nghỉ; tạm ứng đã duyệt bị trừ vào thực lĩnh
 *     ở bảng công (màn Chấm công). Không tự duyệt đơn của chính mình (trừ chủ quán).
 */
import { h, mount } from '../core/dom.js';
import { can, dateTime, money, todayIso } from '../core/format.js';
import { appState } from '../core/store.js';
import { attendanceRepo, hrRepo } from '../data/repositories.js';
import {
  confirmBox, emptyState, errorState, formSheet, pill, reasonBox, spinner, toast, toastError, toolbar,
} from '../ui/components.js';
import { icon } from '../ui/icons.js';

const DOW = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
const REQ_STATUS = { PENDING: 'warn', APPROVED: 'ok', REJECTED: 'bad', CANCELLED: '' };

/* ------------------------------ Tiện ích ngày ------------------------------ */

/** Date -> "YYYY-MM-DD" theo giờ máy. */
const isoOf = (d) => new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
const addDays = (iso, n) => { const d = new Date(iso + 'T00:00:00'); d.setDate(d.getDate() + n); return isoOf(d); };
/** Thứ 2 của tuần chứa ngày iso. */
const mondayOf = (iso) => addDays(iso, -((new Date(iso + 'T00:00:00').getDay() + 6) % 7));
/** "2026-12-05" -> "05/12" */
const dm = (iso) => iso.slice(8, 10) + '/' + iso.slice(5, 7);
const hhmm = (t) => String(t || '').slice(0, 5);

/** Nội dung ngắn của 1 đơn: "Nghỉ 06/12 – 07/12" / "Tạm ứng 200.000đ". */
const what = (r) => (r.type === 'LEAVE'
  ? 'Nghỉ ' + dm(r.fromDate) + (r.toDate !== r.fromDate ? ' – ' + dm(r.toDate) : '')
  : 'Tạm ứng ' + money(r.amount));

export function render(ctx) {
  const me = appState.get().user;
  const isHr = can(me, 'HR_MANAGE');
  const canSelf = can(me, 'ATTENDANCE');
  const tabs = { schedule: 'Lịch ca' };
  if (canSelf) tabs.mine = 'Đơn của tôi';
  if (isHr) tabs.inbox = 'Duyệt đơn';
  let current = tabs[ctx.query.tab] ? ctx.query.tab : 'schedule';
  const seg = h('div', { class: 'st-seg' });
  const box = h('div');
  const draw = () => {
    mount(seg, Object.entries(tabs).map(([k, label]) => h('button', {
      class: 'st-seg-btn' + (k === current ? ' on' : ''), type: 'button', 'data-tab': k,
      onclick: () => { current = k; draw(); },
    }, label)));
    mount(box, current === 'schedule' ? scheduleTab(me, isHr) : current === 'mine' ? mineTab() : inboxTab(me));
  };
  draw();
  return h('section', { 'aria-label': 'Lịch ca & đơn' }, toolbar('Lịch ca & đơn'), seg, box);
}

/* ================================ Lịch ca ================================ */

function scheduleTab(me, isHr) {
  let from = mondayOf(todayIso());
  let people = null;   // danh sách nhân viên để xếp ca (lấy từ bảng công tháng - API của khối này)
  const label = h('strong');
  const list = h('div', null, spinner());

  async function load() {
    const to = addDays(from, 6);
    label.textContent = dm(from) + ' – ' + dm(to);
    let rows;
    try {
      rows = await hrRepo.schedule(from, to);
    } catch (err) {
      mount(list, errorState(err, load));
      return;
    }
    const days = Array.from({ length: 7 }, (_, i) => addDays(from, i));
    mount(list, days.map((d) => {
      const items = rows.filter((s) => s.workDate === d);
      const isToday = d === todayIso();
      return h('div', { class: 'card hr-day' + (isToday ? ' today' : ''), 'data-day': d },
        h('div', { class: 'st-card-row' },
          h('strong', null, DOW[new Date(d + 'T00:00:00').getDay()] + ' ' + dm(d) + (isToday ? ' · hôm nay' : '')),
          isHr ? h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'aria-label': 'Xếp ca ngày ' + dm(d),
            onclick: () => editSheet(null, d) }, icon('plus', 16)) : null),
        items.length ? items.map((s) => h(isHr ? 'button' : 'div', {
          class: 'st-stock-row' + (isHr ? ' hr-slot' : ''), type: isHr ? 'button' : null, 'data-schedule': s.id,
          onclick: isHr ? () => editSheet(s, d) : null,
        },
        h('div', null, h('strong', null, s.fullName), h('p', { class: 'note' }, s.roleLabel + (s.note ? ' · ' + s.note : ''))),
        h('div', { class: 'crud-pills' }, s.userId === me.id ? pill('Bạn', 'info') : null, pill(hhmm(s.startTime) + ' – ' + hhmm(s.endTime)))))
          : h('p', { class: 'note' }, 'Chưa xếp ca.'));
    }));
  }

  const staff = async () => {
    if (!people) people = (await attendanceRepo.month()).rows;
    return people;
  };

  /** Xếp ca mới (s = null) hoặc sửa / bỏ ca đã có. */
  async function editSheet(s, day) {
    let list;
    try {
      list = await staff();
    } catch (err) {
      toastError(err);
      return;
    }
    const fields = [
      s ? null : { name: 'userId', label: 'Nhân viên', type: 'select', required: true,
        options: list.map((p) => ({ value: p.userId, label: p.fullName + ' · ' + p.roleLabel })) },
      s ? null : { name: 'workDate', label: 'Ngày', type: 'date', required: true },
      { name: 'startTime', label: 'Giờ bắt đầu', type: 'time', required: true },
      { name: 'endTime', label: 'Giờ kết thúc', type: 'time', required: true },
      { name: 'note', label: 'Ghi chú', placeholder: 'Ca sáng' },
    ].filter(Boolean);
    let sh = null;
    const del = s ? h('button', { class: 'btn btn-ghost btn-block', type: 'button', 'data-act': 'delete-schedule',
      onclick: async () => {
        if (!(await confirmBox({ title: 'Bỏ ca này?', message: s.fullName + ' · ' + dm(s.workDate), okText: 'Bỏ ca', danger: true }))) return;
        try {
          await hrRepo.deleteSchedule(s.id);
          sh.close();
          toast('Đã bỏ ca', 'ok');
          load();
        } catch (err) {
          toastError(err);
        }
      } }, icon('trash', 16), 'Bỏ ca') : null;
    sh = formSheet({
      title: s ? s.fullName + ' · ' + dm(s.workDate) : 'Xếp ca',
      fields,
      initial: s ? { startTime: hhmm(s.startTime), endTime: hhmm(s.endTime), note: s.note } : { workDate: day, startTime: '07:00', endTime: '13:00' },
      submitText: s ? 'Lưu ca' : 'Xếp ca',
      success: s ? 'Đã sửa ca' : 'Đã xếp ca',
      extra: del,
      onSubmit: async (d) => {
        await hrRepo.saveSchedule({
          userId: s ? s.userId : Number(d.userId), workDate: s ? s.workDate : d.workDate,
          startTime: d.startTime, endTime: d.endTime, note: d.note,
        });
        load();
      },
    });
  }

  async function copyWeek() {
    const ok = await confirmBox({
      title: 'Chép lịch sang tuần sau?',
      message: 'Chép các ca của tuần ' + dm(from) + ' – ' + dm(addDays(from, 6)) + ' sang tuần ' + dm(addDays(from, 7)) + ' – '
        + dm(addDays(from, 13)) + '. Ngày ai đã có ca thì giữ nguyên.',
      okText: 'Chép lịch',
    });
    if (!ok) return;
    try {
      const r = await hrRepo.copyWeek(from);
      toast('Đã chép ' + r.copied + ' ca' + (r.skipped ? ', giữ nguyên ' + r.skipped + ' ca đã có' : ''), 'ok');
      from = addDays(from, 7);
      load();
    } catch (err) {
      toastError(err);
    }
  }

  const nav = h('div', { class: 'att-bar' },
    h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'prev-week', onclick: () => { from = addDays(from, -7); load(); } }, '‹ Tuần trước'),
    label,
    h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'next-week', onclick: () => { from = addDays(from, 7); load(); } }, 'Tuần sau ›'));
  load();
  return h('div', null, nav,
    isHr ? h('div', { class: 'st-actions wrap' },
      h('button', { class: 'btn btn-primary', type: 'button', 'data-act': 'add-schedule', onclick: () => editSheet(null, from) }, icon('plus', 16), 'Xếp ca'),
      h('button', { class: 'btn btn-ghost', type: 'button', 'data-act': 'copy-week', onclick: copyWeek }, icon('calendar', 16), 'Chép sang tuần sau')) : null,
    list);
}

/* ================================ Đơn của tôi ================================ */

/** Thẻ 1 đơn (dùng cho cả "Đơn của tôi" và "Duyệt đơn"). */
function requestCard(r, showName, actions) {
  return h('div', { class: 'st-card', 'data-request': r.id },
    h('div', { class: 'st-card-row' }, h('strong', null, (showName ? r.fullName + ' · ' : '') + what(r)), pill(r.statusLabel, REQ_STATUS[r.status])),
    h('p', null, r.reason),
    h('p', { class: 'note' }, 'Gửi ' + dateTime(r.createdAt)
      + (r.decidedByName ? ' · ' + r.decidedByName + ' ' + (r.status === 'APPROVED' ? 'duyệt' : 'từ chối') + ' ' + dateTime(r.decidedAt) : '')),
    r.decisionNote ? h('p', { class: 'note' }, 'Ghi chú: ' + r.decisionNote) : null,
    actions && actions.length ? h('div', { class: 'st-actions' }, actions) : null);
}

function mineTab() {
  const list = h('div', null, spinner());

  async function load() {
    let rows;
    try {
      rows = await hrRepo.myRequests();
    } catch (err) {
      mount(list, errorState(err, load));
      return;
    }
    mount(list, rows.length ? h('div', { class: 'st-cards' }, rows.map((r) => requestCard(r, false,
      r.status === 'PENDING' ? [h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'cancel-request',
        onclick: async () => {
          if (!(await confirmBox({ title: 'Rút đơn?', message: what(r) + ' - ' + r.reason, okText: 'Rút đơn', danger: true }))) return;
          try { await hrRepo.cancelRequest(r.id); toast('Đã rút đơn', 'ok'); load(); } catch (err) { toastError(err); }
        } }, 'Rút đơn')] : null)))
      : emptyState('calendar', 'Chưa gửi đơn nào', 'Bấm "Gửi đơn" để xin nghỉ hoặc tạm ứng lương.'));
  }

  const create = () => formSheet({
    title: 'Gửi đơn',
    fields: [
      { name: 'type', label: 'Loại đơn', type: 'select', required: true,
        options: [{ value: 'LEAVE', label: 'Xin nghỉ' }, { value: 'ADVANCE', label: 'Tạm ứng lương' }] },
      { name: 'fromDate', label: 'Nghỉ từ ngày', type: 'date', hint: 'Chỉ cho đơn xin nghỉ' },
      { name: 'toDate', label: 'Đến hết ngày', type: 'date' },
      { name: 'amount', label: 'Số tiền tạm ứng (đồng)', type: 'number', min: 1, hint: 'Chỉ cho đơn tạm ứng' },
      { name: 'reason', label: 'Lý do', type: 'textarea', required: true },
    ],
    initial: { type: 'LEAVE', fromDate: addDays(todayIso(), 1), toDate: addDays(todayIso(), 1) },
    submitText: 'Gửi đơn',
    success: 'Đã gửi đơn - quản lý sẽ nhận thông báo',
    onSubmit: async (d) => {
      // Gửi đúng phần của loại đơn đã chọn (máy chủ kiểm tra lại: nghỉ cần ngày, tạm ứng cần số tiền)
      const leave = d.type === 'LEAVE';
      await hrRepo.createRequest({
        type: d.type, reason: d.reason,
        fromDate: leave ? d.fromDate : null, toDate: leave ? d.toDate || d.fromDate : null, amount: leave ? null : d.amount,
      });
      load();
    },
  });

  load();
  return h('div', null,
    h('div', { class: 'st-actions' }, h('button', { class: 'btn btn-primary', type: 'button', 'data-act': 'new-request', onclick: create },
      icon('plus', 16), 'Gửi đơn')),
    list);
}

/* ================================ Duyệt đơn ================================ */

function inboxTab(me) {
  const filters = { PENDING: 'Chờ duyệt', APPROVED: 'Đã duyệt', REJECTED: 'Từ chối' };
  let status = 'PENDING';
  const chips = h('div', { class: 'st-roles' });
  const list = h('div', null, spinner());

  async function load() {
    mount(chips, Object.entries(filters).map(([k, label]) => h('button', {
      class: 'st-role-chip' + (k === status ? ' on' : ''), type: 'button', 'data-status': k,
      onclick: () => { status = k; load(); },
    }, label)));
    let rows;
    try {
      rows = await hrRepo.inbox(status);
    } catch (err) {
      mount(list, errorState(err, load));
      return;
    }
    mount(list, rows.length ? h('div', { class: 'st-cards' }, rows.map((r) => requestCard(r, true,
      r.status !== 'PENDING' ? null
        : r.userId === me.id && me.role !== 'ADMIN' ? [h('span', { class: 'note' }, 'Đơn của bạn - người khác duyệt')]
          : [
            h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'reject', onclick: () => reject(r) }, 'Từ chối'),
            h('button', { class: 'btn btn-ok btn-sm', type: 'button', 'data-act': 'approve', onclick: () => approve(r) }, icon('check', 16), 'Duyệt'),
          ])))
      : emptyState('check', status === 'PENDING' ? 'Không có đơn chờ duyệt' : 'Không có đơn nào'));
  }

  const approve = (r) => formSheet({
    title: 'Duyệt đơn của ' + r.fullName,
    fields: [{ name: 'note', label: 'Ghi chú cho người gửi', placeholder: 'Ok em' }],
    submitText: 'Duyệt',
    kind: 'ok',
    extra: h('p', { class: 'note' }, what(r) + ' - ' + r.reason
      + (r.type === 'LEAVE' ? '. Các ca của người này trong những ngày nghỉ sẽ bị bỏ khỏi lịch.' : '. Số tiền sẽ trừ vào thực lĩnh tháng này.')),
    success: 'Đã duyệt - người gửi nhận thông báo',
    onSubmit: async (d) => { await hrRepo.decide(r.id, true, d.note); load(); },
  });

  async function reject(r) {
    const note = await reasonBox({
      title: 'Từ chối đơn của ' + r.fullName, message: what(r) + ' - ' + r.reason,
      reasons: ['Thiếu người làm', 'Trùng ngày đông khách', 'Để tháng sau'], okText: 'Từ chối',
    });
    if (!note) return;
    try {
      await hrRepo.decide(r.id, false, note);
      toast('Đã từ chối đơn', 'ok');
      load();
    } catch (err) {
      toastError(err);
    }
  }

  load();
  return h('div', null, chips, list);
}
