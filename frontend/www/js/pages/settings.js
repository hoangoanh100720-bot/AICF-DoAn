/**
 * CÀI ĐẶT QUÁN & AI (chỉ chủ quán):
 *  - Thông tin quán: PUT /api/settings/shop (tên quán hiện trên thanh trên + màn đăng nhập; giờ mở cửa -> nhãn "Đang mở cửa")
 *  - Tài khoản nhận tiền (VietQR): PUT /api/settings/bank -> màn Thanh toán hiện mã QR chuyển khoản đúng số tiền
 *  - Trợ lý AI: chọn Gemini / Claude, model, khóa API (PUT /api/settings/ai). Máy chủ không bao giờ trả lại khóa,
 *    chỉ cho biết đã nhập hay chưa; để trống ô khóa = giữ khóa cũ.
 */
import { h, mount } from '../core/dom.js';
import { appState } from '../core/store.js';
import { settingsRepo } from '../data/repositories.js';
import { errorState, formFields, readForm, showFieldErrors, spinner, toast, toolbar } from '../ui/components.js';

/** Ngân hàng phổ biến và mã BIN (mã ngân hàng theo NAPAS, nằm trong mã VietQR). */
const BANKS = [
  ['970436', 'Vietcombank'], ['970415', 'VietinBank'], ['970418', 'BIDV'], ['970405', 'Agribank'],
  ['970407', 'Techcombank'], ['970422', 'MB Bank'], ['970416', 'ACB'], ['970432', 'VPBank'],
  ['970423', 'TPBank'], ['970403', 'Sacombank'], ['970441', 'VIB'], ['970443', 'SHB'],
  ['970437', 'HDBank'], ['970448', 'OCB'], ['970426', 'MSB'], ['970440', 'SeABank'],
  ['970431', 'Eximbank'], ['970449', 'LPBank'], ['970428', 'Nam A Bank'], ['970409', 'Bac A Bank'],
  ['970412', 'PVcomBank'], ['970425', 'ABBANK'], ['970452', 'KienlongBank'], ['970419', 'NCB'],
];

const BANK_FIELDS = [
  { name: 'bankBin', label: 'Ngân hàng', type: 'select', required: true,
    options: BANKS.map(([value, label]) => ({ value, label: label + ' (' + value + ')' })) },
  { name: 'accountNo', label: 'Số tài khoản', required: true, inputmode: 'numeric', placeholder: '0123456789' },
  { name: 'accountName', label: 'Tên chủ tài khoản', placeholder: 'NGUYEN VAN AN', hint: 'Viết như trên thẻ; app tự đổi sang chữ HOA' },
];

const SHOP_FIELDS = [
  { name: 'name', label: 'Tên quán', required: true },
  { name: 'address', label: 'Địa chỉ' },
  { name: 'hours', label: 'Giờ mở cửa', placeholder: '7:00 - 22:00 hằng ngày', hint: 'Dạng "7:00 - 22:00" để app tự hiện "Đang mở cửa"' },
];

export function render() {
  const box = h('div', null, spinner());
  async function load() {
    let shop;
    let ai;
    let bank;
    try {
      [shop, ai, bank] = await Promise.all([settingsRepo.shop(), settingsRepo.ai(), settingsRepo.bank()]);
    } catch (err) {
      mount(box, errorState(err, load));
      return;
    }
    const aiFields = [
      { name: 'provider', label: 'Dịch vụ AI', type: 'select', required: true, options: [{ value: 'gemini', label: 'Google Gemini' }, { value: 'claude', label: 'Anthropic Claude' }] },
      { name: 'geminiModel', label: 'Model Gemini' },
      { name: 'geminiApiKey', label: 'Khóa API Gemini', type: 'password', hint: ai.geminiKeySet ? '✓ Đã có khóa - để trống để giữ nguyên' : 'Chưa có khóa (lấy tại aistudio.google.com)' },
      { name: 'claudeModel', label: 'Model Claude' },
      { name: 'claudeApiKey', label: 'Khóa API Claude', type: 'password', hint: ai.claudeKeySet ? '✓ Đã có khóa - để trống để giữ nguyên' : 'Chưa có khóa (lấy tại console.anthropic.com)' },
    ];
    mount(box,
      section('Thông tin quán', SHOP_FIELDS, shop, async (data) => {
        appState.set({ shop: await settingsRepo.updateShop(data) });
        toast('Đã lưu thông tin quán', 'ok');
      }),
      section('Tài khoản nhận tiền (VietQR)', BANK_FIELDS, bank.configured ? bank : { bankBin: '970436' }, async (data) => {
        const name = (BANKS.find(([bin]) => bin === data.bankBin) || [])[1] || '';
        await settingsRepo.updateBank({ ...data, bankName: name });
        toast('Đã lưu tài khoản nhận tiền. Thu tiền bằng Chuyển khoản sẽ hiện mã VietQR.', 'ok');
      }),
      h('div', { class: 'st-alert ' + (bank.configured ? 'ok' : 'info') }, h('span', null, bank.configured
        ? 'Mã VietQR đang bật: ' + bank.bankName + ' · ' + bank.accountNo + '.'
        : 'Chưa có tài khoản nhận tiền: màn Thanh toán chưa hiện mã VietQR.')),
      h('div', { class: 'st-alert ' + (shop.aiMode === 'LLM' ? 'ok' : 'warn') }, h('span', null, shop.aiMode === 'LLM'
        ? 'Trợ lý đang dùng AI thật.'
        : 'Trợ lý đang ở chế độ cơ bản (trả lời theo từ khóa). Nhập khóa API để dùng AI thật.')),
      section('Trợ lý AI', aiFields, ai, async (data) => {
        await settingsRepo.updateAi(data);
        toast('Đã lưu cấu hình AI', 'ok');
        load();
      }),
      h('div', { class: 'st-alert ' + (shop.firebaseEnabled ? 'ok' : 'info') }, h('span', null, shop.firebaseEnabled
        ? 'Firebase đã kết nối: đăng ký / đăng nhập / quên mật khẩu bằng email, đăng nhập Google và thông báo đẩy đang bật.'
        : 'Máy chủ chưa cấu hình Firebase (xem README, mục Firebase). App vẫn chạy, thông báo chỉ có trong app.')));
  }
  load();
  return h('section', { 'aria-label': 'Cài đặt' }, toolbar('Cài đặt quán & AI'), box);
}

/** 1 thẻ form cài đặt (dùng lại cách vẽ ô nhập của formSheet). */
function section(title, fields, initial, onSave) {
  const btn = h('button', { class: 'btn btn-primary btn-block', type: 'submit' }, 'Lưu');
  const err = h('p', { class: 'form-error', role: 'alert' });
  const form = h('form', { class: 'card st-form', novalidate: true }, h('h3', null, title),
    formFields(fields, initial), err, btn);
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    err.textContent = '';
    if (!form.reportValidity()) return;
    btn.disabled = true;
    try {
      await onSave(readForm(form, fields));
    } catch (ex) {
      if (!showFieldErrors(form, ex)) err.textContent = ex.message;
    } finally {
      btn.disabled = false;
    }
  });
  return form;
}
