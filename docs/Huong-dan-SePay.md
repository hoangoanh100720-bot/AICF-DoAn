# Hướng dẫn nối SePay: mã QR thanh toán + tự xác nhận khi tiền về

**Kết quả sau khi làm xong:** nhân viên bấm *Thu tiền → Chuyển khoản* → app hiện **mã VietQR** có sẵn số tiền và nội dung (mã đơn, vd `DH202612030007`) → khách quét bằng app ngân hàng hoặc ví MoMo / ZaloPay → **vài giây sau app tự chuyển sang "Đã thu tiền"**, cả quán nhận thông báo "Đã nhận chuyển khoản". Nhân viên không phải mở app ngân hàng để kiểm tra.

Cách hoạt động:

```
App (màn Thanh toán)          Máy chủ Spring (backend)                    SePay                  Ngân hàng
  │ GET /api/orders/{id}/vietqr │                                          │                         │
  │◄──── mã QR (số tiền + mã đơn)                                          │                         │
  │                             │                     khách quét QR, chuyển tiền ──────────────────►│
  │                             │                                          │◄── báo có tiền vào ─────│
  │ POST /api/payments/sepay/check/{id}  (4 giây 1 lần)                     │                         │
  │────────────────────────────►│ hỏi giao dịch gần đây (API Token) ──────►│                         │
  │                             │ nội dung có mã đơn + đủ tiền → ghi ĐÃ THU │                         │
  │◄──── {paid: true} → màn "Đã thu tiền"                                   │                         │
```

- **Mã QR do máy chủ của quán tự tạo** theo chuẩn VietQR (NAPAS), không phụ thuộc SePay: chưa nối SePay vẫn hiện QR, chỉ là nhân viên phải tự xác nhận.
- **SePay chỉ làm 1 việc: cho biết "tài khoản vừa nhận tiền, nội dung là…"**. Máy chủ đối chiếu nội dung với mã đơn.
- **Máy chủ tự hỏi SePay bằng API Token** (3–4 giây 1 lần, chỉ khi đang hiện mã QR). App không dùng webhook (SePay gọi tới máy chủ): webhook cần máy chủ có địa chỉ Internet công khai (ngrok / cloudflared / deploy) và phải mở 1 API không cần đăng nhập, còn API Token chạy được ngay khi máy chủ ở `localhost` / máy ảo như lúc demo.
- **Chỉ có 2 cách trả tiền: Tiền mặt và Chuyển khoản.** Ví MoMo / ZaloPay quét được mã VietQR nên khách trả bằng ví cũng là Chuyển khoản, SePay tự xác nhận như thường.

Code liên quan: `backend/.../service/SePayService.java`, `web/SePayController.java`, `service/VietQrService.java`, `OrderService.confirmTransfer`; app: `ui/payment/PaymentActivity.java` (màn Thanh toán), `ui/system/SettingsActivity.java` (mục SePay). Kiểm thử: `PaymentApiTest.sePayConfirmsBankTransferAutomatically` (có "SePay giả" chạy trong test).

---

## Bước 1. Liên kết tài khoản ngân hàng trên SePay

Bạn đã có tài khoản SePay, nên chỉ cần kiểm tra:

1. Đăng nhập <https://my.sepay.vn>.
2. Menu bên trái **Ngân hàng** (hoặc *Tài khoản ngân hàng*) → nếu chưa có tài khoản nào: **+ Thêm tài khoản** → chọn ngân hàng → làm theo hướng dẫn (nhập số tài khoản, số điện thoại / CCCD đăng ký ngân hàng, mã OTP).
   - Chọn ngân hàng SePay **kết nối trực tiếp qua API** (danh sách hiện khi bấm Thêm): tiền về được báo trong vài giây.
3. Kiểm tra: menu **Giao dịch** thấy các giao dịch gần đây của tài khoản (chuyển thử 2.000 đ từ tài khoản khác vào để chắc chắn đã đồng bộ).

> Gói miễn phí của SePay giới hạn số giao dịch mỗi tháng: xem ở trang *Gói dịch vụ*, demo vài chục giao dịch là đủ.

## Bước 2. Tạo API Token và lưu vào app

1. Chạy backend (Android Studio: bấm Run ▶ cấu hình **app**, backend tự bật; hoặc `backend\run.cmd`).
2. Trên <https://my.sepay.vn>: menu **Cấu hình công ty → API Access** (địa chỉ <https://my.sepay.vn/companyapi>).
3. Bấm **+ Thêm API** (góc trên bên phải) → **Tên**: `AICF Coffee` (tùy ý) → **Trạng thái**: **Hoạt động** → **Thêm**.
4. Trong danh sách API Access, **sao chép chuỗi API Token** vừa tạo.
5. Mở app, đăng nhập **`chu / chu123`** (chủ quán) → **Thêm → Cài đặt quán & AI** → thẻ **Tự xác nhận chuyển khoản (SePay)** → dán vào ô **API Token SePay** → **Lưu**.
   - Máy chủ **thử gọi SePay ngay**: token sai → báo đỏ "SePay từ chối API Token", không lưu.
   - Đúng → báo xanh "SePay đang bật". Ô token trống lại, dưới ô ghi "✓ Đã có token" (máy chủ không bao giờ gửi lại token cho app, giống khóa API AI).
   - Lưu xong, máy chủ **tự lấy tài khoản đã liên kết trên SePay** làm tài khoản nhận tiền của mã QR (Bước 3).
6. Máy chủ cần **Internet** để gọi SePay (máy tính chạy backend có mạng là được, điện thoại không cần ra Internet).

## Bước 3. Kiểm tra tài khoản nhận tiền (in lên mã QR)

1. Cùng màn **Cài đặt quán & AI** → thẻ **Tài khoản nhận tiền (VietQR)**: dòng xanh "Mã VietQR đang bật: ngân hàng · số tài khoản · tên chủ tài khoản".
   - Chưa đúng thì bấm **Lấy tài khoản đã liên kết trên SePay** để lấy lại. Mã QR phải in đúng tài khoản SePay đang theo dõi, in tài khoản khác thì SePay không thấy tiền về.
   - Ngân hàng mà SePay chỉ theo dõi được qua **tài khoản ảo (VA)**, vd **BIDV cá nhân**, thì app tự dùng **số VA** (dạng `962…`), không dùng số tài khoản gốc: tiền vào VA vẫn về tài khoản BIDV của bạn, và chỉ khi chuyển vào VA thì SePay mới báo được tiền về.
   - Chưa dùng SePay thì gõ tay: ngân hàng, số tài khoản, tên chủ tài khoản → **Lưu**.
2. Thử: đăng nhập nhân viên → mở 1 bàn có món → **Thu tiền → Chuyển khoản** → thấy mã QR, số tiền, nội dung `DH…`. Quét bằng app ngân hàng (chưa cần chuyển) → app ngân hàng điền sẵn đúng tên người nhận, số tiền, nội dung.

## Bước 4. Thử thật (nên làm trước buổi demo)

1. Đăng nhập **`chu`** → **Thực đơn & bàn** → thêm món **"Món thử"** giá **2.000 đ** (đỡ tốn tiền khi thử; xóa / tắt bán sau buổi demo).
2. Đăng nhập **`nhanvien`** → chạm 1 bàn trống → chọn "Món thử" → *Gửi pha chế* → *Thu tiền* → **Chuyển khoản**.
   - Dưới mã QR có dòng nhấp nháy **"Đang chờ tiền về… (SePay tự xác nhận)"**.
3. Dùng điện thoại khác mở app ngân hàng → **Quét QR** → đúng 2.000 đ, nội dung `DH…` → chuyển.
4. Sau vài giây (tùy ngân hàng báo SePay): app tự hiện **"Đã nhận tiền chuyển khoản 2.000 đ" → màn "Đã thu tiền"**; chuông thông báo có "Đã nhận chuyển khoản · Bàn …".
5. Đối chiếu: my.sepay.vn → **Giao dịch** có giao dịch nội dung `DH…`; *Đơn hàng* trong app ghi *Chuyển khoản*.

**Kịch bản demo trước thầy** (1 phút): mở bill → Thu tiền → Chuyển khoản → *"Mã QR có sẵn số tiền và mã đơn"* → quét bằng điện thoại thật, chuyển 2.000 đ → *"Không ai bấm gì, app tự nhận tiền nhờ SePay"* → mở `SePayService.java` giải thích máy chủ hỏi SePay bằng API Token rồi đối chiếu nội dung với mã đơn.

## Lỗi thường gặp

| Hiện tượng | Nguyên nhân / cách sửa |
|---|---|
| Lưu token báo "SePay từ chối API Token" | Chép thiếu ký tự, hoặc API ở trạng thái *Tạm ngưng*: vào API Access bật **Hoạt động** / tạo token mới |
| "Không kết nối được SePay" dưới mã QR | Máy tính chạy backend mất Internet / tường lửa chặn `my.sepay.vn` |
| Chuyển xong mà app vẫn "Đang chờ tiền về" | (1) Mã QR in tài khoản **khác** tài khoản liên kết SePay → bấm *Lấy tài khoản đã liên kết trên SePay* (Bước 3). (2) my.sepay.vn → Giao dịch chưa thấy giao dịch → ngân hàng chưa báo SePay (chờ thêm / kiểm tra liên kết). (3) Khách **sửa nội dung** chuyển khoản, mất mã `DH…` → nhân viên kiểm tra rồi bấm *Xác nhận đã thu* bằng tay |
| Chuông báo "Chuyển khoản THIẾU" | Khách chuyển ít hơn tổng bill → bill **không** ghi đã thu. Thu thêm phần thiếu (tiền mặt) rồi xác nhận tay |
| Đóng hộp Thu tiền trước khi tiền về | Bill chưa ghi đã thu. Mở lại *Thu tiền → Chuyển khoản*: máy chủ hỏi SePay lại và tự ghi đã thu (giao dịch từ hôm qua tới giờ vẫn được đối chiếu) |
| Thêm / bớt món khi đang hiện QR | Mã QR cũ sai số tiền → đóng, mở lại *Thu tiền* để có mã mới |

## Tắt SePay

Thẻ **SePay** → **Tắt SePay** (xóa API Token trong CSDL). Nên xóa luôn API Token trên my.sepay.vn nếu không dùng nữa. **Không đưa API Token lên Git / báo cáo**: ai có token đọc được toàn bộ giao dịch tài khoản ngân hàng.
