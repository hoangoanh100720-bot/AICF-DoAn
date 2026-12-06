# Hướng dẫn nối SePay: mã QR thanh toán + tự xác nhận khi tiền về

**Kết quả sau khi làm xong:** nhân viên bấm *Thu tiền → Chuyển khoản* → app hiện **mã VietQR** có sẵn số tiền và nội dung (mã đơn, vd `DH202612030007`) → khách quét bằng app ngân hàng bất kỳ → **vài giây sau app tự chuyển sang "Đã thu tiền"**, cả quán nhận thông báo "Đã nhận chuyển khoản". Nhân viên không phải mở app ngân hàng để kiểm tra.

Cách hoạt động:

```
App (màn Thanh toán)          Máy chủ Spring (backend)                    SePay                  Ngân hàng
  │ GET /api/orders/{id}/vietqr │                                          │                         │
  │◄──── mã QR (số tiền + mã đơn)                                          │                         │
  │                             │                     khách quét QR, chuyển tiền ──────────────────►│
  │                             │                                          │◄── báo có tiền vào ─────│
  │ POST /api/payments/sepay/check/{id}  (4 giây 1 lần)                     │                         │
  │────────────────────────────►│ CÁCH 1: hỏi giao dịch gần đây (API Token)►│                         │
  │                             │◄──────── CÁCH 2: SePay tự gọi webhook ────│                         │
  │                             │ nội dung có mã đơn + đủ tiền → ghi ĐÃ THU │                         │
  │◄──── {paid: true} → màn "Đã thu tiền"                                   │                         │
```

- **Mã QR do máy chủ của quán tự tạo** theo chuẩn VietQR (NAPAS), không phụ thuộc SePay: chưa nối SePay vẫn hiện QR, chỉ là nhân viên phải tự xác nhận.
- **SePay chỉ làm 1 việc: báo "tài khoản vừa nhận tiền, nội dung là…"**. Máy chủ đối chiếu nội dung với mã đơn.
- Có 2 cách nhận báo, chọn 1 hoặc bật cả 2 (không ghi trùng):

| | Cách 1: API Token | Cách 2: Webhook |
|---|---|---|
| Ai gọi ai | Máy chủ hỏi SePay 3–4 giây 1 lần (chỉ khi đang hiện mã QR) | SePay tự gọi tới máy chủ khi có tiền |
| Máy chủ chạy ở `localhost` (demo trên lớp) | **Chạy được** | Cần địa chỉ Internet công khai (ngrok / cloudflared hoặc deploy) |
| Khuyên dùng | **Demo, đồ án** | Chạy thật lâu dài |

Code liên quan: `backend/.../service/SePayService.java`, `web/SePayController.java`, `service/VietQrService.java`, `OrderService.confirmTransfer`; app: `frontend/www/js/pages/payment.js` (màn Thanh toán), `settings.js` (mục SePay). Kiểm thử: `ApiFlowTest.sePayConfirmsBankTransferAutomatically` (có "SePay giả" chạy trong test).

---

## Bước 1. Liên kết tài khoản ngân hàng trên SePay

Bạn đã có tài khoản SePay, nên chỉ cần kiểm tra:

1. Đăng nhập <https://my.sepay.vn>.
2. Menu bên trái **Ngân hàng** (hoặc *Tài khoản ngân hàng*) → nếu chưa có tài khoản nào: **+ Thêm tài khoản** → chọn ngân hàng → làm theo hướng dẫn (nhập số tài khoản, số điện thoại / CCCD đăng ký ngân hàng, mã OTP).
   - Chọn ngân hàng SePay **kết nối trực tiếp qua API** (danh sách hiện khi bấm Thêm): tiền về được báo trong vài giây.
3. Ghi lại **số tài khoản** và **ngân hàng** vừa liên kết. Đây phải là tài khoản in lên mã QR ở Bước 2. Mã QR in tài khoản khác thì SePay không thấy tiền về.
4. Kiểm tra: menu **Giao dịch** thấy các giao dịch gần đây của tài khoản (chuyển thử 2.000 đ từ tài khoản khác vào để chắc chắn đã đồng bộ).

> Gói miễn phí của SePay giới hạn số giao dịch mỗi tháng: xem ở trang *Gói dịch vụ*, demo vài chục giao dịch là đủ.

## Bước 2. Cài tài khoản nhận tiền trong app (để có mã QR)

1. Chạy backend (Android Studio: cấu hình **1. Chạy Backend (Spring Boot)**, hoặc `backend\run.cmd`).
2. Mở app, đăng nhập **`chu / chu123`** (chủ quán) → **Thêm → Cài đặt quán & AI** → thẻ **Tài khoản nhận tiền (VietQR)**:
   - **Ngân hàng**: đúng ngân hàng đã liên kết SePay ở Bước 1.
   - **Số tài khoản**: đúng số tài khoản đã liên kết.
   - **Tên chủ tài khoản**: như trên thẻ (app tự viết HOA).
   - Bấm **Lưu** → dòng xanh "Mã VietQR đang bật".
   - **Cách nhanh (sau khi làm Bước 3):** lưu API Token xong, app **tự lấy** tài khoản đã liên kết trên SePay; hoặc bấm nút **Lấy tài khoản đã liên kết trên SePay** ngay trong thẻ này. Ngân hàng mà SePay chỉ theo dõi được qua **tài khoản ảo (VA)**, vd **BIDV cá nhân**, thì app tự dùng **số VA** (dạng `962…`), không dùng số tài khoản gốc: tiền vào VA vẫn về tài khoản BIDV của bạn, và chỉ khi chuyển vào VA thì SePay mới báo được tiền về.
3. Thử: đăng nhập nhân viên → mở 1 bàn có món → **Thu tiền → Chuyển khoản** → thấy mã QR, số tiền, nội dung `DH…`. Quét bằng app ngân hàng (chưa cần chuyển) → app ngân hàng điền sẵn đúng tên người nhận, số tiền, nội dung.

## Bước 3 (Cách 1, khuyên dùng khi demo). Tạo API Token

1. Trên <https://my.sepay.vn>: menu **Cấu hình công ty → API Access** (địa chỉ <https://my.sepay.vn/companyapi>).
2. Bấm **+ Thêm API** (góc trên bên phải) → **Tên**: `AICF Coffee` (tùy ý) → **Trạng thái**: **Hoạt động** → **Thêm**.
3. Trong danh sách API Access, **sao chép chuỗi API Token** vừa tạo.
4. Trong app (tài khoản `chu`): **Thêm → Cài đặt quán & AI** → thẻ **Tự xác nhận chuyển khoản (SePay)** → dán vào ô **API Token SePay** → **Lưu**.
   - Máy chủ **thử gọi SePay ngay**: token sai → báo đỏ "SePay từ chối API Token", không lưu.
   - Đúng → báo xanh "SePay đang bật (API Token…)". Ô token trống lại, dưới ô ghi "✓ Đã có token" (máy chủ không bao giờ gửi lại token cho app, giống khóa API AI).
5. Máy chủ cần **Internet** để gọi `my.sepay.vn` (máy tính chạy backend có mạng là được, điện thoại không cần ra Internet).

Xong. Thử ngay ở **Bước 5**.

## Bước 4 (Cách 2, tùy chọn). Webhook: SePay tự báo về máy chủ

Chỉ cần khi muốn nhanh hơn / không muốn máy chủ hỏi SePay liên tục. SePay ở trên Internet nên **không gọi được `localhost`**: cần địa chỉ công khai.

**4a. Mở đường hầm cho máy chủ đang chạy ở máy tính** (bỏ qua nếu đã deploy lên máy chủ có tên miền):

```bat
:: Cách A - cloudflared (miễn phí, không cần tài khoản): tải cloudflared.exe ở trang Cloudflare
cloudflared tunnel --url http://localhost:8090
:: -> in ra địa chỉ dạng https://ten-ngau-nhien.trycloudflare.com

:: Cách B - ngrok (cần đăng ký tài khoản ngrok, chạy "ngrok config add-authtoken ..." 1 lần)
ngrok http 8090
:: -> dòng "Forwarding  https://xxxx.ngrok-free.app -> http://localhost:8090"
```

Mở thử `https://<địa chỉ vừa có>/api/health` trên trình duyệt → thấy `{"status":"UP",...}` là được. Địa chỉ đổi mỗi lần chạy lại lệnh (bản miễn phí) → phải sửa lại URL webhook trên SePay.

**4b. Tạo khóa webhook trong app:** thẻ **SePay** → ô **Khóa webhook (API Key)** → gõ 1 chuỗi bí mật tự nghĩ, dài, không dấu cách (vd `aicf-7Qm2x9Lp4Vt8`) → **Lưu**. Thẻ hiện *Webhook URL*.

**4c. Tạo webhook trên SePay:** <https://my.sepay.vn/webhooks> → **+ Thêm webhook**:

| Bước | Điền |
|---|---|
| 1. Thông tin cơ bản | Tên: `AICF Coffee`; Sự kiện: **Có tiền vào**; URL: `https://<địa chỉ ở 4a>/api/payments/sepay/webhook`; Định dạng dữ liệu: **JSON** |
| 2. Tài khoản và bộ lọc | Chọn tài khoản ngân hàng ở Bước 1. **Không lọc theo mã thanh toán** (app tự đối chiếu mã đơn trong nội dung) |
| 3. Bảo mật | Chọn **API Key** → dán **đúng chuỗi** đã lưu ở 4b. SePay sẽ gửi header `Authorization: Apikey <chuỗi đó>` |
| 4. Cảnh báo | Tùy chọn (email báo khi webhook lỗi) |

Bấm **Thêm**. Ở trang chi tiết webhook có nút **Gửi thử**; xem kết quả từng lần gọi ở <https://my.sepay.vn/webhookslog>: thành công khi máy chủ trả HTTP 200 và `{"success": true}`.

> Tên nút / nhãn trên my.sepay.vn có thể đổi theo phiên bản giao diện; ý nghĩa các trường như bảng trên.

## Bước 5. Thử thật (nên làm trước buổi demo)

1. Đăng nhập **`chu`** → **Thực đơn & bàn** → thêm món **"Món thử"** giá **2.000 đ** (đỡ tốn tiền khi thử; xóa / tắt bán sau buổi demo).
2. Đăng nhập **`nhanvien`** → chạm 1 bàn trống → chọn "Món thử" → *Gửi pha chế* → *Thu tiền* → **Chuyển khoản**.
   - Dưới mã QR có dòng nhấp nháy **"Đang chờ tiền về… (SePay tự xác nhận)"**.
3. Dùng điện thoại khác mở app ngân hàng → **Quét QR** → đúng 2.000 đ, nội dung `DH…` → chuyển.
4. Sau vài giây (tùy ngân hàng báo SePay): app tự hiện **"Đã nhận tiền chuyển khoản 2.000 đ" → màn "Đã thu tiền"**; chuông thông báo có "Đã nhận chuyển khoản · Bàn …".
5. Đối chiếu: my.sepay.vn → **Giao dịch** có giao dịch nội dung `DH…`; *Đơn hàng* trong app ghi *Chuyển khoản*.

**Kịch bản demo trước thầy** (1 phút): mở bill → Thu tiền → Chuyển khoản → *"Mã QR có sẵn số tiền và mã đơn"* → quét bằng điện thoại thật, chuyển 2.000 đ → *"Không ai bấm gì, app tự nhận tiền nhờ SePay"* → mở `SePayService.java` giải thích đối chiếu nội dung + 2 cách (API Token / Webhook).

## Lỗi thường gặp

| Hiện tượng | Nguyên nhân / cách sửa |
|---|---|
| Lưu token báo "SePay từ chối API Token" | Chép thiếu ký tự, hoặc API ở trạng thái *Tạm ngưng*: vào API Access bật **Hoạt động** / tạo token mới |
| "Không kết nối được SePay" dưới mã QR | Máy tính chạy backend mất Internet / tường lửa chặn `my.sepay.vn` |
| Chuyển xong mà app vẫn "Đang chờ tiền về" | (1) Mã QR in tài khoản **khác** tài khoản liên kết SePay → sửa Bước 2. (2) my.sepay.vn → Giao dịch chưa thấy giao dịch → ngân hàng chưa báo SePay (chờ thêm / kiểm tra liên kết). (3) Khách **sửa nội dung** chuyển khoản, mất mã `DH…` → nhân viên kiểm tra rồi bấm *Xác nhận đã thu* bằng tay |
| Chuông báo "Chuyển khoản THIẾU" | Khách chuyển ít hơn tổng bill → bill **không** ghi đã thu. Thu thêm phần thiếu (tiền mặt) rồi xác nhận tay |
| Webhook log báo 401 / 403 | 401: khóa ở SePay (bước Bảo mật) khác khóa đã lưu trong app. 403: chưa lưu khóa webhook trong app |
| Webhook log báo không kết nối được | Đường hầm ngrok / cloudflared đã tắt hoặc đổi địa chỉ → chạy lại, sửa URL webhook |
| Thêm / bớt món khi đang hiện QR | Mã QR cũ sai số tiền → đóng, mở lại *Thu tiền* để có mã mới |

## Tắt SePay

Thẻ **SePay** → **Tắt SePay** (xóa cả token và khóa webhook trong CSDL). Nên xóa luôn API Token / webhook trên my.sepay.vn nếu không dùng nữa. **Không đưa API Token lên Git / báo cáo**: ai có token đọc được toàn bộ giao dịch tài khoản ngân hàng.
