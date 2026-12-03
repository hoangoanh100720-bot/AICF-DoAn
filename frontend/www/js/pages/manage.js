/**
 * THỰC ĐƠN & BÀN (chủ quán / quản lý): 4 thẻ Món / Topping / Danh mục / Bàn.
 * Cả 4 đều dựng từ crudPage() - VÍ DỤ TÁI SỬ DỤNG phía app: mỗi mục chỉ cần mô tả trường form và cách hiển thị 1 thẻ,
 * còn danh sách / thêm / sửa / xóa / xác nhận / báo lỗi đã có sẵn (giống CrudController + CrudService ở backend).
 */
import { h, mount } from '../core/dom.js';
import { money } from '../core/format.js';
import { categoryRepo, ingredientRepo, optionRepo, productRepo, tableRepo } from '../data/repositories.js';
import { pill, productThumb, toolbar } from '../ui/components.js';
import { crudPage } from '../ui/crud-page.js';

const RESOURCES = {
  products: () => crudPage({
    singular: 'món', repo: productRepo, emptyIcon: 'coffee',
    defaults: { available: true },
    // Trường "Danh mục" là ô chọn: danh sách lựa chọn tải từ máy chủ mỗi lần mở form
    fields: async () => [
      { name: 'name', label: 'Tên món', required: true },
      { name: 'categoryId', label: 'Danh mục', type: 'select', required: true,
        options: (await categoryRepo.list()).map((c) => ({ value: c.id, label: `${c.icon || ''} ${c.name}` })) },
      { name: 'price', label: 'Giá (đồng)', type: 'number', required: true, min: 0 },
      { name: 'description', label: 'Mô tả', type: 'textarea', hint: 'Trợ lý AI dùng mô tả này để tư vấn món cho khách' },
      { name: 'imageUrl', label: 'Link ảnh', hint: 'vd /img/latte.jpg hoặc https://...' },
      { name: 'available', label: 'Đang bán', type: 'switch', hint: 'Tắt khi hết nguyên liệu: món hiện "Tạm hết", không gọi được' },
    ],
    item: (p) => ({
      title: p.name,
      sub: `${p.categoryName} · ${money(p.price)}`,
      thumb: productThumb(p),
      meta: !p.available ? pill('Tạm hết', 'warn') : p.bestSeller ? pill('Bán chạy', 'info') : null,
    }),
  }),

  // Size / topping: giá cộng vào món; áp cho 1 danh mục hoặc mọi món; có thể trừ kho 1 nguyên liệu (pages/options.js khi gọi món)
  options: () => crudPage({
    singular: 'tùy chọn', repo: optionRepo, emptyIcon: 'coffee',
    defaults: { price: 0, singleChoice: false, available: true, sortOrder: 0 },
    fields: async () => {
      const [cats, ings] = await Promise.all([categoryRepo.list(), ingredientRepo.list()]);
      return [
        { name: 'groupName', label: 'Nhóm', required: true, placeholder: 'Size / Topping', hint: 'Các tùy chọn cùng tên nhóm hiện chung 1 khối khi gọi món' },
        { name: 'name', label: 'Tên tùy chọn', required: true, placeholder: 'Trân châu đường đen' },
        { name: 'price', label: 'Giá cộng thêm (đồng)', type: 'number', required: true, min: 0 },
        { name: 'singleChoice', label: 'Nhóm chỉ chọn 1', type: 'switch', hint: 'Bật cho Size (M / L): lựa chọn đầu tiên còn bán được chọn sẵn' },
        { name: 'categoryId', label: 'Áp cho danh mục', type: 'select', hint: 'Để trống = áp cho mọi món',
          options: cats.map((c) => ({ value: c.id, label: `${c.icon || ''} ${c.name}` })) },
        { name: 'ingredientId', label: 'Trừ kho nguyên liệu', type: 'select', hint: 'Để trống = không trừ kho',
          options: ings.map((i) => ({ value: i.id, label: `${i.name} (${i.unit})` })) },
        { name: 'ingredientQty', label: 'Lượng nguyên liệu cho 1 phần', type: 'number', min: 0, step: 'any',
          hint: 'vd 30 (g trân châu). Kho còn ít hơn 1 phần thì tùy chọn hiện "Hết"' },
        { name: 'sortOrder', label: 'Thứ tự trong nhóm', type: 'number', hint: 'Số nhỏ hiện trước' },
        { name: 'available', label: 'Đang bán', type: 'switch', hint: 'Tắt: không hiện khi gọi món, bill cũ vẫn giữ' },
      ];
    },
    item: (o) => ({
      title: o.name,
      sub: `${o.groupName}${o.singleChoice ? ' (chọn 1)' : ''} · +${money(o.price)} · ${o.categoryName || 'Mọi món'}`
        + (o.ingredientName ? ` · trừ ${o.ingredientQty} ${o.ingredientUnit} ${o.ingredientName}` : ''),
      meta: !o.available ? pill('Ngừng bán', 'warn') : o.soldOut ? pill('Hết nguyên liệu', 'bad') : null,
    }),
  }),

  categories: () => crudPage({
    singular: 'danh mục', repo: categoryRepo, emptyIcon: 'book',
    defaults: { sortOrder: 0 },
    fields: [
      { name: 'name', label: 'Tên danh mục', required: true },
      { name: 'icon', label: 'Biểu tượng (emoji)', placeholder: '☕' },
      { name: 'description', label: 'Mô tả' },
      { name: 'sortOrder', label: 'Thứ tự hiển thị', type: 'number', hint: 'Số nhỏ hiện trước' },
    ],
    item: (c) => ({ title: `${c.icon || ''} ${c.name}`.trim(), sub: c.description }),
  }),

  tables: () => crudPage({
    singular: 'bàn', repo: tableRepo, emptyIcon: 'grid',
    defaults: { seats: 4, active: true },
    fields: [
      { name: 'name', label: 'Tên bàn', required: true, placeholder: 'Bàn 07' },
      { name: 'area', label: 'Khu vực', placeholder: 'Trong nhà / Sân vườn', hint: 'Sơ đồ bàn nhóm các bàn theo khu vực' },
      { name: 'seats', label: 'Số chỗ', type: 'number', required: true, min: 1, max: 50 },
      { name: 'active', label: 'Đang sử dụng', type: 'switch', hint: 'Tắt để ẩn bàn khỏi sơ đồ (đang sửa, cất đi...)' },
    ],
    item: (t) => ({ title: t.name, sub: `${t.area || 'Chưa đặt khu vực'} · ${t.seats} chỗ`, meta: t.active ? null : pill('Tạm ngưng', 'warn') }),
  }),
};

export function render(ctx) {
  let current = RESOURCES[ctx.query.tab] ? ctx.query.tab : 'products';
  const box = h('div');
  const seg = h('div', { class: 'st-seg' });
  const draw = () => {
    mount(seg, [['products', 'Món'], ['options', 'Topping'], ['categories', 'Danh mục'], ['tables', 'Bàn']].map(([k, label]) =>
      h('button', { class: 'st-seg-btn' + (k === current ? ' on' : ''), type: 'button', 'data-tab': k,
        onclick: () => { current = k; draw(); } }, label)));
    mount(box, RESOURCES[current]());
  };
  draw();
  return h('section', { 'aria-label': 'Thực đơn và bàn' }, toolbar('Thực đơn & bàn'), seg, box);
}
