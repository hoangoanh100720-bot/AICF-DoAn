/**
 * CHẤM CÔNG - KHỐI 10, TV4.
 *
 *   Thẻ "Hôm nay" (quyền ATTENDANCE): đồng hồ chạy + ca được xếp hôm nay + nút theo trạng thái
 *       NOT_IN  -> "Vào ca"                          POST /api/attendance/check-in   (mỗi người 1 lần / ngày)
 *       WORKING -> "Nghỉ giữa ca" / "Ra ca"           POST /api/attendance/break · POST /api/attendance/check-out
 *       ON_BREAK-> "Tiếp tục làm"                     POST /api/attendance/break   (bấm lần 2 = hết nghỉ)
 *       DONE    -> đã ra ca, hiện số giờ đã làm
 *     Trạng thái lấy từ GET /api/attendance/today. Đi trễ / về sớm do MÁY CHỦ tính so với lịch ca (trễ quá 5 phút).
 *   Bảng công tháng                                  GET /api/attendance/month?month=2026-12&userId=
 *       nhân viên thấy dòng của mình + từng ngày; người có HR_MANAGE thấy cả quán, chạm 1 người để xem từng ngày.
 *       Lương = giờ làm x lương giờ theo vai trò; Thực lĩnh = lương - tạm ứng đã duyệt (khối Đơn từ).
 *   Lương giờ theo vai trò (HR_MANAGE)               GET / PUT /api/attendance/rates
 */
import { h, mount } from '../core/dom.js';
import { can, duration, hm, money, ROLE_LABEL, todayIso } from '../core/format.js';
import { appState } from '../core/store.js';
import { attendanceRepo } from '../data/repositories.js';
import { emptyState, errorState, formSheet, pill, sheet, spinner, toastError, toolbar } from '../ui/components.js';
import { icon } from '../ui/icons.js';

const STATE_TEXT = {
  NOT_IN: 'Chưa vào ca',
  WORKING: 'Đang làm việc',
  ON_BREAK: 'Đang nghỉ giữa ca',
  DONE: 'Đã ra ca',
};

/** "2026-12-05" -> "05/12" */
const dm = (d) => d.slice(8, 10) + '/' + d.slice(5, 7);
/** 125 phút -> "2,1 giờ" */
const hours = (m) => String(Math.round(m / 6) / 10).replace('.', ',') + ' giờ';

/** 1 ngày công: giờ vào - ra, số giờ, trễ / về sớm / nghỉ giữa ca. */
const dayRow = (a) => h('div', { class: 'st-stock-row' },
  h('div', null,
    h('strong', null, dm(a.workDate) + ' · ' + hm(a.checkIn) + ' – ' + (a.checkOut ? hm(a.checkOut) : '…')),
    h('p', { class: 'note' }, (a.workedMinutes !== null ? 'Làm ' + duration(a.workedMinutes) : 'Chưa ra ca')
      + (a.breakMinutes ? ' · nghỉ ' + a.breakMinutes + ' phút' : ''))),
  h('div', { class: 'crud-pills' },
    a.lateMinutes ? pill('Trễ ' + a.lateMinutes + 'p', 'bad') : null,
    a.earlyMinutes ? pill('Về sớm ' + a.earlyMinutes + 'p', 'warn') : null,
    !a.lateMinutes && !a.earlyMinutes && a.checkOut ? pill('Đúng giờ', 'ok') : null));

export function render(ctx) {
  const me = appState.get().user;
  const canCheck = can(me, 'ATTENDANCE');
  const isHr = can(me, 'HR_MANAGE');
  let month = ctx.query.month || todayIso().slice(0, 7);

  /* ------------------------------ Thẻ Hôm nay ------------------------------ */

  const clock = h('strong', { class: 'att-clock' });
  const tick = () => { clock.textContent = new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' }); };
  tick();
  const timer = setInterval(tick, 1000);
  ctx.onLeave(() => clearInterval(timer));
  const todayBox = h('div', { class: 'card att-card' }, spinner());

  async function loadToday() {
    try {
      drawToday(await attendanceRepo.today());
    } catch (err) {
      mount(todayBox, errorState(err, loadToday));
    }
  }

  /** Bấm nút chấm công: khóa nút trong lúc gửi, xong thì vẽ lại theo trạng thái máy chủ trả và tải lại bảng công. */
  const act = (fn) => async (e) => {
    e.currentTarget.disabled = true;
    try {
      drawToday(await fn());
      loadMonth();
    } catch (err) {
      toastError(err);
      loadToday();
    }
  };

  function drawToday(t) {
    const r = t.record;
    const sch = t.schedule;
    const btn = (label, kind, fn, actName) => h('button', { class: 'btn btn-' + kind + ' btn-lg btn-block att-btn', type: 'button', 'data-act': actName, onclick: act(fn) }, label);
    const buttons = {
      NOT_IN: [btn('Vào ca', 'primary', attendanceRepo.checkIn, 'check-in')],
      WORKING: [btn('Nghỉ giữa ca', 'ghost', attendanceRepo.toggleBreak, 'break'), btn('Ra ca', 'danger', attendanceRepo.checkOut, 'check-out')],
      ON_BREAK: [btn('Tiếp tục làm', 'primary', attendanceRepo.toggleBreak, 'break')],
      DONE: [],
    }[t.state];
    let status = STATE_TEXT[t.state];
    if (r) status += ' · vào ' + hm(r.checkIn) + (r.checkOut ? ', ra ' + hm(r.checkOut) : '');
    if (r?.workedMinutes !== null && r?.workedMinutes !== undefined) status += ' · làm ' + duration(r.workedMinutes);
    mount(todayBox,
      h('span', { class: 'note' }, new Date().toLocaleDateString('vi-VN', { weekday: 'long', day: '2-digit', month: '2-digit' })),
      clock,
      h('p', { class: 'note' }, sch ? 'Ca hôm nay: ' + sch.startTime.slice(0, 5) + ' – ' + sch.endTime.slice(0, 5) + (sch.note ? ' (' + sch.note + ')' : '')
        : 'Hôm nay bạn không có ca trong lịch (vẫn chấm công được).'),
      h('p', { class: 'att-status' + (t.state === 'WORKING' ? ' ok' : '') }, status),
      r?.lateMinutes ? pill('Đi trễ ' + r.lateMinutes + ' phút', 'bad') : null,
      r?.earlyMinutes ? pill('Về sớm ' + r.earlyMinutes + ' phút', 'warn') : null,
      buttons);
  }

  /* ------------------------------ Bảng công tháng ------------------------------ */

  const monthBox = h('div', null, spinner());
  const picker = h('input', {
    class: 'st-select', type: 'month', value: month, max: todayIso().slice(0, 7), 'aria-label': 'Chọn tháng',
    onchange: (e) => { month = e.target.value || todayIso().slice(0, 7); loadMonth(); },
  });

  async function loadMonth() {
    let rep;
    try {
      rep = await attendanceRepo.month(month);
    } catch (err) {
      mount(monthBox, errorState(err, loadMonth));
      return;
    }
    const total = rep.rows.reduce((s, r) => s + r.netPay, 0);
    mount(monthBox,
      isHr ? h('p', { class: 'note' }, rep.rows.length + ' người · tổng thực lĩnh ' + money(total) + '. Chạm 1 người để xem từng ngày.') : null,
      rep.rows.length ? h('div', { class: 'st-cards' }, rep.rows.map((r) => rowCard(r, isHr))) : emptyState('clock', 'Chưa có dữ liệu'),
      // Nhân viên: hiện luôn từng ngày công của mình bên dưới
      !isHr ? h('div', { class: 'card' }, h('strong', null, 'Từng ngày'),
        rep.days.length ? rep.days.map(dayRow) : h('p', { class: 'note' }, 'Tháng này chưa có ngày công nào.')) : null);
  }

  /** Thẻ 1 người trong bảng công: số ngày, giờ, trễ, lương, tạm ứng, thực lĩnh. */
  function rowCard(r, clickable) {
    return h(clickable ? 'button' : 'div', {
      class: 'st-card' + (clickable ? ' click' : ''), type: clickable ? 'button' : null, 'data-user': r.userId,
      onclick: clickable ? () => detail(r) : null,
    },
    h('div', { class: 'st-card-row' }, h('strong', null, r.fullName), pill(r.roleLabel)),
    h('p', { class: 'note' }, r.days + ' ngày · ' + hours(r.workedMinutes)
      + (r.lateCount ? ' · trễ ' + r.lateCount + ' lần (' + r.lateMinutes + ' phút)' : '')
      + (r.earlyCount ? ' · về sớm ' + r.earlyCount + ' lần' : '')),
    h('div', { class: 'st-card-row' },
      h('span', { class: 'note' }, 'Lương ' + money(r.salary) + ' (' + money(r.hourlyRate) + '/giờ)'
        + (r.advances ? ' − tạm ứng ' + money(r.advances) : '')),
      h('strong', null, money(r.netPay))));
  }

  /** HR_MANAGE: chi tiết từng ngày công của 1 người trong tháng đang xem. */
  async function detail(r) {
    const sh = sheet({ title: r.fullName + ' · ' + month.slice(5) + '/' + month.slice(0, 4), body: spinner() });
    try {
      const rep = await attendanceRepo.month(month, r.userId);
      mount(sh.body, rowCard(r, false), rep.days.length ? rep.days.map(dayRow) : h('p', { class: 'note' }, 'Chưa có ngày công nào.'));
    } catch (err) {
      mount(sh.body, errorState(err));
    }
  }

  /** HR_MANAGE: sửa lương giờ của từng vai trò (0 - 1.000.000 đ/giờ). */
  async function ratesSheet() {
    let rates;
    try {
      rates = await attendanceRepo.rates();
    } catch (err) {
      toastError(err);
      return;
    }
    const roles = Object.keys(ROLE_LABEL);
    formSheet({
      title: 'Lương giờ theo vai trò',
      fields: roles.map((role) => ({ name: role, label: ROLE_LABEL[role] + ' (đồng / giờ)', type: 'number', min: 0, max: 1_000_000, required: true })),
      initial: rates,
      success: 'Đã lưu lương giờ',
      onSubmit: async (d) => { await attendanceRepo.updateRates(d); loadMonth(); },
    });
  }

  if (canCheck) loadToday();
  loadMonth();

  return h('section', { 'aria-label': 'Chấm công' },
    toolbar('Chấm công', isHr ? h('button', { class: 'btn btn-ghost btn-sm', type: 'button', 'data-act': 'rates', onclick: ratesSheet },
      icon('dollar', 16), 'Lương giờ') : null),
    canCheck ? todayBox : null,
    h('div', { class: 'st-toolbar' }, h('h2', null, isHr ? 'Bảng công cả quán' : 'Bảng công của tôi'), picker),
    monthBox);
}
