# REST API

App bán hàng **nội bộ** của quán: chủ quán (`OWNER`), quản lý (`MANAGER`), nhân viên bán hàng (`STAFF`). Không có API cho khách hàng.

- Backend: **Spring Boot 3 (Java 21)**, địa chỉ gốc `http://localhost:8090`.
- Tài liệu tương tác (Swagger UI): `/swagger-ui.html` · đặc tả OpenAPI 3: `/v3/api-docs` (nhập được vào Postman).
- **71 API, 46 đường dẫn, 13 nhóm** (đúng như các nhóm 01–13 trên trang Swagger).
- Dữ liệu vào/ra: JSON (UTF-8). Ngày giờ dạng ISO `2026-10-25T09:30:00`. Tiền: số nguyên, đơn vị đồng.
- Xác thực: header `Authorization: Bearer <token>` (token lấy từ `/api/auth/register`, `/api/auth/firebase` hoặc `/api/auth/login`, hạn 72 giờ).
- Ký hiệu quyền: 🌐 mọi người · 🔑 đã đăng nhập (mọi vai trò) · 👔 `OWNER` hoặc `MANAGER` · 👑 chỉ `OWNER`.

Tài khoản mẫu: `chu / chu123` (chủ quán) · `quanly / quanly123` (quản lý) · `nhanvien / nhanvien123` (nhân viên).

## Quy ước REST

| Phương thức | Ý nghĩa | Mã thành công |
|---|---|---|
| `GET` | đọc | 200 |
| `POST` | tạo mới / thực hiện hành động | 201 (tạo mới) hoặc 200 |
| `PUT` | thay toàn bộ | 200 |
| `PATCH` | sửa một phần (vd chỉ trạng thái) | 200 |
| `DELETE` | xóa | 204 (không có nội dung) hoặc 200 kèm dữ liệu mới |

Lỗi luôn cùng 1 dạng:

```json
{ "status": 409, "error": "Conflict", "message": "Bàn 02 đang có bill, hãy thêm món vào bill đó",
  "details": [], "timestamp": "2026-10-25T09:30:00" }
```

| Mã | Khi nào |
|---|---|
| 400 | dữ liệu sai (`details` liệt kê từng trường, vd `"name: không được để trống"`), tiền khách đưa chưa đủ |
| 401 | chưa đăng nhập / token sai / hết hạn / sai mật khẩu |
| 403 | không đủ quyền (vd nhân viên xem doanh thu, quản lý tạo tài khoản quản lý, tài khoản bị khóa) |
| 404 | không tìm thấy |
| 409 | xung đột: trùng tên, bàn đang có bill, sai luồng trạng thái, hủy bill đã thu tiền, xóa dữ liệu đang được dùng |
| 503 | tính năng cần Firebase nhưng máy chủ chưa cấu hình |

## 01. Xác thực (3 API) – Google Firebase Authentication

| | API | Mô tả |
|---|---|---|
| 🌐 | `POST /api/auth/register` | **Đăng ký**: `{idToken, fullName, phone?}` (ID token Firebase ngay sau `createUserWithEmailAndPassword`) → 201 `{token, expiresAt, user}`. Tạo tài khoản Nhân viên, báo cho chủ quán / quản lý. Email đã có tài khoản → chỉ liên kết |
| 🌐 | `POST /api/auth/firebase` | **Đăng nhập Firebase** (email + mật khẩu hoặc Google): `{idToken}` → `{token, expiresAt, user}`. Email chưa đăng ký → 403 |
| 🌐 | `POST /api/auth/login` | Đăng nhập bằng tên đăng nhập + mật khẩu của hệ thống (tài khoản mẫu): `{username, password}` → `{token, expiresAt, user}` |

**Quên mật khẩu** không cần API: app gọi thẳng Firebase `sendPasswordResetEmail(email)`, Firebase gửi email có liên kết đặt mật khẩu mới.

```
Đăng ký:   app ──createUserWithEmailAndPassword──► Firebase ──ID token──► app ──POST /api/auth/register──► backend
                                                                                  (verifyIdToken bằng Firebase Admin SDK)
Đăng nhập: app ──signInWithEmailAndPassword─────► Firebase ──ID token──► app ──POST /api/auth/firebase──► backend ──JWT──► app
Quên MK:   app ──sendPasswordResetEmail─────────► Firebase ──email đặt lại mật khẩu──► hộp thư người dùng
```

```bash
curl -X POST http://localhost:8090/api/auth/login -H "Content-Type: application/json" \
     -d "{\"username\":\"nhanvien\",\"password\":\"nhanvien123\"}"
```

## 02. Người dùng (6 API)

| | API | Mô tả |
|---|---|---|
| 🔑 | `GET /api/users/me` | Hồ sơ của tôi |
| 🔑 | `PUT /api/users/me` | `{fullName, email?, phone?}` |
| 🔑 | `PUT /api/users/me/password` | `{currentPassword, newPassword}` → 204 |
| 👔 | `GET /api/users` | Danh sách tài khoản của quán |
| 👔 | `POST /api/users` | Tạo tài khoản `{username, password, fullName, role, phone?, email?}` → 201. Quản lý chỉ tạo được `STAFF` |
| 👔 | `PUT /api/users/{id}` | `{fullName, phone?, role, active, newPassword?}` – đổi vai trò, khóa / mở khóa, cấp lại mật khẩu. Quản lý chỉ sửa được tài khoản `STAFF`; không ai tự khóa / tự hạ quyền mình |

## 03–05. Danh mục, Món, Bàn (CRUD tổng quát – cùng 5 API cho cả 3 tài nguyên)

| | API | Mô tả |
|---|---|---|
| 🔑 | `GET /api/categories` · `GET /api/categories/{id}` | Danh mục |
| 👔 | `POST` / `PUT /{id}` / `DELETE /{id}` `/api/categories` | `{name, description?, icon?, sortOrder}`; xóa danh mục còn món → 409 |
| 🔑 | `GET /api/products?categoryId=&q=&available=true` | Món, lọc theo danh mục / từ khóa / đang bán. Mỗi món có `bestSeller` = top 3 bán chạy 30 ngày (nhãn "Bán chạy") |
| 👔 | `POST` / `PUT /{id}` / `DELETE /{id}` `/api/products` | `{categoryId, name, description?, price, imageUrl?, available}` |
| 🔑 | `GET /api/tables` · `GET /api/tables/{id}` | Bàn (sơ đồ bàn) |
| 👔 | `POST` / `PUT /{id}` / `DELETE /{id}` `/api/tables` | `{name, area?, seats, active}` |

## 06. Đơn hàng – bán hàng tại quán (8 API)

| | API | Mô tả |
|---|---|---|
| 🔑 | `POST /api/orders` | Mở bill cho bàn (`DINE_IN` + `tableId`) hoặc mang đi (`TAKEAWAY`) → 201, trạng thái `NEW`. Bàn đang có bill → 409. Gửi lại cùng `requestId` → trả bill đã mở lần trước (chống gửi trùng). Mỗi món có thể kèm `optionIds` (size, topping – xem nhóm 12) |
| 🔑 | `GET /api/orders/active` | Các bill đang mở (sơ đồ bàn, màn pha chế) |
| 🔑 | `GET /api/orders?date=2026-10-25` | Mọi đơn trong ngày (lịch sử) |
| 🔑 | `GET /api/orders/{id}` | Chi tiết 1 bill |
| 🔑 | `POST /api/orders/{id}/items` | Gọi thêm món `{items:[…], requestId?}`; bill đã pha xong quay về `NEW` để quầy thấy món mới, các món cũ giữ trạng thái riêng (`items[].stage`). Gửi lại cùng `requestId` → không thêm lần 2 |
| 🔑 | `DELETE /api/orders/{id}/items/{itemId}` | Bớt món gọi nhầm: chỉ món **chưa pha** (`stage = PENDING`), bill còn `NEW`, chưa thu tiền. Món đã pha / đã mang ra → 409 |
| 🔑 | `PATCH /api/orders/{id}/status` | `{status, cancelReason}`: `NEW → PREPARING → READY → SERVED`, hoặc `CANCELLED` (**bắt buộc** `cancelReason`, thiếu → 400). Nhân viên chỉ hủy bill chưa có món nào pha; quản lý / chủ quán hủy mọi bill chưa thu tiền |
| 🔑 | `POST /api/orders/{id}/pay` | Thu tiền `{paymentMethod: CASH\|BANK_TRANSFER\|E_WALLET, amountReceived?, expectedTotal?}` → `changeAmount` (tiền thối). `expectedTotal` = tổng app đang hiện; khác tổng hiện tại (vừa có người thêm / bớt món) → 409 |
| 🔑 | `GET /api/orders/{id}/vietqr` | **Mã VietQR** chuyển khoản đúng số tiền: `{amount, bankName, accountNo, accountName, content, payload, svg}`. `content` = mã đơn không dấu; `payload` = chuỗi EMVCo / NAPAS; `svg` = ảnh mã QR. 409 nếu đã thu tiền / đã hủy / chưa cài tài khoản nhận tiền |

Vòng đời: bill **hoàn tất** (`COMPLETED`, bàn trống lại) khi đã phục vụ (`SERVED`) **và** đã thu tiền – máy chủ tự chuyển, không ai chuyển tay.

```json
POST /api/orders
{ "orderType": "DINE_IN", "tableId": 2, "requestId": "6f1c2e0a-5b7d-4c1e-9a43-2d8f0b6e7a11",
  "items": [ { "productId": 1, "quantity": 2, "note": "ít đá" }, { "productId": 4, "quantity": 1 } ] }
→ 201
{ "id": 7, "code": "DH20261025-0007", "createdByName": "Nhân viên bán hàng", "tableName": "Bàn 02",
  "status": "NEW", "statusLabel": "Chờ pha", "totalAmount": 103000, "itemCount": 3, "paid": false,
  "items": [ { "productName": "Cà phê sữa đá", "unitPrice": 29000, "quantity": 2, "lineTotal": 58000, "note": "ít đá",
               "stage": "PENDING", "stageLabel": "Chờ pha", "madeAt": null, "servedAt": null }, … ] }

POST /api/orders/7/pay   { "paymentMethod": "CASH", "amountReceived": 200000, "expectedTotal": 103000 }
→ 200  { …, "paid": true, "paymentMethod": "CASH", "amountReceived": 200000, "changeAmount": 97000 }

PATCH /api/orders/8/status   { "status": "CANCELLED", "cancelReason": "Khách đổi ý" }
→ 200  { …, "status": "CANCELLED", "cancelReason": "Khách đổi ý" }
```

**Trạng thái từng món** (`items[].stage`): `PENDING` (chờ pha) → `READY` (quầy bấm Xong, chờ mang ra) → `SERVED` (đã mang ra).
Bill `SERVED` mà khách gọi thêm: bill về `NEW`, món mới `PENDING`, các ly cũ vẫn `SERVED` – màn Pha chế chỉ hiện món `PENDING`.

**Chống gửi trùng** (`requestId`, tối đa 64 ký tự, không bắt buộc): app tạo 1 mã cho mỗi phiếu gọi món và giữ nguyên khi bấm gửi lại.
Mạng chậm, máy chủ đã lưu nhưng app không nhận được trả lời → lần gửi lại cùng mã nhận đúng bill đó, không thêm món lần 2.

Mở bill / gọi thêm → thông báo cho cả quán (quầy pha chế); bill pha xong → báo người mở bill mang ra; hủy bill → báo chủ quán / quản lý.

Bill chuyển sang `READY` (quầy bấm "Xong") → **kho tự trừ nguyên liệu** theo công thức của từng món (mỗi món 1 lần, món gọi thêm được trừ khi pha xong lần sau).

## 07. Thông báo & FCM (6 API)

| | API | Mô tả |
|---|---|---|
| 🔑 | `GET /api/notifications?limit=30` | Hộp thư |
| 🔑 | `GET /api/notifications/unread-count` | `{unread}` |
| 🔑 | `POST /api/notifications/{id}/read` | Đánh dấu đã đọc |
| 🔑 | `POST /api/notifications/read-all` | Đánh dấu tất cả |
| 🔑 | `POST /api/devices` | Lưu mã FCM: `{token, platform: WEB\|ANDROID\|IOS}` → 204 |
| 🔑 | `DELETE /api/devices?token=…` | Gỡ mã khi đăng xuất → 204 |

## 08. Chat AI (4 API)

| | API | Mô tả |
|---|---|---|
| 🔑 | `GET /api/chat/status` | `{mode: LLM\|OFFLINE, provider, suggestions[]}` |
| 🔑 | `POST /api/chat` | `{message}` → `{reply, mode, notice?, suggestions[]}` |
| 🔑 | `GET /api/chat?limit=50` | Lịch sử |
| 🔑 | `DELETE /api/chat` | Xóa lịch sử → 204 |

Công cụ dữ liệu của AI: `get_menu`, `get_shop_info`, `get_open_orders`, `get_table_status` (mọi vai trò), `get_sales_summary` (chỉ chủ quán / quản lý).

## 09. Thống kê (1 API)

| | API | Mô tả |
|---|---|---|
| 👔 | `GET /api/stats/dashboard?date=` | `{revenue, cashRevenue, transferRevenue, paidCount, orderCount, completedCount, cancelledCount, activeCount, topProducts[], last7Days[]}` – doanh thu tính theo giờ thu tiền |

## 10. Hệ thống & cài đặt (5 API)

| | API | Mô tả |
|---|---|---|
| 🌐 | `GET /api/health` | `{status: "UP"}` – app Android dùng để kiểm tra địa chỉ máy chủ |
| 🌐 | `GET /api/shop` | `{name, address, hours, openNow, firebaseEnabled, aiMode}` (`openNow`: đang trong giờ mở cửa) |
| 👑 | `PUT /api/settings/shop` | `{name, address, hours}` |
| 👑 | `GET /api/settings/ai` | `{provider, geminiModel, geminiKeySet, claudeModel, claudeKeySet}` (không trả khóa) |
| 👑 | `GET /api/settings/bank` | Tài khoản nhận tiền VietQR `{bankBin, bankName, accountNo, accountName, configured}` |
| 👑 | `PUT /api/settings/bank` | `{bankBin (6 số, vd 970436 Vietcombank), bankName, accountNo, accountName}`; gửi `""` để xóa. `{fromSePay: true}` = lấy tài khoản đã liên kết trên SePay (ngân hàng chỉ nhận qua VA thì lấy số VA); chưa nối SePay → 409 |
| 👑 | `PUT /api/settings/ai` | `{provider, geminiApiKey?, geminiModel?, claudeApiKey?, claudeModel?}` – khóa để trống = giữ nguyên |

## 11. Nguyên liệu – kho & công thức (11 API)

| | API | Mô tả |
|---|---|---|
| 🔑 | `GET /api/ingredients` · `GET /api/ingredients/{id}` | Nguyên liệu: `{name, unit, stock, minStock, low, usedIn}` (`low` = dưới ngưỡng, `usedIn` = số món dùng) |
| 👔 | `POST` / `PUT /{id}` / `DELETE /{id}` `/api/ingredients` | `{name, unit, stock (chỉ khi thêm mới), minStock}`. Sửa không đổi tồn kho; còn trong công thức thì không xóa được (409) |
| 👔 | `POST /api/ingredients/{id}/import` | Nhập hàng `{quantity, note?}` → tồn kho + quantity |
| 👔 | `POST /api/ingredients/{id}/adjust` | Kiểm kho `{actualStock, note?}` → tồn kho = số đếm thực tế, ghi chênh lệch |
| 🔑 | `GET /api/ingredients/movements?ingredientId=&limit=100` | Lịch sử: `{change, reason: SALE\|IMPORT\|ADJUST, stockAfter, orderCode, byName, createdAt}` |
| 🔑 | `GET /api/ingredients/forecast` | **Gợi ý nhập hàng**: mỗi nguyên liệu `{stock, usedLast7Days, avgPerDay, daysLeft, suggestImport, status: OUT\|LOW\|OK}`; `suggestImport` = đủ dùng 7 ngày tới + giữ mức tối thiểu |
| 🔑 | `GET /api/products/{id}/recipe` | Công thức món `{lines: [{ingredientId, ingredientName, unit, quantity}]}` |
| 👔 | `PUT /api/products/{id}/recipe` | `{lines: [{ingredientId, quantity}]}` – thay toàn bộ; mỗi nguyên liệu 1 dòng (trùng → 400) |

Tồn kho xuống dưới `minStock` → chủ quán / quản lý nhận thông báo "Nguyên liệu sắp hết". Trợ lý AI có công cụ `get_inventory` (dùng chung số liệu với `/forecast`).

```json
GET /api/ingredients/forecast
→ { "basedOnDays": 7, "outCount": 0, "lowCount": 1, "items": [
    { "name": "Sữa đặc", "unit": "ml", "stock": 290, "minStock": 800, "usedLast7Days": 2710, "avgPerDay": 387.14,
      "daysLeft": 0.75, "suggestImport": 3300, "status": "LOW", "statusLabel": "Sắp hết" }, … ] }
```

Không xóa được nguyên liệu đang có trong công thức, đang được 1 tùy chọn (topping) trừ kho, hoặc **đã có lịch sử kho** (409) – để giữ số liệu báo cáo và gợi ý nhập hàng.

## 12. Tùy chọn món – size, topping (5 API, CRUD tổng quát)

| | API | Mô tả |
|---|---|---|
| 🔑 | `GET /api/product-options[?categoryId=2]` · `GET /api/product-options/{id}` | Tùy chọn `{groupName, name, price, singleChoice, categoryId, categoryName, ingredientId, ingredientName, ingredientQty, available, soldOut, sortOrder}`, xếp theo nhóm rồi thứ tự. `?categoryId=` = chỉ tùy chọn áp được cho món thuộc danh mục đó |
| 👔 | `POST` / `PUT /{id}` `/api/product-options` | `{groupName, name, price, singleChoice, categoryId?, ingredientId?, ingredientQty?, available, sortOrder}`. Trùng tên trong cùng nhóm + cùng danh mục → 409; có `ingredientId` mà thiếu `ingredientQty` → 400 |
| 👔 | `DELETE /api/product-options/{id}` | Xóa. Đã có trong đơn → 409 (bill cũ cần biết đã chọn gì) – muốn ngừng bán thì sửa `available = false` |

- `categoryId = null` → áp cho **mọi món**; `singleChoice = true` → trong nhóm chỉ chọn 1 (Size M / L), app chọn sẵn lựa chọn đầu tiên còn bán.
- `soldOut = true` khi ngừng bán **hoặc** kho còn ít hơn 1 phần (`ingredient.stock < ingredientQty`) → app hiện "Hết", gọi món kèm tùy chọn đó → 409.
- Gọi món kèm tùy chọn: `POST /api/orders` (hoặc `/items`) với `items[].optionIds`. Máy chủ kiểm tra (áp đúng danh mục, còn bán, nhóm chọn 1 chỉ 1 lựa chọn, tối đa 10) và **tự tính giá**:

```json
POST /api/orders
{ "orderType": "TAKEAWAY", "items": [ { "productId": 7, "quantity": 2, "optionIds": [4, 5] } ] }
→ 201  { …, "totalAmount": 102000,
         "items": [ { "productName": "Trà sữa trân châu", "unitPrice": 35000, "quantity": 2,
                      "optionsText": "Size L, Trân châu đường đen", "optionsPrice": 16000, "optionIds": [4, 5],
                      "lineTotal": 102000, "stage": "PENDING", … } ] }
```

Thành tiền = (`unitPrice` + `optionsPrice`) × `quantity`. Quầy bấm "Xong" → trừ kho cả công thức món **và** nguyên liệu của topping (vd 30 g trân châu × 2). Trợ lý AI có công cụ `get_options`.

## 13. Thanh toán SePay – tự xác nhận chuyển khoản (4 API)

Mã VietQR (`GET /api/orders/{id}/vietqr`) đã có sẵn số tiền + nội dung = mã đơn. SePay theo dõi tài khoản ngân hàng của quán; tiền về có **nội dung chứa mã đơn chưa thu** và **đủ số tiền** → máy chủ tự ghi đã thu bằng `BANK_TRANSFER` (cả quán nhận thông báo "Đã nhận chuyển khoản"). Chuyển thiếu → không ghi, báo chủ quán / quản lý. Hướng dẫn cài từng bước: [Huong-dan-SePay.md](Huong-dan-SePay.md).

| | API | Mô tả |
|---|---|---|
| 🌐 | `POST /api/payments/sepay/webhook` | **SePay gọi tới** khi có giao dịch. Không dùng JWT mà header `Authorization: Apikey <khóa webhook>`. Trả `{"success": true}`; sai khóa → 401, chưa cài khóa → 403. Gửi lại cùng giao dịch không ghi 2 lần |
| 🔑 | `POST /api/payments/sepay/check/{orderId}` | App hỏi (4 giây 1 lần khi đang hiện mã QR): `{paid, autoConfirm, message, order}`. Có API Token thì máy chủ hỏi SePay `GET https://my.sepay.vn/userapi/transactions/list` (tối đa 1 lần / 3 giây) rồi đối chiếu |
| 👑 | `GET /api/settings/sepay` | `{apiTokenSet, webhookKeySet, webhookPath}` (không trả khóa) |
| 👑 | `PUT /api/settings/sepay` | `{apiToken?, webhookKey?, clear?}` – ô trống = giữ nguyên; `clear: true` = tắt SePay. Token mới được thử gọi SePay trước khi lưu (sai → 400) |

```json
POST /api/payments/sepay/webhook          (SePay gửi)
Authorization: Apikey khoa-bi-mat-cua-quan
{ "id": 92704, "gateway": "Vietcombank", "transactionDate": "2026-12-03 10:15:00", "accountNumber": "0123456789",
  "code": null, "content": "MBVCB.123 DH202612030007 CT tu NGUYEN VAN A", "transferType": "in",
  "transferAmount": 103000, "accumulated": 5103000, "referenceCode": "FT26337123456" }
→ 200 { "success": true }
```

Đối chiếu nội dung: bỏ dấu, không phân biệt hoa thường, bỏ qua `-` `.` và chữ ngân hàng tự thêm; sau mã đơn không được là chữ số (đơn `…-1000` không khớp nhầm giao dịch của đơn `…-10007`).
