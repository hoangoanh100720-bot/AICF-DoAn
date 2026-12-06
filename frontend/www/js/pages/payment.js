/**
 * THANH TOÁN 1 BILL (hộp thoại tràn màn hình) - giống màn Thanh toán của app nhân viên AICF:
 * số tiền to ở trên, chọn cách trả (Tiền mặt / Chuyển khoản / Ví điện tử), tiền mặt có ô "tiền khách đưa"
 * + nút nhanh (Đủ tiền, 50.000, 100.000...) và tự tính tiền thối.
 * Chuyển khoản: hiện mã VietQR đúng số tiền của bill (GET /api/orders/{id}/vietqr). Quán đã nối SePay thì 4 giây
 * hỏi 1 lần POST /api/payments/sepay/check/{id}: tiền về đủ thì máy chủ ghi đã thu, hộp tự sang màn "Đã thu tiền".
 * Mẫu Strategy: mỗi cách trả là 1 đối tượng tự vẽ phần nhập riêng và tự tạo dữ liệu gửi lên (POST /api/orders/{id}/pay).
 * Thêm cách trả mới = thêm 1 phần tử vào METHODS, không sửa luồng chung.
 * Gửi kèm expectedTotal = tổng đang hiện: trong lúc mở hộp này có người thêm / bớt món thì máy chủ trả 409,
 * hộp tự đóng để bill tải lại tổng mới (không ghi "đã thu đủ" theo số tiền cũ).
 */
import { h, mount } from '../core/dom.js';
import { money, parseMoney } from '../core/format.js';
import { orderRepo } from '../data/repositories.js';
import { sheet, toast } from '../ui/components.js';
import { icon } from '../ui/icons.js';

const vnd = (v) => new Intl.NumberFormat('vi-VN').format(v);

const METHODS = [
  {
    id: 'CASH',
    label: 'Tiền mặt',
    icon: 'dollar',
    pane(total) {
      const received = h('input', { type: 'text', inputmode: 'numeric', placeholder: 'Tiền khách đưa (bỏ trống nếu đưa đủ)', autocomplete: 'off', 'data-field': 'received' });
      const change = h('p', { class: 'st-change' });
      const onInput = () => {
        const r = parseMoney(received.value);
        change.className = 'st-change';
        if (!r) change.textContent = '';
        else if (r < 0) { change.textContent = 'Số tiền chưa đúng (ví dụ: 200000 hoặc 200k)'; change.classList.add('bad'); }
        else if (r >= total) { change.textContent = 'Tiền thối: ' + money(r - total); change.classList.add('ok'); }
        else { change.textContent = 'Còn thiếu: ' + money(total - r); change.classList.add('bad'); }
      };
      received.addEventListener('input', onInput);
      const set = (v) => { received.value = String(v); onInput(); };
      const quick = h('div', { class: 'st-chips' },
        h('button', { class: 'st-chip', type: 'button', onclick: () => set(total) }, 'Đủ tiền'),
        [50000, 100000, 200000, 500000].filter((v) => v >= total).map((v) => h('button', { class: 'st-chip', type: 'button', onclick: () => set(v) }, vnd(v))));
      return {
        el: h('div', { class: 'st-pane' }, h('p', { class: 'note' }, 'Tiền khách đưa'), received, quick, change),
        body() {
          const r = parseMoney(received.value);
          if (r < 0) throw new Error('Số tiền khách đưa chưa đúng (ví dụ: 200000, 200.000 hoặc 200k).');
          if (r > 0 && r < total) throw new Error('Tiền khách đưa chưa đủ.');
          return { method: 'CASH', amountReceived: r > 0 ? r : null };
        },
      };
    },
  },
  {
    id: 'BANK_TRANSFER',
    label: 'Chuyển khoản',
    icon: 'card',
    // Mã VietQR có sẵn số tiền + nội dung (mã đơn): khách quét bằng app ngân hàng bất kỳ, không gõ nhầm số tiền.
    // Tải mã khi nhân viên chọn cách trả này (onShow), chỉ tải 1 lần.
    // Quán đã nối SePay: vài giây hỏi máy chủ 1 lần "tiền về chưa" -> tiền về đủ thì tự sang màn "Đã thu tiền".
    pane: (total, order, ctx) => {
      const box = h('div', { class: 'st-qr-box' }, h('p', { class: 'note' }, 'Đang tạo mã VietQR…'));
      const status = h('p', { class: 'st-sepay', 'data-field': 'sepay-status', role: 'status' });
      let loaded = false;
      let visible = false;
      let timer = null;
      async function poll() {
        timer = null;
        if (!visible || ctx.isClosed()) return;
        try {
          const r = await orderRepo.sepayCheck(order.id);
          if (r.paid) { ctx.onPaid(r.order); return; }
          if (!r.autoConfirm) {   // chưa nối SePay: nhắc cách bật, nhân viên vẫn tự xác nhận như cũ
            status.className = 'st-sepay info';
            status.textContent = 'Chưa nối SePay – chủ quán vào Cài đặt quán → SePay để app tự báo khi tiền về.';
            return;
          }
          status.className = 'st-sepay wait';
          status.textContent = r.message;
        } catch (e) {
          status.className = 'st-sepay bad';
          status.textContent = 'Chưa hỏi được SePay: ' + e.message;
        }
        if (visible && !ctx.isClosed()) timer = setTimeout(poll, 4000);
      }
      return {
        el: h('div', { class: 'st-pane' }, box, status),
        onHide() { visible = false; clearTimeout(timer); timer = null; },
        async onShow() {
          visible = true;
          if (loaded) { if (!timer) poll(); return; }
          loaded = true;
          try {
            const qr = await orderRepo.vietQr(order.id);
            mount(box,
              qr.amount !== total ? h('p', { class: 'st-banner bad' },
                'Bill vừa thay đổi (tổng mới ' + money(qr.amount) + '). Đóng và mở lại Thu tiền.') : null,
              h('img', { class: 'st-qr', alt: 'Mã VietQR chuyển khoản ' + money(qr.amount),
                src: 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(qr.svg) }),
              h('p', { class: 'st-qr-bank' }, h('strong', null, qr.bankName || 'Ngân hàng ' + qr.bankBin), ' · ', qr.accountNo),
              qr.accountName ? h('p', { class: 'note' }, qr.accountName) : null,
              h('p', { class: 'st-qr-info' }, 'Số tiền ', h('strong', null, money(qr.amount)), ' · Nội dung ', h('strong', null, qr.content)),
              h('p', { class: 'note' }, 'Khách mở app ngân hàng → Quét QR → xác nhận. Quán đã nối SePay thì app tự báo khi tiền về; '
                + 'chưa nối thì thấy tiền về đúng số tiền và nội dung rồi mới bấm xác nhận bên dưới.'));
            poll();
          } catch (e) {
            loaded = false;
            mount(box, h('p', { class: 'note' }, e.message),
              h('p', { class: 'note' }, 'Vẫn thu được: khách chuyển khoản thủ công, kiểm tra tiền về rồi bấm xác nhận.'));
            poll();   // chưa có mã QR vẫn báo trạng thái SePay (khách ghi đúng mã đơn thì SePay vẫn tự xác nhận)
          }
        },
        body: () => ({ method: 'BANK_TRANSFER', amountReceived: null }),
      };
    },
  },
  {
    id: 'E_WALLET',
    label: 'Ví điện tử',
    icon: 'phone',
    pane: () => ({
      el: h('div', { class: 'st-pane' }, h('p', { class: 'note' }, 'Khách quét mã MoMo / ZaloPay của quán. Kiểm tra tiền đã về rồi bấm xác nhận.')),
      body: () => ({ method: 'E_WALLET', amountReceived: null }),
    }),
  },
];

/**
 * Mở hộp thanh toán.
 * onChanged(orderMới | null) gọi khi bill đã đổi: thu tiền thành công, hoặc máy chủ báo bill vừa thay đổi
 * / đã có người thu (409) - màn bill tải lại để thấy số mới.
 */
export function openPayment(order, onChanged) {
  const total = order.totalAmount;
  const sh = sheet({ title: 'Thanh toán', full: true, onClose: () => panes.forEach((p) => p.onHide?.()) });
  let done = false;
  // ctx: cho từng cách trả báo "đã thu" tự động (SePay thấy tiền về), không cần nhân viên bấm
  const ctx = {
    isClosed: () => sh.closed || done,
    onPaid(paid) {
      if (done || sh.closed) return;
      toast('Đã nhận tiền chuyển khoản ' + money(paid.totalAmount), 'ok');
      showDone(paid);
      if (onChanged) onChanged(paid);
    },
  };
  const panes = new Map(METHODS.map((m) => [m.id, m.pane(total, order, ctx)]));
  const host = h('div');
  let current = 'CASH';
  const buttons = METHODS.map((m) => h('button', {
    class: 'st-seg-btn', type: 'button', 'data-method': m.id, onclick: () => select(m.id),
  }, icon(m.icon, 16), m.label));
  function select(id) {
    panes.get(current)?.onHide?.();
    current = id;
    buttons.forEach((b) => b.classList.toggle('on', b.dataset.method === id));
    host.replaceChildren(panes.get(id).el);
    panes.get(id).onShow?.();
  }

  sh.body.append(
    h('p', { class: 'note' }, 'Đơn ' + order.code + ' · ' + (order.tableName || 'Mang đi') + ' · ' + order.itemCount + ' món'),
    h('div', { class: 'st-pay-total' }, money(total)),
    h('div', { class: 'st-seg wrap' }, buttons), host);
  const payBtn = h('button', { class: 'btn btn-ok btn-lg btn-block', type: 'button', 'data-act': 'do-pay' }, 'Xác nhận đã thu ' + money(total));
  sh.setFooter(payBtn);
  select('CASH');

  payBtn.addEventListener('click', async () => {
    let body;
    try { body = panes.get(current).body(); } catch (e) { toast(e.message, 'error'); return; }
    payBtn.disabled = true;
    try {
      const paid = await orderRepo.pay(order.id, body.method, body.amountReceived, total);
      showDone(paid);
      if (onChanged) onChanged(paid);
    } catch (e) {
      toast(e.message, 'error');
      if (e.status === 409 && /^Chưa mở ca/.test(e.message || '')) {
        // Khối Ca & két: thu tiền mặt khi chưa mở ca -> giữ hộp để chọn chuyển khoản, hoặc mở ca ở mục "Ca & két" rồi thu lại
        payBtn.disabled = false;
        return;
      }
      if (e.status === 409) {   // bill vừa thêm / bớt món, hoặc người khác đã thu: đóng hộp, bill tải lại
        sh.close();
        if (onChanged) onChanged(null);
        return;
      }
      payBtn.disabled = false;
    }
  });

  /** Màn "Đã thu tiền": số tiền thối thật to để nhân viên đếm trả khách. */
  function showDone(paid) {
    done = true;
    panes.forEach((p) => p.onHide?.());
    sh.setTitle('Đã thu tiền');
    mount(sh.body, h('div', { class: 'att-card card' },
      icon('check', 40),
      h('div', { class: 'st-pay-total ok' }, money(paid.totalAmount)),
      paid.changeAmount ? h('p', { class: 'st-change ok' }, 'Tiền thối cho khách: ' + money(paid.changeAmount)) : null,
      h('p', { class: 'note' }, paid.status === 'COMPLETED' ? 'Bill đã hoàn tất, bàn trống trở lại.' : 'Đã thu tiền trước. Bill còn mở tới khi mang đồ ra cho khách.')));
    sh.setFooter(h('button', { class: 'btn btn-primary btn-lg btn-block', type: 'button', 'data-act': 'pay-done', onclick: () => sh.close() }, 'Xong'));
  }
}
