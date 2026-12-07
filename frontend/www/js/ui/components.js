import { h } from '../core/dom.js';
import { STATUS } from '../core/format.js';
import { icon } from './icons.js';

export function toast(message, kind = 'info') {
  const box = document.getElementById('toasts');
  const el = h('div', { class: 'toast toast-' + kind, role: kind === 'error' ? 'alert' : 'status' }, message);
  box.append(el);
  setTimeout(() => el.remove(), kind === 'error' ? 5000 : 2500);
}

export const toastError = (err) => toast(err?.message || 'Có lỗi xảy ra, vui lòng thử lại.', 'error');

let backAction = null;
export const setBackAction = (fn) => { backAction = fn; };

export function toolbar(title, ...actions) {
  const back = backAction;
  backAction = null;
  return h('div', { class: 'st-toolbar' },
    h('div', { class: 'st-title' },
      back ? h('button', { class: 'icon-btn st-back', type: 'button', 'aria-label': 'Quay lại', 'data-act': 'back', onclick: back }, icon('back', 22)) : null,
      h('h1', null, title)),
    actions.length ? h('div', { class: 'st-actions' }, actions) : null);
}

export const pill = (text, kind = '') => h('span', { class: 'st-pill' + (kind ? ' ' + kind : '') }, text);

export const statusPill = (status) => pill(...(STATUS[status] || [status, '']));

export const emptyState = (iconName, title, hint, action) => h('div', { class: 'st-empty' },
  icon(iconName, 34), h('strong', null, title), hint ? h('p', null, hint) : null, action || null);

export const spinner = (text = 'Đang tải…') => h('div', { class: 'st-empty', 'aria-busy': 'true' }, h('p', null, text));

export const errorState = (err, retry) => emptyState(err?.status === 0 ? 'alert' : 'alert',
  err?.status === 0 ? 'Mất kết nối máy chủ' : 'Không tải được dữ liệu', err?.message,
  retry ? h('button', { class: 'btn btn-ghost', type: 'button', onclick: retry }, 'Thử lại') : null);

export const field = (label, control, hint) => h('div', { class: 'field' },
  h('label', { for: control.id || control.querySelector?.('input')?.id || null }, label), control,
  hint ? h('p', { class: 'hint' }, hint) : null);

export function passwordBox(input) {
  const btn = h('button', { class: 'pw-toggle', type: 'button', 'aria-label': 'Hiện mật khẩu', 'aria-pressed': 'false' },
    icon('eye', 20));
  btn.addEventListener('click', () => {
    const show = input.type === 'password';
    input.type = show ? 'text' : 'password';
    btn.setAttribute('aria-pressed', String(show));
    btn.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
    btn.replaceChildren(icon(show ? 'eyeOff' : 'eye', 20));
    input.focus();
  });
  return h('div', { class: 'pw-box' }, input, btn);
}

export function productThumb(p) {
  const placeholder = () => {
    let hash = 0;
    for (const ch of p.categoryName || p.name || '') hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
    return h('div', { class: 'placeholder tint-' + (hash % 4), 'aria-hidden': 'true' }, icon('coffee', 34));
  };
  if (!p.imageUrl) return placeholder();
  const img = h('img', { class: 'thumb', src: p.imageUrl, alt: '', loading: 'lazy' });
  img.addEventListener('error', () => img.replaceWith(placeholder()));
  return img;
}

const stack = [];

export function sheet(opts = {}) {
  const titleEl = h('h2', null, opts.title || '');
  const closeBtn = h('button', { class: 'icon-btn', type: 'button', 'aria-label': 'Đóng' }, icon('x', 20));
  const body = h('div', { class: 'st-sheet-body' }, opts.body || null);
  const footer = h('div', { class: 'st-sheet-foot', hidden: !opts.footer }, opts.footer || null);
  const panel = h('div', { class: 'sheet-panel st-sheet' + (opts.full ? ' full' : '') },
    h('div', { class: 'sheet-grip', 'aria-hidden': 'true' }),
    h('div', { class: 'sheet-head' }, titleEl, closeBtn), body, footer);
  const el = h('div', { class: 'sheet st-layer', role: 'dialog', 'aria-modal': 'true', 'aria-label': opts.title || '' },
    h('div', { class: 'sheet-backdrop' }), panel);
  const api = {
    el, body, closed: false,
    setTitle: (t) => { titleEl.textContent = t; },
    setFooter: (node) => { footer.replaceChildren(...(node ? [node] : [])); footer.hidden = !node; },
    close() {
      if (api.closed) return;
      api.closed = true;
      const i = stack.indexOf(api);
      if (i >= 0) stack.splice(i, 1);
      el.remove();
      if (opts.onClose) opts.onClose();
    },
  };
  el.querySelector('.sheet-backdrop').addEventListener('click', () => api.close());
  closeBtn.addEventListener('click', () => api.close());
  stack.push(api);
  document.body.append(el);
  return api;
}

export function closeTopSheet() {
  const top = stack[stack.length - 1];
  if (!top) return false;
  top.close();
  return true;
}

export function closeAllSheets() {
  while (stack.length) stack[stack.length - 1].close();
}

document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeTopSheet(); });

export function confirmBox({ title = 'Xác nhận', message, okText = 'Đồng ý', danger = false }) {
  return new Promise((resolve) => {
    let answered = false;
    const done = (v) => { if (!answered) { answered = true; resolve(v); } };
    const sh = sheet({ title, onClose: () => done(false) });
    sh.body.append(h('p', { class: 'st-confirm-text' }, message));
    sh.setFooter(h('div', { class: 'st-actions' },
      h('button', { class: 'btn btn-ghost', type: 'button', onclick: () => sh.close() }, 'Không'),
      h('button', { class: 'btn ' + (danger ? 'btn-danger' : 'btn-primary'), type: 'button', 'data-act': 'confirm',
        onclick: () => { done(true); sh.close(); } }, okText)));
  });
}

export function reasonBox({ title, message, reasons = [], okText = 'Xác nhận', danger = true }) {
  return new Promise((resolve) => {
    let answered = false;
    const done = (v) => { if (!answered) { answered = true; resolve(v); } };
    const sh = sheet({ title, onClose: () => done(null) });
    const input = h('input', { type: 'text', maxlength: 200, placeholder: 'Hoặc gõ lý do khác…', 'aria-label': 'Lý do', 'data-field': 'reason' });
    const okBtn = h('button', { class: 'btn ' + (danger ? 'btn-danger' : 'btn-primary'), type: 'button', 'data-act': 'confirm', disabled: true }, okText);
    const chips = reasons.map((r) => h('button', { class: 'st-chip', type: 'button', 'data-reason': r, 'aria-pressed': 'false' }, r));
    const sync = () => {
      const v = input.value.trim();
      okBtn.disabled = !v;
      chips.forEach((c) => {
        const on = c.dataset.reason === v;
        c.classList.toggle('on', on);
        c.setAttribute('aria-pressed', String(on));
      });
    };
    chips.forEach((c) => c.addEventListener('click', () => { input.value = c.dataset.reason; sync(); }));
    input.addEventListener('input', sync);
    okBtn.addEventListener('click', () => { const v = input.value.trim(); if (v) { done(v); sh.close(); } });
    sh.body.append(message ? h('p', { class: 'st-confirm-text' }, message) : null, h('p', { class: 'note' }, 'Lý do (bắt buộc)'),
      h('div', { class: 'st-chips wrap' }, chips), input);
    sh.setFooter(h('div', { class: 'st-actions' },
      h('button', { class: 'btn btn-ghost', type: 'button', onclick: () => sh.close() }, 'Không'), okBtn));
  });
}

function control(f, value) {
  const id = 'f-' + f.name + '-' + Math.random().toString(36).slice(2, 7);
  if (f.type === 'switch') {
    const input = h('input', { type: 'checkbox', id, name: f.name, checked: !!value });
    return h('label', { class: 'mod-row', for: id, dataset: { field: f.name } },
      h('span', { class: 'mod-text' }, h('strong', null, f.label), f.hint ? h('p', { class: 'note' }, f.hint) : null),
      h('span', { class: 'mod-switch' }, input, h('span', { class: 'mod-knob' })));
  }
  const common = { id, name: f.name, required: !!f.required, placeholder: f.placeholder || null, autocomplete: f.autocomplete || 'off' };
  let input;
  if (f.type === 'textarea') input = h('textarea', { ...common, rows: 3 }, value ?? '');
  else if (f.type === 'select') {
    input = h('select', common, !f.required ? h('option', { value: '' }, '— Chọn —') : null,
      (f.options || []).map((o) => h('option', { value: o.value, selected: String(o.value) === String(value ?? '') }, o.label)));
  } else {
    input = h('input', {
      ...common, type: f.type || 'text', value: value ?? '', min: f.min ?? null, max: f.max ?? null,
      minlength: f.minLength ?? null, step: f.step ?? null,
      inputmode: f.type === 'number' ? (f.step === 'any' ? 'decimal' : 'numeric') : (f.inputmode ?? null),
    });
  }
  return h('div', { class: 'field', dataset: { field: f.name } },
    h('label', { for: id }, f.label, f.required ? ' *' : ''), input,
    f.hint ? h('p', { class: 'hint' }, f.hint) : null, h('p', { class: 'err', role: 'alert' }));
}

export const formFields = (fields, initial = {}) => fields.map((f) => control(f, initial[f.name] ?? f.default));

export function readForm(form, fields) {
  const out = {};
  for (const f of fields) {
    const el = form.elements[f.name];
    if (!el) continue;
    if (f.type === 'switch') out[f.name] = el.checked;
    else if (f.type === 'number') out[f.name] = el.value === '' ? null : Number(el.value);
    else out[f.name] = el.value.trim() === '' ? null : el.value.trim();
  }
  return out;
}

export function showFieldErrors(form, err) {
  form.querySelectorAll('.field .err').forEach((e) => { e.textContent = ''; });
  form.querySelectorAll('[aria-invalid]').forEach((e) => e.removeAttribute('aria-invalid'));
  let shown = false;
  for (const d of err?.details || []) {
    const [name, ...rest] = d.split(':');
    const box = form.querySelector(`.field[data-field="${name.trim()}"]`);
    if (!box) continue;
    box.querySelector('.err').textContent = rest.join(':').trim();
    box.querySelector('input, select, textarea')?.setAttribute('aria-invalid', 'true');
    shown = true;
  }
  return shown;
}

export function formSheet({ title, fields, initial = {}, submitText = 'Lưu', kind = 'primary', onSubmit, success, extra }) {
  const formId = 'form-' + Math.random().toString(36).slice(2, 8);
  const err = h('p', { class: 'form-error', role: 'alert' });
  const btn = h('button', { class: 'btn btn-' + kind + ' btn-lg btn-block', type: 'submit', form: formId }, submitText);
  const form = h('form', { id: formId, class: 'st-form', novalidate: true },
    formFields(fields, initial), err, extra || null);
  const sh = sheet({ title, body: form, footer: btn });
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    err.textContent = '';
    if (!form.reportValidity()) return;
    btn.disabled = true;
    try {
      await onSubmit(readForm(form, fields));
      sh.close();
      if (success) toast(success, 'ok');
    } catch (ex) {
      if (!showFieldErrors(form, ex)) err.textContent = ex.message;
      btn.disabled = false;
    }
  });
  form.querySelector('input:not([type=checkbox]), select, textarea')?.focus();
  return sh;
}

// Lượt trước chưa xong (mạng chậm) thì bỏ qua lượt mới, tránh dồn nhiều yêu cầu.
export function poll(fn, ms) {
  let stopped = false;
  let running = false;
  const tick = async () => {
    if (stopped || running || document.hidden) return;
    running = true;
    try { await fn(); } catch { /* lỗi mạng tạm thời: lần sau thử lại */ } finally { running = false; }
  };
  const timer = setInterval(tick, ms);
  const onVisible = () => { if (!document.hidden) tick(); };
  document.addEventListener('visibilitychange', onVisible);
  tick();
  return {
    now: tick,
    stop() {
      stopped = true;
      clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisible);
    },
  };
}
