# Cơ sở dữ liệu

Hệ thống dùng **2 CSDL SQLite**:

| CSDL | Nằm ở | Vai trò |
|---|---|---|
| `aicf-ban-hang.db` | máy chủ (`backend/data/`) | Dữ liệu chính, dùng chung cho mọi người dùng. Tạo và nâng cấp bằng **Flyway** từ các file trong `backend/src/main/resources/db/migration/` |
| `aicf_local` | trong điện thoại (app Android) | Dữ liệu cục bộ: phiên đăng nhập, phiếu gọi món đang chọn dở, thực đơn lưu tạm để dùng khi mạng chập chờn. Tạo bởi `frontend/www/js/data/local-db.js` |

## 1. CSDL máy chủ

### Quy ước
- Khóa chính `id INTEGER PRIMARY KEY AUTOINCREMENT`.
- Ngày giờ lưu `TEXT` dạng `YYYY-MM-DD HH:MM:SS` (giờ Việt Nam) → đọc được bằng mắt, so sánh theo chữ vẫn đúng thứ tự thời gian. Java đổi qua lại bằng `LocalDateTimeConverter`.
- Đúng/sai lưu `INTEGER` 0/1; tiền lưu `INTEGER` đơn vị đồng.
- Giá trị liệt kê (vai trò, trạng thái) lưu `TEXT` + ràng buộc `CHECK`.
- Bật `PRAGMA foreign_keys=ON` (trên URL kết nối) để SQLite kiểm tra khóa ngoại.
- Cấu trúc bảng đi theo **từng bước nâng cấp (Flyway)**: mỗi bước 1 file, mỗi file chỉ chạy **1 lần** cho mỗi CSDL (ghi vào bảng `flyway_schema_history`):

  | File (`db/migration/`) | Nội dung |
  |---|---|
  | `V1__luoc_do_ban_dau.sql` | 13 bảng ban đầu, chú thích từng cột |
  | `V2__trang_thai_tung_mon.sql` | `order_items.made_at`, `served_at` (trạng thái từng món); `request_id` ở `orders` và `order_items` (chống gửi trùng); suy ra trạng thái món cho dữ liệu cũ |
  | `V3__tuy_chon_mon_topping.sql` | bảng `product_options` (size, topping), `order_item_options` (món nào chọn tùy chọn nào); `order_items.options_text`, `options_price` (chụp lại tùy chọn lúc gọi) |
  | `afterMigrate__du_lieu_mau.sql` | dữ liệu mẫu, chạy sau mỗi lần khởi động, chỉ thêm khi bảng còn trống (size / topping mẫu chỉ tạo 1 lần, đánh dấu `seed.product_options` trong `app_settings`) |

  Đổi cấu trúc về sau: thêm file `V4__mo_ta.sql`, **không sửa** file đã chạy. CSDL tạo từ bản trước khi có Flyway được coi là bước 0, rồi chạy V1 (`CREATE … IF NOT EXISTS` nên không đụng bảng đã có), V2, V3 → giữ nguyên dữ liệu.

### Sơ đồ quan hệ (ERD)

```mermaid
erDiagram
    users ||--o{ orders : "mở bill (created_by)"
    users ||--o{ chat_messages : "trò chuyện"
    users ||--o{ device_tokens : "có thiết bị"
    users ||--o{ notifications : "nhận"
    categories ||--o{ products : "gồm"
    dining_tables |o--o{ orders : "bill của bàn"
    orders ||--|{ order_items : "gồm"
    products |o--o{ order_items : "được gọi"
    orders |o--o{ notifications : "liên quan"
    products ||--o{ recipe_items : "công thức"
    ingredients ||--o{ recipe_items : "dùng trong"
    ingredients ||--o{ stock_movements : "lịch sử kho"
    order_items |o--o{ stock_movements : "trừ kho khi pha xong"
    users |o--o{ stock_movements : "người nhập / kiểm"
    categories |o--o{ product_options : "áp cho (NULL = mọi món)"
    ingredients |o--o{ product_options : "topping trừ kho"
    order_items ||--o{ order_item_options : "đã chọn"
    product_options ||--o{ order_item_options : "được chọn"

    users { INTEGER id PK
      TEXT username UK
      TEXT password_hash
      TEXT full_name
      TEXT email UK
      TEXT role
      TEXT firebase_uid UK
      INTEGER active }
    categories { INTEGER id PK
      TEXT name UK
      TEXT icon
      INTEGER sort_order }
    products { INTEGER id PK
      INTEGER category_id FK
      TEXT name
      INTEGER price
      TEXT image_url
      INTEGER available }
    dining_tables { INTEGER id PK
      TEXT name UK
      TEXT area
      INTEGER seats
      INTEGER active }
    orders { INTEGER id PK
      TEXT code UK
      INTEGER created_by FK
      INTEGER table_id FK
      TEXT order_type
      TEXT status
      INTEGER total_amount
      TEXT payment_method
      INTEGER paid
      TEXT paid_at
      INTEGER amount_received
      TEXT cancel_reason
      TEXT request_id UK }
    order_items { INTEGER id PK
      INTEGER order_id FK
      INTEGER product_id FK
      TEXT product_name
      INTEGER unit_price
      INTEGER quantity
      TEXT made_at
      TEXT served_at
      TEXT request_id
      TEXT options_text
      INTEGER options_price }
    product_options { INTEGER id PK
      TEXT group_name
      TEXT name
      INTEGER price
      INTEGER single_choice
      INTEGER category_id FK
      INTEGER ingredient_id FK
      REAL ingredient_qty
      INTEGER available
      INTEGER sort_order }
    order_item_options { INTEGER order_item_id PK
      INTEGER option_id PK }
    chat_messages { INTEGER id PK
      INTEGER user_id FK
      TEXT role
      TEXT content
      TEXT mode }
    device_tokens { INTEGER id PK
      INTEGER user_id FK
      TEXT token UK
      TEXT platform }
    notifications { INTEGER id PK
      INTEGER user_id FK
      TEXT title
      TEXT body
      INTEGER order_id FK
      INTEGER is_read }
    app_settings { TEXT setting_key PK
      TEXT setting_value }
    ingredients { INTEGER id PK
      TEXT name UK
      TEXT unit
      REAL stock
      REAL min_stock }
    recipe_items { INTEGER id PK
      INTEGER product_id FK
      INTEGER ingredient_id FK
      REAL quantity }
    stock_movements { INTEGER id PK
      INTEGER ingredient_id FK
      REAL change_qty
      TEXT reason
      INTEGER order_item_id FK
      TEXT order_code
      INTEGER created_by FK
      REAL stock_after }
```

### Các bảng

| Bảng | Ý nghĩa | Điểm đáng chú ý |
|---|---|---|
| `users` | Tài khoản người trong quán | `password_hash` băm BCrypt; `role` ∈ OWNER (chủ quán) / MANAGER (quản lý) / STAFF (nhân viên bán hàng); `email` trùng tài khoản Google thì đăng nhập Google được, `firebase_uid` lưu liên kết; `active` = 0 khi nhân viên nghỉ (giữ lịch sử đơn) |
| `categories` | Danh mục món | `name` UNIQUE; không xóa được khi còn món (`ON DELETE RESTRICT` + kiểm tra ở service) |
| `products` | Món | `price ≥ 0`; `available` = 0 thì món hiện "Tạm hết", không gọi được; chỉ mục `idx_products_category` |
| `dining_tables` | Bàn | `area` để nhóm bàn theo khu vực trên sơ đồ bàn; đặt tên không dùng `tables` để tránh nhầm với khái niệm "bảng" |
| `orders` | Bill của 1 bàn / 1 đơn mang đi | `created_by` = nhân viên mở bill; `code` dạng `DH<ngày>-<id>`; `status` theo máy trạng thái NEW→PREPARING→READY→SERVED→COMPLETED (hoặc CANCELLED); mỗi bàn tối đa 1 bill đang mở; `total_amount` do máy chủ tính; `paid_at` + `payment_method` + `amount_received` khi thu tiền; hủy bắt buộc `cancel_reason`; `request_id` (UNIQUE) = mã chống gửi trùng khi mở bill; chỉ mục theo `created_by`, `status`, `created_at`, `paid_at` (doanh thu theo ngày) |
| `order_items` | Dòng món | **chụp lại** `product_name`, `unit_price` lúc gọi món → đổi giá sau này không làm sai đơn cũ; `ON DELETE CASCADE` theo đơn; **trạng thái riêng từng món**: `made_at` (quầy bấm Xong), `served_at` (đã mang ra) → khách gọi thêm thì quầy chỉ thấy món mới, món đã pha không bớt được; `request_id` = mã chống gửi trùng của lần gọi thêm |
| `chat_messages` | Lịch sử chat AI | `role` USER/ASSISTANT; `mode` LLM (AI thật) / OFFLINE (chế độ cơ bản) |
| `device_tokens` | Mã FCM của thiết bị | `token` UNIQUE – đăng nhập tài khoản khác trên cùng máy thì mã chuyển chủ; mã Firebase báo hết hiệu lực được tự xóa |
| `notifications` | Hộp thư trong app | đơn mới / gọi thêm (cho quầy pha chế), đồ đã xong (cho người mở bill), đơn hủy (cho chủ quán, quản lý); luôn lưu kể cả khi chưa bật Firebase |
| `app_settings` | Cấu hình khóa/giá trị | tên quán, giờ mở cửa, dịch vụ AI, khóa API, **tài khoản nhận tiền VietQR** (`bank.bin`, `bank.account`, `bank.holder`)… chủ quán sửa trên app |
| `ingredients` | Nguyên liệu trong kho | `stock`, `min_stock` kiểu REAL (có số lẻ: 0,5 quả cam); dưới `min_stock` thì báo "sắp hết"; `stock` chỉ đổi qua nhập hàng / kiểm kho / pha món để luôn có lịch sử |
| `recipe_items` | Công thức món | 1 phần món dùng bao nhiêu nguyên liệu; UNIQUE (`product_id`, `ingredient_id`); xóa món thì xóa công thức (CASCADE), nguyên liệu còn trong công thức thì không xóa được (RESTRICT) |
| `stock_movements` | Lịch sử xuất / nhập kho | nguyên liệu đã có lịch sử thì **không xóa được** (giữ số liệu báo cáo / dự báo); `reason` SALE (pha món, gồm cả nguyên liệu của topping) / IMPORT (nhập hàng) / ADJUST (kiểm kho); SALE gắn `order_item_id` → mỗi món chỉ bị trừ kho 1 lần; `stock_after` = tồn kho ngay sau lần đó; lượng SALE 7 ngày gần nhất là cơ sở để AI gợi ý nhập hàng |
| `product_options` | Tùy chọn món có giá: size, topping | `group_name` gom thành nhóm (Size, Topping…); `single_choice` = 1 thì nhóm chỉ chọn 1; `category_id` NULL = áp cho mọi món (xóa danh mục thì CASCADE); `ingredient_id` + `ingredient_qty` = trừ kho khi pha xong (nguyên liệu đang dùng thì không xóa được – RESTRICT); kho còn ít hơn 1 phần hoặc `available` = 0 thì app hiện "Hết" |
| `order_item_options` | Món nào đã chọn tùy chọn nào | khóa chính ghép (`order_item_id`, `option_id`); bớt món thì CASCADE; tùy chọn đã có ở đây thì không xóa được (RESTRICT) – chỉ ngừng bán. Tên + giá tùy chọn lúc gọi được **chụp lại** ở `order_items.options_text`, `options_price` |

Chú thích **từng cột** nằm ngay trong [`V1__luoc_do_ban_dau.sql`](../backend/src/main/resources/db/migration/V1__luoc_do_ban_dau.sql), [`V2__trang_thai_tung_mon.sql`](../backend/src/main/resources/db/migration/V2__trang_thai_tung_mon.sql) và [`V3__tuy_chon_mon_topping.sql`](../backend/src/main/resources/db/migration/V3__tuy_chon_mon_topping.sql).

### Truy vấn tiêu biểu (JPQL trong repository)

```sql
-- Doanh thu trong khoảng thời gian = bill đã thu tiền, không tính bill hủy (OrderRepository.revenueBetween)
SELECT COALESCE(SUM(o.totalAmount), 0) FROM CustomerOrder o
WHERE o.paid = true AND o.status <> CANCELLED AND o.paidAt >= :from AND o.paidAt < :to

-- Món bán chạy (OrderItemRepository.topProducts) – GROUP BY trên tên món đã chụp lại, tiền tính cả topping
SELECT new TopProduct(i.productName, SUM(i.quantity), SUM((i.unitPrice + i.optionsPrice) * i.quantity))
FROM OrderItem i JOIN i.order o
WHERE o.paid = true AND o.status <> CANCELLED AND o.paidAt >= :from AND o.paidAt < :to
GROUP BY i.productName ORDER BY SUM(i.quantity) DESC

-- Lượng nguyên liệu đã dùng để pha món từ 7 ngày trước (StockMovementRepository.usageSince) -> gợi ý nhập hàng
SELECT m.ingredient.id, -SUM(m.changeQty) FROM StockMovement m
WHERE m.reason = SALE AND m.createdAt >= :from GROUP BY m.ingredient.id
```

## 2. CSDL trong điện thoại (`aicf_local`)

```sql
CREATE TABLE kv (key TEXT PRIMARY KEY, value TEXT NOT NULL);
  -- session.token, session.user, server_url, push.token, draft.target, draft.requestId, cache.options (size / topping)
CREATE TABLE cart_lines (line_key TEXT PRIMARY KEY,           -- "7|4,5" = món 7 + tùy chọn 4, 5
                         product_id INTEGER NOT NULL, name TEXT NOT NULL, price INTEGER NOT NULL, image_url TEXT,
                         quantity INTEGER NOT NULL CHECK (quantity > 0), note TEXT,
                         option_ids TEXT, options_text TEXT, options_price INTEGER NOT NULL DEFAULT 0);
CREATE TABLE cached_products (id INTEGER PRIMARY KEY, json TEXT NOT NULL, cached_at TEXT NOT NULL);
```

- `cart_lines` là **phiếu gọi món đang chọn dở** của 1 bàn (`kv.draft.target` = "table:3" / "order:12" / "takeaway"): app bị tắt giữa chừng, mở lại cùng bàn vẫn còn món. Mỗi dòng = 1 món + 1 bộ tùy chọn: cùng món khác size (Size M / Size L) là 2 dòng. Khi gửi chỉ gửi `productId` + `quantity` + ghi chú + `optionIds`, máy chủ tự lấy giá thật. (Bảng `cart_items` của bản trước khi có topping được bỏ khi mở app.)
- `kv.draft.requestId` = **mã chống gửi trùng** của phiếu: gửi lỗi (mạng chậm) rồi bấm gửi lại thì gửi cùng mã, máy chủ không thêm món lần 2; sửa phiếu thì đổi mã mới, gửi thành công thì xóa.
- Mạng chập chờn: màn Chọn món đọc `cached_products` và hiện dải báo "Đang mất mạng".
- PWA trên trình duyệt dùng localStorage với **cùng các hàm** (`kvGet`, `cartList`, `cacheProducts`…) – mẫu Adapter, phần còn lại của app không cần biết bên dưới là gì.
