# Luồng hoạt động các chức năng

App bán hàng **nội bộ** của quán cà phê: chủ quán mua về cho nhân viên bán hàng và quản lý dùng. Không có phần cho khách.

Các sơ đồ viết bằng **Mermaid**: GitHub và khung xem trước Markdown của VS Code tự vẽ thành hình.
Muốn chèn vào Word / PowerPoint: dán từng khối vào <https://mermaid.live> → *Actions* → tải PNG/SVG.

| # | Sơ đồ | Loại |
|---|---|---|
| 1 | [Kiến trúc tổng thể](#1-kiến-trúc-tổng-thể) | thành phần |
| 2 | [Điều hướng màn hình theo vai trò](#2-điều-hướng-màn-hình-theo-vai-trò) (2a vai trò, 2b router) | flowchart |
| 3 | [Xử lý 1 request REST (bảo mật JWT)](#3-xử-lý-1-request-rest-bảo-mật-jwt) | sequence |
| 4 | [Đăng nhập bằng mật khẩu](#4-đăng-nhập-bằng-mật-khẩu) | sequence |
| 5 | [Đăng nhập Google (Firebase)](#5-đăng-nhập-google-firebase-authentication) | sequence |
| 6 | [Một vòng bán hàng tại bàn](#6-một-vòng-bán-hàng-tại-bàn) | flowchart |
| 7 | [Mở bill (bên trong máy chủ)](#7-mở-bill-bên-trong-máy-chủ) | sequence |
| 8 | [Vòng đời trạng thái bill](#8-vòng-đời-trạng-thái-bill) | state |
| 9 | [Pha chế → phục vụ nhận thông báo](#9-pha-chế--phục-vụ-nhận-thông-báo) | sequence |
| 10 | [Thu tiền](#10-thu-tiền) | sequence |
| 11 | [Thông báo trong app + đẩy FCM](#11-thông-báo-trong-app--thông-báo-đẩy-fcm) | sequence |
| 12 | [Trợ lý AI](#12-trợ-lý-ai) | flowchart |
| 13 | [Quản lý thực đơn & bàn (CRUD tổng quát)](#13-quản-lý-thực-đơn--bàn-crud-tổng-quát) | sequence |
| 14 | [Quản lý tài khoản nhân viên](#14-quản-lý-tài-khoản-nhân-viên) | flowchart |
| 15 | [Tổng quan doanh thu](#15-tổng-quan-doanh-thu) | sequence |
| 16 | [Phiếu gọi món nháp + mạng chập chờn (SQLite trên máy)](#16-phiếu-gọi-món-nháp--mạng-chập-chờn-sqlite-trên-điện-thoại) | flowchart |

---

## 1. Kiến trúc tổng thể

Một máy chủ Spring Boot (cổng 8090) cung cấp REST API dùng chung cho mọi thiết bị trong quán.
App Android native (Java) gọi REST API qua Wi-Fi của quán bằng Retrofit.

```mermaid
flowchart TB
    subgraph DT["📱 ĐIỆN THOẠI / MÁY TÍNH BẢNG CỦA QUÁN (frontend)"]
        direction LR
        APP["App AICF Coffee<br/>Android native (Java)<br/>model · api (Retrofit) · db · ui"]
        LDB[("Lưu trên máy<br/>SQLite aicf_local.db: phiếu gọi món nháp<br/>SharedPreferences: phiên đăng nhập")]
        APP --- LDB
    end

    subgraph SV["🖥️ MÁY CHỦ SPRING BOOT :8090 (backend)"]
        direction LR
        WEB["Swagger UI<br/>tài liệu API"]
        API["REST API /api/** (67 API)<br/>Controller → Service → Repository"]
        DB[("SQLite<br/>aicf-ban-hang.db")]
        API --> DB
    end

    subgraph EXT["☁️ DỊCH VỤ NGOÀI (tùy chọn)"]
        direction LR
        FA["Firebase Auth<br/>đăng nhập Google"]
        FCM["Firebase Cloud Messaging<br/>thông báo đẩy"]
        AI["Gemini<br/>Trợ lý AI"]
    end

    APP -- "② gọi API: HTTP + JSON + JWT" --> API
    APP -. "③ đăng nhập Google → ID token" .-> FA
    API -. "④ kiểm tra ID token" .-> FA
    API -. "⑤ gửi thông báo" .-> FCM
    FCM -. "⑥ đẩy tới điện thoại" .-> APP
    API -. "⑦ câu hỏi + công cụ dữ liệu" .-> AI
```

---

## 2. Điều hướng màn hình theo vai trò

**2a. Mỗi vai trò thấy gì.** Màn chính (`MainActivity`) là lưới ô chức năng; mỗi ô gắn 1 quyền, người dùng thiếu quyền thì ô bị ẩn. Quyền mặc định của 6 vai trò (chủ quán chỉnh được ở màn Phân quyền):

```mermaid
flowchart TD
    START(["Mở app"]) --> HAS{"Đã đăng nhập?<br/>(token lưu trên máy)"}
    HAS -- "Chưa" --> L["🔐 Đăng nhập<br/>(tài khoản do chủ quán cấp)"]
    L -- "thành công" --> ROLE
    HAS -- "Rồi" --> ROLE{"Vai trò?"}
    ROLE -- "CASHIER" --> S["💵 THU NGÂN<br/>Bàn & gọi món · Pha chế · Đơn hàng<br/>Ca & két · Chấm công · Lịch ca & đơn · Trợ lý AI"]
    ROLE -- "BARISTA / WAITER / DELIVERY" --> B["☕ PHA CHẾ / PHỤC VỤ / GIAO HÀNG<br/>Bàn & gọi món · Đơn hàng · Chấm công · Lịch ca & đơn · Trợ lý AI<br/>+ Pha chế (pha chế) · + Thu tiền (phục vụ)"]
    ROLE -- "MANAGER" --> M["🧑‍💼 QUẢN LÝ<br/>như trên + Tổng quan · Thực đơn & bàn<br/>Kho nguyên liệu · Nhân viên · duyệt đơn, xếp ca, xem mọi ca"]
    ROLE -- "ADMIN" --> O["👑 CHỦ QUÁN<br/>mọi ô + Phân quyền · Cài đặt quán<br/>(ngân hàng, SePay, Gmail, AI)"]
    S -. "Đăng xuất" .-> L
    B -. "Đăng xuất" .-> L
    M -. "Đăng xuất" .-> L
    O -. "Đăng xuất" .-> L
```

**2b. Màn chính hiện ô chức năng theo quyền** (`ui/MainActivity.java`, `Session.can(...)`):

```mermaid
flowchart LR
    N(["Mở MainActivity"]) --> R2{"Có token<br/>trong Session?"}
    R2 -- "Không" --> LOGIN["LoginActivity"]
    R2 -- "Có" --> R3{"Mỗi ô chức năng:<br/>người dùng có quyền?<br/>(vd Tổng quan: STATS_VIEW)"}
    R3 -- "Không" --> HIDE["Ẩn ô đó"]
    R3 -- "Có" --> OK["Hiện ô → chạm mở Activity<br/>máy chủ vẫn kiểm tra quyền lần 2 (403)"]
    OK -. "API trả 401 (hết phiên)" .-> LOGIN
```

---

## 3. Xử lý 1 request REST (bảo mật JWT)

Mọi API đi qua cùng một đường: bộ lọc JWT → luật quyền → Controller → Service → Repository → SQLite. Lỗi ở bất kỳ bước nào đều được đổi thành cùng một dạng JSON.

```mermaid
sequenceDiagram
    autonumber
    participant App as App (ApiClient / Retrofit)
    participant F as JwtAuthFilter
    participant SC as SecurityConfig<br/>(luật theo đường dẫn)
    participant C as Controller
    participant S as Service
    participant R as Repository (JPA)
    participant DB as SQLite
    participant EH as GlobalExceptionHandler

    App->>F: GET /api/stats/dashboard<br/>Authorization: Bearer <JWT>
    F->>F: kiểm tra chữ ký + hạn token
    F->>R: tìm người dùng theo id trong token
    R->>DB: SELECT * FROM users WHERE id = ?
    DB-->>F: người dùng (active?)
    F->>SC: đặt người đang gọi + ROLE_&lt;vai trò&gt; + các quyền PERM_… của vai trò
    alt Thiếu / sai token
        SC-->>App: 401 {"message": "Bạn cần đăng nhập..."}
    else Thiếu quyền PERM_STATS_VIEW (vd thu ngân xem doanh thu)
        SC-->>App: 403 {"message": "Bạn không có quyền..."}
    else Có quyền (mặc định quản lý / chủ quán)
        SC->>C: StatsController.dashboard()
        C->>S: statsService.dashboard(date)
        S->>R: revenueBetween(), topProducts()...
        R->>DB: SELECT SUM(total_amount) ... WHERE paid = 1 ...
        DB-->>S: số liệu
        S-->>C: Dashboard (DTO)
        C-->>App: 200 JSON
    end
    Note over S,EH: Service ném ApiException (403, 404, 409...) hoặc dữ liệu vi phạm @Valid (400)<br/>→ GlobalExceptionHandler trả {status, message, details}
```

---

## 4. Đăng nhập bằng mật khẩu

Không có đăng ký tự do: chỉ người đầu tiên tạo được tài khoản **chủ quán** (`POST /api/auth/register`, khi quán chưa có chủ quán); sau đó chủ quán / quản lý tạo tài khoản ở màn Nhân viên (sơ đồ 14), **email bắt buộc**.

```mermaid
sequenceDiagram
    autonumber
    actor U as Nhân viên
    participant App as Màn Đăng nhập
    participant C as AuthController
    participant S as AuthService
    participant DB as SQLite (users)
    participant J as JwtService

    U->>App: nhập tên đăng nhập hoặc email + mật khẩu (con mắt: hiện / ẩn mật khẩu)
    App->>C: POST /api/auth/login {username, password}
    C->>S: login()
    S->>DB: có "@" → tìm theo email, không thì theo username
    S->>S: BCrypt.matches(mật khẩu, password_hash) (ngoài giao dịch)
    alt Sai tên hoặc sai mật khẩu
        S-->>App: 401 "Sai tên đăng nhập hoặc mật khẩu" (cùng 1 câu, không lộ tên nào tồn tại)
    else Tài khoản bị khóa (nhân viên đã nghỉ)
        S-->>App: 403 "Tài khoản đã bị khóa..."
    else Đúng
        S->>J: issue(user) → JWT (id, vai trò, hạn 72 giờ)
        S-->>App: {token, expiresAt, user}
        App->>App: lưu token + user vào LocalDb, vẽ thanh dưới theo vai trò, mở trang đầu
    end
```

### 4b. Quên mật khẩu (mật khẩu mới gửi về email, chủ quán vẫn biết)

```mermaid
sequenceDiagram
    autonumber
    actor U as Nhân viên
    participant App as Màn Đăng nhập
    participant S as AuthService
    participant M as MailService<br/>(Gmail SMTP của quán)
    participant DB as SQLite (users)
    actor O as Chủ quán

    U->>App: Quên mật khẩu? → tên đăng nhập hoặc email
    App->>S: POST /api/auth/forgot-password {login}
    S->>DB: tìm tài khoản (đang mở, có email)
    alt Chưa cài Gmail gửi thư
        S-->>O: thông báo "Nhân viên quên mật khẩu" (chủ quán xem / cấp lại ở Nhân viên)
        S-->>App: 409 "Đã báo chủ quán cấp lại mật khẩu"
    else Vừa gửi chưa quá 2 phút
        S-->>App: 409 "Mở hộp thư (cả Spam)"
    else Gửi được
        S->>S: tạo mật khẩu mới 8 ký tự (PasswordVault.newPassword)
        S->>M: gửi email mật khẩu mới (NGOÀI giao dịch CSDL)
        S->>DB: lưu BCrypt (password_hash) + bản mã hóa AES (password_enc)
        S-->>O: thông báo "Nhân viên lấy lại mật khẩu"
        S-->>App: {sentTo: "la***@gmail.com"}
    end
    O->>App: Nhân viên → chạm người đó → Xem mật khẩu (GET /api/users/{id}/password)
```

---

## 5. Đăng nhập Google (Firebase Authentication)

> API `POST /api/auth/firebase` có sẵn ở máy chủ (thử được trên Swagger). App Android native hiện chỉ đăng nhập bằng **tên đăng nhập / email + mật khẩu**; sơ đồ dưới đây là luồng khi gắn thêm nút Google (Firebase Auth SDK).

Chỉ người đã được chủ quán cấp tài khoản (có nhập email Google) mới vào được.

```mermaid
sequenceDiagram
    autonumber
    actor U as Nhân viên
    participant App as App Android
    participant G as Firebase Auth<br/>(cửa sổ Google)
    participant API as AuthController<br/>POST /api/auth/firebase
    participant FS as FirebaseService<br/>(Admin SDK)
    participant DB as SQLite (users)

    U->>App: bấm "Đăng nhập bằng Google"
    App->>G: Firebase Auth SDK: đăng nhập Google
    G-->>App: Firebase ID token
    App->>API: {idToken}
    API->>FS: verifyIdToken(idToken)
    alt Máy chủ chưa cấu hình Firebase
        FS-->>App: 503 "Máy chủ chưa cấu hình Firebase"
    else Token sai / hết hạn
        FS-->>App: 401
    else Hợp lệ
        FS-->>API: uid, email, ảnh
        API->>DB: tìm theo firebase_uid, chưa có thì theo email
        alt Không có tài khoản nào khớp
            API-->>App: 403 "Tài khoản Google ... chưa được chủ quán cấp quyền"
        else Có
            API->>DB: lưu firebase_uid, ảnh đại diện
            API-->>App: {token JWT của hệ thống, user}
        end
    end
```

---

## 6. Một vòng bán hàng tại bàn

```mermaid
flowchart TD
    A(["Khách vào ngồi Bàn 03"]) --> B["Nhân viên mở Sơ đồ bàn<br/>GET /api/tables + GET /api/orders/active"]
    B --> C{"Bàn 03 đang có bill?"}
    C -- "Trống" --> D["Chạm bàn → mở thẳng màn Chọn món<br/>(lưới ảnh, tìm, lọc nhóm)"]
    C -- "Có khách" --> E["Chạm bàn → mở bill đang có"]
    E -- "Khách gọi thêm" --> D
    D --> F["Chạm món để thêm (×số lượng ở góc ảnh)<br/>phiếu nháp lưu trong SQLite trên máy"]
    F --> G["Món đã chọn: sửa số lượng, ghi chú 'ít đá'<br/>→ Gửi pha chế"]
    G -- "bill mới" --> H["POST /api/orders (DINE_IN, tableId)"]
    G -- "gọi thêm" --> H2["POST /api/orders/{id}/items"]
    H --> K["Quầy pha chế: Bắt đầu → Xong<br/>PATCH /status PREPARING → READY"]
    H2 --> K
    K --> L["Sơ đồ bàn báo đỏ 'Đồ đã xong · mang ra'<br/>+ thông báo cho người mở bill"]
    L --> M["Phục vụ mang ra → 'Đã mang ra'<br/>PATCH /status SERVED"]
    M --> N["Khách tính tiền → Thu tiền<br/>POST /api/orders/{id}/pay"]
    N --> O(["Bill HOÀN TẤT, Bàn 03 trống lại"])
```

---

## 7. Mở bill (bên trong máy chủ)

```mermaid
sequenceDiagram
    autonumber
    participant App as App (BillActivity)
    participant C as OrderController
    participant S as OrderService (@Transactional)
    participant DB as SQLite
    participant N as NotificationService

    App->>C: POST /api/orders {orderType: DINE_IN, tableId: 3, items:[{productId, quantity, note}], requestId}
    C->>C: @Valid: có món? số lượng 1–99?
    C->>S: create(me, request)
    S->>DB: requestId này đã mở bill chưa? (findByRequestId)
    opt Đã mở (app gửi lại vì mạng chậm)
        S-->>App: 201 bill đã mở lần trước - không mở bill thứ 2
    end
    S->>DB: bàn 3 tồn tại, đang dùng?
    S->>DB: bàn 3 có bill đang mở? (existsByTableIdAndStatusIn)
    alt Đã có bill
        S-->>App: 409 "Bàn 03 đang có bill, hãy thêm món vào bill đó"
    else Trống
        loop từng món
            S->>DB: lấy món; tạm hết → 409 (cả giao dịch hủy, không lưu gì)
            S->>S: chụp lại tên + giá lúc gọi món
        end
        S->>S: tổng tiền = Σ đơn giá × số lượng (không tin giá app gửi)
        S->>DB: INSERT orders (created_by = nhân viên) + order_items
        S->>DB: mã đơn DH<ngày>-<id>
        S->>N: notifyTeam("Đơn mới · Bàn 03", ...) trừ người vừa tạo
        S-->>App: 201 OrderResponse (status NEW "Chờ pha")
    end
```

---

## 8. Vòng đời trạng thái bill

Luật chuyển nằm ở **một chỗ** (`OrderStatus.canMoveTo`), API và Trợ lý AI đều theo.

```mermaid
stateDiagram-v2
    [*] --> NEW: mở bill / gọi thêm món
    NEW --> PREPARING: Bắt đầu pha
    NEW --> READY: Xong (pha nhanh)
    PREPARING --> READY: Xong
    READY --> SERVED: Đã mang ra
    READY --> NEW: khách gọi thêm món
    SERVED --> NEW: khách gọi thêm món
    SERVED --> COMPLETED: đã thu tiền (máy chủ tự chuyển)
    NEW --> CANCELLED: hủy (nhân viên được nếu chưa món nào pha)
    PREPARING --> CANCELLED: hủy (chỉ quản lý / chủ quán)
    READY --> CANCELLED: hủy (chỉ quản lý / chủ quán)
    SERVED --> CANCELLED: hủy (chỉ quản lý / chủ quán)
    COMPLETED --> [*]
    CANCELLED --> [*]
    note right of SERVED
        Thu tiền trước (đơn mang đi) cũng được:
        paid = true, bill vẫn mở tới khi SERVED
        rồi mới COMPLETED. Đã thu tiền thì không hủy được.
        Hủy luôn phải ghi lý do (cancelReason).
    end note
```

**Trạng thái từng món** (`ItemStage`, suy ra từ `order_items.made_at` / `served_at`) đi song song với trạng thái bill:

```mermaid
stateDiagram-v2
    [*] --> PENDING: gọi món / gọi thêm
    PENDING --> READY: quầy bấm "Xong" (ghi made_at, trừ kho)
    READY --> SERVED: "Đã mang ra" (ghi served_at)
    PENDING --> [*]: bớt món (chỉ món PENDING)
    note right of PENDING
        Ví dụ: bàn đã uống 2 cà phê (SERVED), gọi thêm 1 trà.
        Bill về NEW nhưng 2 cà phê vẫn SERVED:
        màn Pha chế chỉ hiện ly trà, không ai bớt được 2 ly cà phê,
        nhân viên không hủy được cả bill nữa.
        Bớt ly trà thì bill về lại SERVED.
    end note
```

---

## 9. Pha chế → phục vụ nhận thông báo

```mermaid
sequenceDiagram
    autonumber
    actor B as Pha chế
    participant K as Màn Pha chế (KitchenActivity)<br/>tự làm mới 5 giây
    participant API as OrderController / OrderService
    participant N as NotificationService
    actor P as Nhân viên mở bill
    participant T as Sơ đồ bàn (TablesActivity)

    K->>API: GET /api/orders/active
    API-->>K: bill NEW / PREPARING / READY → 3 cột (bill chờ > 10 phút viền đỏ)<br/>thẻ chỉ liệt kê món cần làm (stage PENDING), món đã mang ra không hiện lại
    B->>K: bấm "Bắt đầu"
    K->>API: PATCH /api/orders/12/status {PREPARING}
    B->>K: bấm "Xong"
    K->>API: PATCH /api/orders/12/status {READY}
    API->>N: notifyUsers([người mở bill], "Bàn 03 đã xong", "Mang ra cho khách: ...")
    N-->>P: thông báo trong app (+ FCM nếu bật)
    T->>API: GET /api/orders/active (5 giây sau)
    T-->>P: ô Bàn 03 chuyển đỏ "Đồ đã xong · mang ra"
    P->>T: chạm Bàn 03 → "Đã mang ra"
    T->>API: PATCH /api/orders/12/status {SERVED}
```

---

## 10. Thu tiền

Màn Thanh toán (`PaymentActivity`): Tiền mặt (tính tiền thối) hoặc Chuyển khoản (vẽ mã VietQR bằng ZXing, hỏi SePay 4 giây 1 lần).

```mermaid
sequenceDiagram
    autonumber
    actor P as Nhân viên
    participant UI as Màn Thanh toán (PaymentActivity)
    participant API as OrderService.pay()
    participant DB as SQLite

    P->>UI: bill Bàn 03 → "Thu tiền 103.000đ"
    UI->>UI: chọn Tiền mặt / Chuyển khoản (VietQR: app ngân hàng, MoMo, ZaloPay)
    P->>UI: Tiền mặt: bấm nhanh "200.000"
    UI->>UI: hiện "Tiền thối: 97.000đ" (tính ngay trên máy)
    P->>UI: "Xác nhận đã thu"
    UI->>API: POST /api/orders/12/pay {paymentMethod: CASH, amountReceived: 200000, expectedTotal: 103000}
    API->>API: đã thu rồi? → 409 · tổng đã đổi (vừa có người thêm / bớt món)? → 409, hộp tự đóng, bill tải lại · tiền đưa < tổng? → 400
    API->>DB: paid = 1, paid_at = bây giờ, payment_method, amount_received
    API->>API: đã SERVED → COMPLETED (bàn trống lại)
    API-->>UI: {changeAmount: 97000, status: COMPLETED}
    UI-->>P: màn "Đã thu tiền" + tiền thối chữ to
```

---

## 11. Thông báo trong app + thông báo đẩy (FCM)

```mermaid
sequenceDiagram
    autonumber
    actor U as Người dùng
    participant App as App
    participant FB as Firebase Messaging<br/>(PushService)
    participant API as Máy chủ
    participant DB as SQLite
    participant FCM as Firebase Cloud Messaging

    Note over U,FCM: ① Đăng ký thiết bị (1 lần, sau khi đăng nhập)
    U->>App: đăng nhập xong, mở màn chính (MainActivity)
    App->>FB: xin quyền POST_NOTIFICATIONS (Android 13+) + lấy mã thiết bị
    FB-->>App: FCM token
    App->>API: POST /api/devices {token, platform: ANDROID}
    API->>DB: lưu device_tokens (mã đã có thì chuyển sang người dùng hiện tại)

    Note over U,FCM: ② Khi có sự kiện: đơn mới / gọi thêm (cả quán), đồ đã xong (người mở bill), đơn hủy (chủ quán, quản lý)
    API->>DB: INSERT notifications (luôn lưu, kể cả chưa bật Firebase)
    API->>DB: lấy các mã thiết bị của người nhận
    API->>FCM: sendEachForMulticast (chạy nền)
    FCM-->>App: thông báo hiện trên điện thoại (app đang mở thì PushService tự dựng thông báo)
    FCM-->>API: mã nào đã hết hiệu lực
    API->>DB: xóa các mã hết hiệu lực

    Note over U,FCM: ③ Bấm vào thông báo (hoặc ô "Thông báo" ở màn chính)
    U->>App: bấm thông báo → NotificationsActivity
    U->>App: chạm 1 dòng (có orderId)
    App->>API: POST /api/notifications/{id}/read
    App->>App: mở BillActivity của đơn đó

    Note over U,FCM: ④ Đăng xuất
    App->>API: DELETE /api/devices?token=... (không nhận thông báo của tài khoản cũ)
```

---

## 12. Trợ lý AI

Tận dụng thiết kế Trợ lý AI của dự án AICF: AI (Gemini) chỉ lấy số liệu qua **công cụ** (function calling), lỗi thì tự chuyển sang chế độ cơ bản.

```mermaid
flowchart TD
    Q(["Người dùng gửi câu hỏi<br/>POST /api/chat"]) --> H["Lấy 12 lượt chat gần nhất<br/>+ lưu câu hỏi vào chat_messages"]
    H --> K{"Đã có khóa API Gemini?"}
    K -- "Chưa" --> OFF
    K -- "Có" --> GEM["GeminiProvider<br/>(REST)"]
    GEM --> L1
    L1["① Gửi cho AI: lời dặn hệ thống (tên, vai trò người hỏi) + lịch sử + câu hỏi<br/>+ công cụ được phép theo vai trò"] --> L2{"② AI muốn<br/>gọi công cụ?"}
    L2 -- "Có" --> L3["③ AiToolRegistry chạy công cụ<br/>(kiểm tra quyền lần 2), lấy số liệu thật"]
    L3 -- "④ gửi kết quả JSON, lặp lại<br/>(tối đa 6 vòng)" --> L1
    L2 -- "Không" --> L5["Câu trả lời bằng chữ<br/>mode = LLM"]
    L1 -- "lỗi mạng / khóa sai / hết lượt" --> NOTICE["Kèm ghi chú:<br/>'AI đang gặp sự cố...'"]
    NOTICE --> OFF["OfflineAssistant — chế độ cơ bản<br/>trả lời theo từ khóa, vẫn dùng số liệu thật<br/>mode = OFFLINE"]
    L5 --> SAVE["Lưu câu trả lời vào chat_messages"]
    OFF --> SAVE
    SAVE --> R(["Trả về {reply, mode, notice, suggestions}"])
    L3 -.- TOOLS["Công cụ:<br/>get_menu · get_shop_info · get_open_orders · get_table_status (mọi vai trò)<br/>get_sales_summary (chủ quán, quản lý)"]
```

---

## 13. Quản lý thực đơn & bàn (CRUD tổng quát)

Món, Danh mục, Bàn, Tùy chọn món dùng **chung một khung** ở máy chủ: `CrudController` + `CrudService`. Trên app là 1 màn `ManageActivity` (4 tab) + hộp nhập `FormDialog`.

```mermaid
sequenceDiagram
    autonumber
    actor QL as Quản lý / Chủ quán
    participant UI as ManageActivity + FormDialog
    participant R as MenuApi (Retrofit)
    participant C as CrudController<br/>(ProductController)
    participant S as CrudService<br/>(ProductService)
    participant DB as SQLite

    QL->>UI: màn chính → Thực đơn & bàn → tab Món
    UI->>R: products()
    R->>C: GET /api/products
    C->>S: findAll()
    S->>DB: SELECT products JOIN categories (+ top bán chạy → bestSeller)
    DB-->>UI: danh sách thẻ có ảnh, nhãn "Bán chạy" / "Tạm hết"
    QL->>UI: "Thêm món" → điền form → Lưu
    UI->>UI: FormDialog kiểm tra ô bắt buộc / số trên máy
    UI->>R: createProduct(body)
    R->>C: POST /api/products (quyền MENU_MANAGE)
    C->>S: create() — khung chung của lớp cha
    S->>S: validate() [lớp con: danh mục tồn tại? tên trùng?]
    S->>S: newEntity() + apply() [lớp con chép trường]
    S->>DB: INSERT
    S-->>UI: 201 → "Đã thêm món" → tải lại danh sách
    QL->>UI: mở danh mục → "Xóa danh mục"
    UI->>QL: hộp xác nhận
    UI->>R: deleteCategory(id)
    R->>C: DELETE /api/categories/{id}
    C->>S: delete() → beforeDelete() [còn món? → 409]
    S-->>UI: 204 hoặc 409 "Danh mục còn 5 món..."
```

---

## 14. Quản lý tài khoản nhân viên

```mermaid
flowchart TD
    A(["Màn Nhân viên<br/>GET /api/users"]) --> B{"Ai đang dùng?"}
    B -- "Chủ quán" --> O["Tạo / sửa mọi tài khoản<br/>gán vai trò Chủ quán, Quản lý, Nhân viên"]
    B -- "Quản lý" --> M["Chỉ tạo / sửa tài khoản Nhân viên bán hàng<br/>(ô vai trò chỉ có 1 lựa chọn; máy chủ kiểm tra lại → 403)"]
    O --> C["POST /api/users {username, password, fullName, role, email?}"]
    M --> C
    C --> D{"Trùng tên đăng nhập / email?"}
    D -- "Có" --> E["409"]
    D -- "Không" --> F["Tạo tài khoản (mật khẩu băm BCrypt) → 201<br/>nhân viên đăng nhập được ngay"]
    O --> G["PUT /api/users/{id}<br/>đổi vai trò · khóa khi nghỉ việc · cấp lại mật khẩu"]
    M --> G
    G --> H{"Tự khóa / tự hạ quyền mình?"}
    H -- "Có" --> I["400 (tránh quán mất người quản trị)"]
    H -- "Không" --> J["Lưu; tài khoản bị khóa đăng nhập → 403,<br/>token cũ hết tác dụng ngay (JwtAuthFilter kiểm tra active)"]
```

---

## 15. Tổng quan doanh thu

```mermaid
sequenceDiagram
    autonumber
    actor QL as Quản lý / Chủ quán
    participant UI as Tổng quan (DashboardActivity)
    participant C as StatsController
    participant S as StatsService
    participant DB as SQLite

    QL->>UI: mở app (trang đầu) / chọn ngày
    UI->>C: GET /api/stats/dashboard?date=YYYY-MM-DD (quyền STATS_VIEW)
    UI->>UI: song song GET /api/orders/active (bàn có khách, bill chờ pha / chưa thu)
    C->>S: dashboard(date)
    S->>DB: SUM(total_amount) bill đã thu tiền trong ngày (theo paid_at), tách tiền mặt
    S->>DB: COUNT đơn trong ngày (tổng / hoàn tất / hủy), số bill đã thu
    loop 7 ngày gần nhất
        S->>DB: SUM doanh thu từng ngày
    end
    S->>DB: TOP 5 món: GROUP BY product_name (tên đã chụp lại lúc gọi món)
    S-->>UI: {revenue, cashRevenue, transferRevenue, paidCount, ..., topProducts, last7Days}
    UI->>UI: ô KPI lớn + biểu đồ cột 7 ngày + món bán chạy + "Cần chú ý"
```

---

## 16. Phiếu gọi món nháp (SQLite trên điện thoại)

```mermaid
flowchart TD
    M["Chạm Bàn 03 → PickerActivity<br/>GET /api/products + /api/product-options"] --> D{"CartDb: có dòng<br/>target = 'table:3'?"}
    D -- "Có" --> R["Báo 'Còn N món chọn dở lần trước'<br/>(app bị tắt / có khách gọi giữa chừng)"]
    D -- "Không" --> NEW["Phiếu trống"]
    R --> CART["Chạm món → ghi cart_items (không cần mạng)<br/>sửa phiếu → bỏ request_id cũ"]
    NEW --> CART
    CART --> SEND["Gửi pha chế: POST /api/orders kèm requestId<br/>(máy chủ tính giá thật)"]
    SEND -- "thành công" --> CLR["Xóa phiếu của bàn → về Bill"]
    SEND -- "lỗi mạng" --> KEEP["Giữ phiếu; bấm gửi lại dùng cùng requestId<br/>→ máy chủ không thêm món 2 lần"]
```

---

## 17. Gọi món có size / topping

Tùy chọn món có giá (bảng `product_options`), làm theo AICF. Hộp chọn ở `PickerActivity.chooseOptions()`, kiểm tra + tính giá ở `ProductOptionService.resolve()`.

```mermaid
sequenceDiagram
    autonumber
    actor NV as Nhân viên
    participant P as Màn chọn món (PickerActivity)
    participant O as Hộp chọn tùy chọn (chooseOptions)
    participant API as OrderService + ProductOptionService
    participant DB as SQLite
    actor B as Pha chế

    P->>API: GET /api/products + GET /api/product-options 
    NV->>P: chạm "Trà sữa trân châu"
    P->>O: tùy chọn áp cho món (danh mục Trà & Trà sữa + tùy chọn chung mọi món)
    O-->>NV: Size (chọn 1, Size M chọn sẵn) · Topping (chọn nhiều) · tùy chọn soldOut hiện "Hết"
    NV->>O: chọn Size L + Trân châu → "Thêm vào phiếu · 51.000đ"
    O->>P: phiếu nháp thêm dòng "7|4,5" (cùng món khác size = dòng khác)
    NV->>P: Gửi pha chế
    P->>API: POST /api/orders {items:[{productId:7, quantity:1, optionIds:[4,5]}], requestId}
    API->>DB: đọc tùy chọn 4, 5: áp đúng danh mục? còn bán (kho đủ 1 phần)? nhóm chọn 1 chỉ 1?
    alt Sai / đang hết
        API-->>P: 400 / 409 "Trân châu đường đen đang hết, hãy chọn lại"
    else Hợp lệ
        API->>DB: order_items (options_text "Size L, Trân châu đường đen", options_price 16000) + order_item_options
        API-->>P: 201, lineTotal = (35.000 + 16.000) × 1
    end
    B->>API: PATCH /api/orders/{id}/status {READY}
    API->>DB: trừ kho công thức món + nguyên liệu topping (trân châu 30 g × số ly)
```
