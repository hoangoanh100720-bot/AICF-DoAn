# AICF Coffee

App di động **dành cho chủ quán cà phê** mua về dùng trong quán: nhân viên bán hàng gọi món – pha chế – thu tiền, quản lý sửa thực đơn và xem doanh thu, chủ quán quản lý tài khoản và cài đặt. **Không có phần cho khách.**

Phát triển lại từ dự án **AICF** (bản 2.0, lấy từ GitHub `NhatT4n21/AICF`), gói gọn cho đồ án:

- **App Android Native** (`frontend/android`): viết bằng **Java + Android SDK** (Activity, RecyclerView, Material Components), không dùng WebView. Gọi REST API bằng **Retrofit**, lưu phiên đăng nhập bằng **SharedPreferences**, phiếu gọi món nháp bằng **SQLite** (`SQLiteOpenHelper`), nhận **thông báo đẩy FCM**, rung máy khi có bill mới, chọn ảnh món từ thư viện ảnh, vẽ mã **VietQR** ngay trên máy bằng ZXing.
- **Backend** (`backend/`): **REST API Spring Boot 3 (Java 21)** dùng chung cho mọi thiết bị trong quán – **102 API, 17 nhóm**, CSDL **SQLite**, xác thực **JWT**, **Google Firebase** (đăng nhập Google, thông báo đẩy FCM), quên mật khẩu gửi email qua **Gmail của quán**, **Trợ lý AI** dùng lại từ AICF (Gemini, có chế độ cơ bản khi không có khóa API).

```
AICF-DoAn/
├── backend/                     Spring Boot REST API
│   ├── src/main/java/vn/aicf/mobile/
│   │   ├── common/              phần dùng lại: CrudService, CrudController, BaseEntity, xử lý lỗi
│   │   ├── config/              bảo mật JWT + phân quyền theo vai trò, CORS, Swagger, tài khoản ban đầu
│   │   ├── domain/              Entity (ánh xạ bảng SQLite), Role, OrderStatus (luật chuyển trạng thái)
│   │   ├── repository/          truy vấn Spring Data JPA
│   │   ├── service/             nghiệp vụ (bán hàng, thống kê, thông báo, tài khoản…)
│   │   │   ├── ai/              Trợ lý AI: Gemini, công cụ dữ liệu, chế độ cơ bản
│   │   │   └── firebase/        Firebase Admin SDK: xác thực Google, gửi FCM
│   │   └── web/                 Controller REST + DTO
│   ├── src/main/resources/
│   │   ├── application.yml      cấu hình (có chú thích)
│   │   └── db/migration/        LƯỢC ĐỒ SQLITE theo từng bước (Flyway), chú thích từng bảng, từng cột:
│   │       V1__luoc_do_ban_dau.sql       13 bảng ban đầu
│   │       V2__trang_thai_tung_mon.sql   trạng thái từng món + mã chống gửi trùng
│   │       V3__tuy_chon_mon_topping.sql  size / topping (product_options, order_item_options)
│   │       afterMigrate__du_lieu_mau.sql dữ liệu mẫu (thực đơn, bàn, kho, size / topping)
│   └── run.cmd
├── frontend/android/            APP ANDROID NATIVE – MỞ THƯ MỤC NÀY bằng Android Studio
│   └── app/src/main/java/vn/aicf/mobile/
│       ├── model/               dữ liệu nhận / gửi (≈ Entity, DTO bên Spring): Account, Menu, Orders, Stock, Hr, Cash, Shop
│       ├── api/                 gọi REST API bằng Retrofit (≈ Controller bên Spring): AuthApi, MenuApi, OrderApi… + ApiClient
│       ├── db/                  lưu trên máy: Session (SharedPreferences), CartDb (SQLite phiếu gọi món nháp)
│       └── ui/                  màn hình (Activity), chia theo khối giống backend:
│           ├── common/          khung dùng chung: BaseActivity, FormDialog, Row + RowAdapter, Ui, Fmt
│           ├── auth/            đăng nhập, tạo chủ quán, tài khoản, nhân viên, phân quyền
│           ├── order/           sơ đồ bàn, bill, chọn món, pha chế, đơn hàng
│           ├── payment/         thu tiền (tiền mặt / VietQR)
│           ├── menu/            thực đơn, topping, danh mục, bàn (+ ảnh món)
│           ├── inventory/       kho nguyên liệu, công thức, kiểm kho
│           ├── shift/           ca & két
│           ├── hr/              chấm công, lịch ca & đơn từ
│           ├── report/          tổng quan, trợ lý AI
│           └── system/          thông báo, cài đặt quán, nhận thông báo đẩy (PushService)
└── docs/
    ├── Phan-cong-nhiem-vu.docx  phân công 5 thành viên theo nhóm REST API, file code từng người
    ├── Huong-dan-REST-API-Spring.docx  hướng dẫn đọc / viết REST API bằng Spring Boot
    ├── flows.md                 sơ đồ luồng hoạt động các chức năng (Mermaid)
    ├── database.md              mô tả cơ sở dữ liệu (ERD, từng bảng)
    ├── api.md                   danh sách 102 REST API + ví dụ
    └── Huong-dan-SePay.md       nối SePay: mã QR thanh toán + tự xác nhận khi tiền về (từng bước)
```

---

## 1. Chạy thử nhanh (5 phút)

**Cần:** JDK 21+ (đã có sẵn trên máy: `C:\Program Files\Java\jdk-21.0.11`). Không cần cài Maven, không cần cài CSDL.

```bat
cd backend
run.cmd
```

Lần đầu Maven tải thư viện mất 1–3 phút. Khi thấy `Started MobileBackendApplication`:

| Mở | Để làm gì |
|---|---|
| <http://localhost:8090/swagger-ui.html> | **Tài liệu REST API** tự sinh, gọi thử từng API (bấm *Authorize*, dán token) |
| `backend/data/aicf-ban-hang.db` | **File SQLite** – mở bằng [DB Browser for SQLite](https://sqlitebrowser.org/) để xem bảng |

**Tài khoản ban đầu.** CSDL mới chưa có tài khoản nào: mở app Android (mục 2) → màn Đăng nhập có nút **Tạo tài khoản chủ quán** (chỉ hiện khi quán chưa có chủ quán, chỉ tạo được 1 lần) → điền họ tên, tên đăng nhập, email, mật khẩu → vào app với vai trò Chủ quán. Sau đó chủ quán tạo tài khoản cho từng người ở **Thêm → Nhân viên** (email **bắt buộc**), và xem lại được mật khẩu của từng người ở đó. Đăng nhập bằng **tên đăng nhập hoặc email** + mật khẩu.

Muốn có sẵn tài khoản mẫu để trình diễn: `set APP_SEED_DEMO=true` rồi chạy `run.cmd` (CSDL đã có tài khoản thì không tạo trùng):

| Tên đăng nhập | Mật khẩu | Vai trò | Vào app thấy |
|---|---|---|---|
| `chu` | `chu123` | Chủ quán | Tổng quan, Bàn, Pha chế, Đơn hàng · Thêm: Trợ lý AI, Thực đơn & bàn, Nhân viên, **Cài đặt quán & AI** |
| `quanly` | `quanly123` | Quản lý | Tổng quan, Bàn, Pha chế, Đơn hàng · Thêm: Trợ lý AI, Thực đơn & bàn, Nhân viên (chỉ tài khoản nhân viên) |
| `nhanvien` | `nhanvien123` | Nhân viên bán hàng | Bàn, Pha chế, Đơn hàng, Trợ lý AI, Tôi |

Tài khoản mẫu chưa có email: muốn dùng *Quên mật khẩu* thì chủ quán thêm email cho từng người ở mục **Nhân viên**.

**Điện thoại thật:** điện thoại và máy tính cùng Wi-Fi → ở màn Đăng nhập bấm *Máy chủ* → nhập `http://<IP máy tính>:8090`.

> **Đã chạy bản cũ (có phần khách)?** Bản này dùng CSDL mới `aicf-ban-hang.db` (cấu trúc bảng đơn hàng khác). Tắt máy chủ cũ rồi chạy lại `run.cmd`; file cũ `aicf-mobile.db` không còn dùng, xóa được.
>
> **Nâng cấp CSDL tự động (Flyway):** lần đầu chạy bản có Flyway trên file `aicf-ban-hang.db` đang có dữ liệu, máy chủ tự thêm bảng / cột mới (bước `V2`, `V3`) và size / topping mẫu, **không cần xóa file .db**, dữ liệu cũ giữ nguyên. Đổi cấu trúc bảng về sau: thêm file `V4__mo_ta.sql` vào `backend/src/main/resources/db/migration/`, **không sửa** file `V1`–`V3` đã có (Flyway báo lỗi nếu file đã chạy bị sửa).

### Kịch bản demo gợi ý
1. Đăng nhập **nhanvien** → *Bàn*: sơ đồ bàn theo khu vực. Chạm **Bàn 03** → màn chọn món mở ngay: tìm "latte", lọc nhóm, chạm món để thêm (góc ảnh hiện ×2).
2. **Tắt hẳn app rồi mở lại, chạm lại Bàn 03: các món chọn dở vẫn còn** (phiếu nháp trong SQLite, `db/CartDb.java`).
3. Chạm **Trà sữa trân châu** → hộp chọn **Size** (chọn 1, Size M chọn sẵn) + **Topping** → chọn Size L + Trân châu → nút ghi "51.000đ" (đã cộng giá topping). *Xem món đã chọn* → ghi chú "ít đá" → *Gửi pha chế* → bill Bàn 03 (Chờ pha) ghi rõ "Size L, Trân châu đường đen", ô bàn chuyển cam.
4. Máy ảo / điện thoại thứ 2 đăng nhập **quanly** → chuông có thông báo "Đơn mới · Bàn 03".
5. *Pha chế* (có bill mới thì máy rung) → *Bắt đầu* → *Xong* → sơ đồ bàn báo đỏ "Đồ đã xong · mang ra" → chạm bàn → *Đã mang ra*.
6. *Thu tiền* → Tiền mặt → bấm "200.000" → app hiện **tiền thối** → *Xác nhận* → bàn trống lại.
7. *Trợ lý AI*: nhân viên hỏi "Còn bàn trống không?", quản lý hỏi "Doanh thu hôm nay?" (nhân viên hỏi thì bị từ chối).
8. **quanly** → *Tổng quan* (doanh thu tách tiền mặt / chuyển khoản, biểu đồ 7 ngày, món bán chạy) → *Thực đơn & bàn* thêm món / bàn (sửa món → **Chọn ảnh từ máy** → Lưu là ảnh hiện ngay), thẻ **Topping** thêm size / topping → *Nhân viên* tạo tài khoản mới.
9. **chu** → *Cài đặt quán & AI*: sửa giờ mở cửa (nhãn "Đang mở cửa" trên thanh trên đổi theo), nhập khóa API AI.

---

## 2. App Android – mở bằng Android Studio

**Toàn bộ đồ án (app Android + backend Spring) mở và chạy trong 1 cửa sổ Android Studio**, không cần cài Maven:

1. Android Studio → **File → Open** → chọn thư mục **`frontend/android`** (không phải thư mục gốc `AICF-DoAn`) → *Trust Project*.
2. Chờ **Gradle Sync** xong (thanh dưới cùng hết chạy). Lần đầu tải thư viện Android + Spring mất 5–10 phút, cần Internet.
3. Ô cấu hình cạnh nút Run ▶ ghi **`app`**, ô thiết bị chọn máy ảo → bấm **Run ▶** **1 lần**. Gradle tự bật backend nếu chưa chạy (cửa sổ thu nhỏ **AICF Backend 8090** trên thanh tác vụ, Swagger: <http://localhost:8090/swagger-ui.html>), rồi cài và mở app trên máy ảo. Đóng Android Studio thì backend vẫn chạy; muốn tắt backend thì đóng cửa sổ **AICF Backend 8090**.

| Module | Thư mục thật | Có gì |
|---|---|---|
| `app` | `frontend/android/app` | **App Android Native**: `src/main/java/vn/aicf/mobile/` (model, api, db, ui), `res/layout/`, `AndroidManifest.xml` |
| `backend` | `backend` | **REST API Spring Boot**: controller, service, entity…, `application.yml`, `db/migration/*.sql` |

- Backend trong Android Studio build bằng Gradle (`backend/build-android-studio.gradle`, khai báo trong `frontend/android/settings.gradle`); ngoài Android Studio vẫn dùng Maven `run.cmd`. Đang chạy `run.cmd` thì bấm Run ▶ app không bật thêm backend (đã có ở cổng 8090); cả 2 dùng chung CSDL `backend/data/aicf-ban-hang.db`.
- Code backend báo đỏ ở `getXxx()` / `@Getter`: *Settings → Plugins* → bật **Lombok**.

### App được viết thế nào (3 tầng, đọc theo thứ tự)

| Tầng | Thư mục | Giống bên Spring | Ví dụ |
|---|---|---|---|
| Dữ liệu | `model/` | Entity / DTO | `Orders.Order` có `id`, `code`, `items`, `totalAmount`… đúng tên trường JSON máy chủ trả |
| Gọi API | `api/` | Controller (cùng đường dẫn) | `OrderApi`: `@POST("api/orders") create(...)`, `@GET("api/orders/active") active()` |
| Lưu trên máy | `db/` | Repository | `CartDb`: bảng SQLite `cart_items`, `drafts`; `Session`: token + người đang đăng nhập |
| Màn hình | `ui/<khối>/` | (Service nằm ở máy chủ) | `TablesActivity` → `BillActivity` → `PickerActivity` → `PaymentActivity` |

Khung dùng chung để mỗi màn hình ngắn và giống nhau:
- `BaseActivity`: thanh tiêu đề có nút quay lại, kéo xuống để tải lại, `call(api, xong)` gọi API rồi cập nhật màn hình (lỗi máy chủ hiện trong hộp thoại), `every(5000)` tự tải lại định kỳ (sơ đồ bàn, pha chế).
- `FormDialog`: hộp nhập liệu dựng bằng code `.text(..).number(..).toggle(..).show("Lưu", gọi API, xong)`; lỗi từ máy chủ hiện ngay trong hộp, chỉ đóng khi lưu thành công.
- `Row` + `RowAdapter`: 1 dòng danh sách viết kiểu `row.title(..).sub(..).pill(..).click(..)` cho mọi RecyclerView.

| Cần biết | |
|---|---|
| **Tính năng thiết bị** | SQLite (`db/CartDb`), thông báo đẩy FCM (`ui/system/PushService`, xin quyền thông báo Android 13+), rung (`KitchenActivity`), chọn ảnh từ máy + thu nhỏ 1024px (`ManageActivity`), mã VietQR vẽ bằng ZXing (`PaymentActivity`) |
| **Phiên bản** | Gradle 9.5, Android Gradle Plugin 9.3, compileSdk 36, targetSdk 34, minSdk 28 (Android 9), Java 17. Thư viện: Material Components, RecyclerView, Retrofit + Gson, Glide, ZXing, Firebase Messaging |
| **File APK** | `frontend/android/app/build/outputs/apk/debug/app-debug.apk` (dòng lệnh: `cd frontend/android` → `gradlew.bat assembleDebug`) |

- **Địa chỉ máy chủ:** app trên máy ảo mặc định gọi `http://10.0.2.2:8090` (= máy tính chạy máy ảo). Chạy trên điện thoại thật: đổi hằng `SERVER` trong `db/Session.java` thành `http://<IP máy tính>:8090` (điện thoại và máy tính cùng Wi-Fi) rồi build lại.
- **Thông báo đẩy** dùng `frontend/android/app/google-services.json` (dự án Firebase `aicf-coffee-mobile`, đã có trên Git). Không có file này app vẫn chạy, chỉ không có thông báo đẩy.

---

## 3. Tài khoản, quên mật khẩu & Google Firebase

| Chức năng | Màn hình | Cách làm | Code |
|---|---|---|---|
| **1. Tạo tài khoản chủ quán** | Đăng nhập → *Tạo tài khoản chủ quán* (chỉ hiện khi quán chưa có chủ quán) | `POST /api/auth/register`: người đầu tiên thành Chủ quán; đã có chủ quán → 403 | `ui/auth/RegisterActivity`, `AuthService.register` |
| **2. Tài khoản nhân viên** | *Thêm → Nhân viên → Tạo tài khoản* (email bắt buộc) | `POST /api/users`; chủ quán bấm *Xem mật khẩu* → `GET /api/users/{id}/password` | `ui/auth/StaffActivity`, `UserService`, `PasswordVault` |
| **3. Đăng nhập** | Ô *Tên đăng nhập hoặc email* + mật khẩu | `POST /api/auth/login` → JWT | `ui/auth/LoginActivity`, `AuthService.login` |
| **4. Quên mật khẩu gửi email** | Đăng nhập → *Quên mật khẩu?* → tên đăng nhập hoặc email | `POST /api/auth/forgot-password`: máy chủ tạo mật khẩu mới, gửi về email của tài khoản qua Gmail của quán, báo chủ quán | `forgot()` trong `LoginActivity`, `AuthService.forgotPassword`, `MailService` |
| Thông báo đẩy (FCM) | Đơn mới / pha xong / đơn hủy | Backend gửi bằng Firebase Admin SDK (`PushSender`), app nhận bằng `FirebaseMessagingService` và hiện thông báo; chạm vào mở màn Thông báo | `ui/system/PushService` |

**Chủ quán xem được mật khẩu:** đăng nhập vẫn so với bản băm BCrypt (`password_hash`); app lưu thêm 1 bản mã hóa AES-GCM (`password_enc`), khóa nằm trong file `backend/data/password.key` (không vào CSDL, không lên Git). Chỉ Chủ quán xem được. Tài khoản tạo trước bản này chưa có bản mã hóa: cấp lại mật khẩu 1 lần là xem được.

**Cài Gmail gửi thư (1 lần):** bật *Xác minh 2 bước* cho Gmail của quán → <https://myaccount.google.com/apppasswords> tạo **Mật khẩu ứng dụng** (16 ký tự) → app: *Thêm → Cài đặt quán & AI → Email gửi thư* → nhập Gmail + mật khẩu ứng dụng → *Lưu* (máy chủ gửi thử 1 thư tới chính Gmail đó, gửi được mới lưu). Chưa cài thì nhân viên bấm *Quên mật khẩu* → app báo chủ quán để xem / cấp lại mật khẩu. Mỗi tài khoản 2 phút mới gửi lại được; thư đôi khi vào mục **Spam**.

Dự án Firebase: **`aicf-coffee-mobile`** (đã kết nối sẵn: app Android `frontend/android/app/google-services.json`, backend `backend/data/firebase-service-account.json`). Dùng dự án Firebase khác: tạo dự án tại <https://console.firebase.google.com>, tải `google-services.json` (package `vn.aicf.mobile`) vào `frontend/android/app/`, tải service account vào `backend/data/firebase-service-account.json`.

> File service account là **bí mật** (đã có trong `.gitignore`). `google-services.json` là khóa công khai phía client, đưa vào app được.

---

## 3b. Thanh toán VietQR & Kho nguyên liệu (điểm khác biệt)

**Thanh toán bằng mã VietQR**
1. Chủ quán: *Thêm → Cài đặt quán & AI → Tài khoản nhận tiền (VietQR)*: chọn ngân hàng, nhập số tài khoản, tên chủ tài khoản.
2. Nhân viên thu tiền → chọn **Chuyển khoản** → app hiện mã QR có SẴN đúng số tiền của bill và nội dung = mã đơn (vd `DH202611040007`).
3. Khách quét bằng app ngân hàng bất kỳ hoặc ví MoMo / ZaloPay → xác nhận. Nhân viên thấy tiền về đúng số tiền / nội dung → bấm *Xác nhận đã thu*.
4. **Đã nối SePay** (*Cài đặt quán & AI → Tự xác nhận chuyển khoản (SePay)*): không cần bước 3 – dưới mã QR hiện "Đang chờ tiền về…", tiền về đủ thì app **tự sang "Đã thu tiền"**, cả quán nhận thông báo. Chuyển thiếu → không ghi đã thu, báo chủ quán / quản lý. **Hướng dẫn từng bước: [docs/Huong-dan-SePay.md](docs/Huong-dan-SePay.md)**.

Nội dung mã QR được tạo **trên máy chủ** theo chuẩn VietQR của NAPAS (EMVCo, có mã kiểm tra CRC16), app vẽ thành ảnh QR ngay trên điện thoại bằng thư viện ZXing – không gọi dịch vụ ngoài. Code: `backend/.../service/VietQrService.java`, `ui/payment/PaymentActivity.java`. SePay: `service/SePayService.java` (máy chủ hỏi SePay bằng API Token – chạy được ở localhost, không cần webhook), `web/SePayController.java`.

**Kho nguyên liệu** (*Thêm → Kho nguyên liệu*, chủ quán / quản lý)
- **Tồn kho**: 16 nguyên liệu mẫu, thanh mức còn lại, nhãn *Sắp hết* / *Hết*; chạm 1 nguyên liệu để **Nhập hàng**, **Kiểm kho**, sửa, xem lịch sử.
- **Kiểm kho** (máy ghi 36, đếm được 33 hoặc 38): **số đếm thực tế là đúng** → tồn kho đặt lại bằng số đếm, phần lệch ghi vào lịch sử dạng "Thiếu 3 cái (máy 36, đếm 33): lý do". App hiện ngay *Thiếu / Dư bao nhiêu (%)* khi gõ số, **bắt buộc chọn lý do** (thiếu: hao hụt khi pha, hư hỏng / hết hạn, dùng nhiều hơn công thức, đếm sai lần trước, mất; dư: nhập hàng chưa ghi, dùng ít hơn công thức, đếm sai lần trước, NCC tặng). Lệch từ 10% → hỏi đếm lại rồi mới lưu, chủ quán / quản lý nhận thông báo. Nên kiểm khi quầy không có món đang pha (món đang pha chưa trừ kho).
- **Món hết nguyên liệu → "Đã hết"**: kho không đủ cho 1 phần theo công thức thì màn gọi món hiện món mờ, nhãn *Đã hết*, không chạm được; máy chủ cũng từ chối gọi món đó. Nhập hàng / kiểm kho đủ lại là món tự bán lại.
- **Công thức**: 1 phần mỗi món dùng bao nhiêu nguyên liệu (vd 1 ly Cà phê sữa đá = 25 g cà phê bột + 30 ml sữa đặc).
- **Tự trừ kho**: quầy pha chế bấm **Xong** → trừ nguyên liệu theo công thức × số lượng (mỗi món 1 lần).
- **Báo sắp hết**: xuống dưới ngưỡng → chủ quán / quản lý nhận thông báo (trong app + thông báo đẩy); màn Tổng quan hiện cảnh báo.
- **AI gợi ý nhập hàng**: từ lượng dùng 7 ngày qua → còn đủ mấy ngày, nên nhập bao nhiêu. Hỏi Trợ lý AI *"Nên nhập thêm nguyên liệu gì?"* cũng ra cùng số liệu (công cụ `get_inventory`).

Code: `backend/.../service/InventoryService.java`, `web/IngredientController.java`, `web/RecipeController.java`, bảng `ingredients`, `recipe_items`, `stock_movements`; `ui/inventory/InventoryActivity.java`.

**Chấm công** (*Chấm công*, mọi người có quyền Chấm công)
- **Vào ca**: có lịch ca hôm đó → app báo ngay *Vào đúng giờ* (trễ không quá 5 phút) hoặc *Vào trễ N phút*; không có lịch → *Không có lịch ca* (vẫn chấm được).
- **Ra ca**: app hỏi lại trước khi ra (nói rõ về sớm bao nhiêu phút so với lịch), rồi báo *Ra đúng giờ* / *Về sớm N phút* và số giờ làm.
- **Bấm nhầm Ra ca**: hiện nút **Vào ca lại** nếu hôm nay có ca trong lịch và chưa hết giờ ca. Khoảng thời gian đã ra không tính công, bảng công ghi *Vào lại N lần*, quản lý nhận thông báo. Không có lịch / đã hết giờ ca → không vào lại được, báo quản lý.

Code: `backend/.../service/AttendanceService.java` (`checkIn`, `resume`), `ui/hr/AttendanceActivity.java`.

**Size & topping** (theo cách AICF làm: tùy chọn món có giá)
- Chủ quán / quản lý: *Thêm → Thực đơn & bàn → Topping*: nhóm (Size, Topping…), giá cộng thêm, **nhóm chỉ chọn 1** (Size M / L), áp cho 1 danh mục hoặc mọi món, nguyên liệu trừ kho cho 1 phần (vd trân châu 30 g), đang bán / ngừng bán. Có sẵn 8 tùy chọn mẫu.
- Nhân viên chạm món có tùy chọn → hộp chọn: nhóm chọn 1 là nút tròn (chọn sẵn lựa chọn đầu còn bán), nhóm chọn nhiều là ô tick; nút ghi giá đã cộng. Cùng món khác size là 2 dòng riêng trên phiếu.
- Máy chủ **kiểm tra lại và tự tính giá** (tùy chọn áp đúng danh mục, còn bán, nhóm chọn 1 chỉ 1 lựa chọn); bill, màn Pha chế, lịch sử đơn ghi rõ "Size L, Trân châu đường đen"; tên + giá tùy chọn được chụp lại lúc gọi.
- **Hết topping**: ngừng bán, hoặc kho còn ít hơn 1 phần → hiện "Hết", không chọn được. Quầy bấm *Xong* → trừ kho cả công thức món và nguyên liệu của topping. Tùy chọn đã có trong đơn thì không xóa được (chỉ ngừng bán).
- Trợ lý AI: hỏi *"Có topping gì?"* (công cụ `get_options`).

Code: `backend/.../service/ProductOptionService.java`, `web/ProductOptionController.java`, bảng `product_options`, `order_item_options`; `ui/order/PickerActivity.java` (hộp chọn size / topping), `ui/menu/ManageActivity.java` (thẻ Topping).

---

## 4. Trợ lý AI (tận dụng từ dự án AICF)

Giữ nguyên kiến trúc Trợ lý AI của AICF, rút gọn cho đồ án:

- `LlmProvider` (mẫu **Strategy**): `GeminiProvider` gọi Gemini qua REST. Thêm hãng AI mới = thêm 1 lớp cài đặt `LlmProvider`.
- `AiToolRegistry`: AI **không tự bịa số liệu** mà gọi "công cụ" đọc dữ liệu thật: `get_menu`, `get_options` (size, topping), `get_shop_info`, `get_open_orders`, `get_table_status`, `get_inventory` (mọi vai trò), `get_sales_summary` (chỉ chủ quán / quản lý – kiểm tra quyền 2 lớp).
- `OfflineAssistant`: **chế độ cơ bản** trả lời theo từ khóa khi chưa có khóa API hoặc AI đang lỗi → demo không cần Internet.
- Lịch sử chat lưu trong bảng `chat_messages`.

Bật AI thật: đăng nhập **chu** → *Thêm → Cài đặt quán & AI* → nhập khóa API Gemini (lưu trong bảng `app_settings`, không bao giờ trả lại cho app). Hoặc đặt biến môi trường trước khi chạy: `set GEMINI_API_KEY=...`.

---

## 5. Kiến trúc & tái sử dụng code

### Backend – phân lớp
```
Controller (web)  →  Service  →  Repository  →  Entity  ⇄  SQLite
     DTO + @Valid      nghiệp vụ    Spring Data JPA   @Entity    db/migration (Flyway)
```
| Thành phần tái sử dụng | Dùng lại ở |
|---|---|
| `common/CrudService<E, REQ, RES>` (Template Method): khung thêm/đọc/sửa/xóa + móc `validate`, `beforeDelete`, `findAll(filters)` | `CategoryService`, `ProductService`, `TableService` |
| `common/CrudController<REQ, RES>`: sinh sẵn 5 API REST chuẩn | `CategoryController`, `ProductController`, `TableController` (chỉ khai báo đường dẫn) |
| `common/BaseEntity`: `id`, `created_at`, `updated_at` tự điền | mọi Entity có 3 cột này |
| `common/GlobalExceptionHandler` + `ApiException`: mọi lỗi trả cùng 1 dạng JSON | toàn bộ API |
| `OrderStatus.canMoveTo()`: luật chuyển trạng thái bill đặt ở 1 chỗ; `ItemStage` (`OrderItem.stage()`): trạng thái từng món (Chờ pha / Xong / Đã mang ra) | API đơn hàng, màn Pha chế, bill, Trợ lý AI |
| `Role.isManager()` + `SecurityConfig`: phân quyền 3 vai trò tập trung | toàn bộ API |
| `NotificationService`: lưu hộp thư + đẩy FCM (`notifyTeam`, `notifyManagers`, `notifyUsers`) | mở bill, gọi thêm, pha xong, hủy đơn |

### App Android – các lớp
| Thư mục | Vai trò | Ví dụ tái sử dụng |
|---|---|---|
| `model/` | dữ liệu JSON ↔ đối tượng Java | mỗi khối 1 file, lớp con theo bảng: `Menu.Product`, `Menu.Option`, `Orders.Order`, `Orders.Item` |
| `api/` | gọi REST API (Retrofit) | `ApiClient.send(call, xong, lỗi)`: gắn JWT, đổi lỗi máy chủ thành câu tiếng Việt, hết phiên → về màn Đăng nhập |
| `db/` | lưu trên điện thoại | `CartDb` (SQLite) giữ phiếu gọi món nháp + mã chống gửi trùng `requestId`; `Session` (SharedPreferences) |
| `ui/common/` | khung màn hình dùng chung | `BaseActivity` (tải lại, gọi API, tự làm mới), `FormDialog` (form dựng bằng code), `Row` / `RowAdapter` (1 kiểu dòng cho mọi danh sách) |
| `ui/<khối>/` | màn hình theo khối | `TablesActivity` (mỗi trạng thái bàn 1 màu), `BillActivity`, `PickerActivity`, `PaymentActivity`, `KitchenActivity`, `DashboardActivity`… |

---

## 6. Công nghệ

| Phần | Công nghệ |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation), Hibernate + SQLite dialect, sqlite-jdbc, JJWT, Firebase Admin SDK 9, springdoc-openapi (Swagger), Lombok |
| CSDL | SQLite (máy chủ: `aicf-ban-hang.db`; điện thoại: `aicf_local.db`) |
| App Android | Java 17, Android SDK (Activity, RecyclerView, SQLiteOpenHelper, SharedPreferences), Material Components, Retrofit 2 + Gson, Glide, ZXing, Firebase Cloud Messaging |

Tài liệu cho nhóm: [docs/Phan-cong-nhiem-vu.docx](docs/Phan-cong-nhiem-vu.docx) (phân công 5 thành viên) · [docs/Huong-dan-REST-API-Spring.docx](docs/Huong-dan-REST-API-Spring.docx) (hướng dẫn code REST API bằng Spring)

Tài liệu chi tiết: [docs/flows.md](docs/flows.md) (sơ đồ luồng hoạt động) · [docs/database.md](docs/database.md) · [docs/api.md](docs/api.md)
