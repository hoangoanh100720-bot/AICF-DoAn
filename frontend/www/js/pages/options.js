import { h } from '../core/dom.js';
import { money } from '../core/format.js';
import { sheet } from '../ui/components.js';

export const optionsFor = (p, all) => (all || []).filter((o) => o.available && (o.categoryId == null || o.categoryId === p.categoryId));

export function optionStock(options) {
  const groups = groupBy(options);
  const picked = [];
  let blocked = false;
  for (const list of groups.values()) {
    if (!list.some((o) => o.singleChoice)) continue;
    const first = list.find((o) => !o.soldOut);
    if (first) picked.push(first.id); else blocked = true;
  }
  return { picked, disabled: options.filter((o) => o.soldOut).map((o) => o.id), blocked };
}

function groupBy(options) {
  const groups = new Map();
  for (const o of options) {
    if (!groups.has(o.groupName)) groups.set(o.groupName, []);
    groups.get(o.groupName).push(o);
  }
  return groups;
}

export function chooseOptions(p, options) {
  return new Promise((resolve) => {
    const st = optionStock(options);
    const off = new Set(st.disabled);
    const picked = new Set(st.picked);
    let done = false;
    const finish = (v) => { if (!done) { done = true; resolve(v); } };

    const ok = h('button', { class: 'btn btn-primary btn-lg btn-block', type: 'button', 'data-act': 'add-option' });
    const refresh = () => {
      const extra = options.filter((o) => picked.has(o.id)).reduce((s, o) => s + o.price, 0);
      ok.disabled = st.blocked;
      ok.textContent = st.blocked ? 'Lựa chọn bắt buộc đã hết' : 'Thêm vào phiếu · ' + money(p.price + extra);
    };

    const body = h('div', { class: 'st-opts-form' });
    for (const [group, list] of groupBy(options)) {
      const single = list.some((o) => o.singleChoice);
      body.append(h('fieldset', { class: 'st-opt-group', 'data-group': group },
        h('legend', null, group + (single ? ' (chọn 1)' : ' (chọn nhiều)')),
        list.map((o) => {
          const input = h('input', { type: single ? 'radio' : 'checkbox', name: 'opt-' + group, value: String(o.id), disabled: off.has(o.id) });
          input.checked = picked.has(o.id);
          input.addEventListener('change', () => {
            if (single) list.forEach((x) => picked.delete(x.id));
            if (input.checked) picked.add(o.id); else picked.delete(o.id);
            refresh();
          });
          return h('label', { class: 'st-opt-row' + (off.has(o.id) ? ' sold-out' : ''), 'data-option': o.name },
            input, h('span', { class: 'grow' }, o.name),
            h('span', { class: 'st-opt-price' }, off.has(o.id) ? 'Hết' : o.price ? '+' + money(o.price) : 'Miễn phí'));
        })));
    }
    const sh = sheet({ title: p.name, body, footer: ok, onClose: () => finish(null) });
    ok.addEventListener('click', () => {
      const chosen = options.filter((o) => picked.has(o.id));
      finish({ ids: chosen.map((o) => o.id), text: chosen.map((o) => o.name).join(', '), price: chosen.reduce((s, o) => s + o.price, 0) });
      sh.close();
    });
    refresh();
  });
}
