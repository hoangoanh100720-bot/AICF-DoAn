package vn.aicf.mobile.service;

import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import org.springframework.stereotype.Service;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.domain.OrderStatus;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;
import vn.aicf.mobile.web.dto.OrderDtos.VietQrResponse;
import vn.aicf.mobile.web.dto.SettingsDtos.BankSettings;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/**
 * MÃ VIETQR thanh toán chuyển khoản - tạo NGAY TRÊN MÁY CHỦ, không gọi dịch vụ ngoài.
 *
 * <p>VietQR là chuẩn QR chuyển khoản liên ngân hàng của NAPAS, dựa trên chuẩn EMVCo (giống mã QR trên hóa đơn
 * siêu thị). Mọi app ngân hàng ở Việt Nam đều quét được; mã của mỗi bill đã có SẴN số tiền và nội dung (mã đơn),
 * khách chỉ việc bấm xác nhận -> không gõ nhầm số tiền / số tài khoản.
 *
 * <p>Nội dung mã là chuỗi các trường "ID (2 số) + độ dài (2 số) + giá trị":
 * <pre>
 *   00 02 01                        phiên bản dữ liệu
 *   01 02 12                        12 = mã ĐỘNG (dùng cho 1 giao dịch, có số tiền)
 *   38 .. [00 10 A000000727]        A000000727 = mã định danh NAPAS
 *         [01 .. [00 06 970436]     mã BIN ngân hàng nhận (vd 970436 = Vietcombank)
 *                [01 .. 0123456789]] số tài khoản nhận
 *         [02 08 QRIBFTTA]          dịch vụ: chuyển nhanh 24/7 tới TÀI KHOẢN
 *   53 03 704                       tiền tệ VND
 *   54 .. 103000                    số tiền
 *   58 02 VN                        quốc gia
 *   62 .. [08 .. DH202611040007]    nội dung chuyển khoản
 *   63 04 XXXX                      mã kiểm tra CRC16 của toàn bộ chuỗi phía trước
 * </pre>
 * Sau đó dùng thư viện ZXing biến chuỗi thành ma trận QR và vẽ ra ảnh SVG (ảnh vector, nét ở mọi cỡ màn hình).
 */
@Service
public class VietQrService {

    private static final String NAPAS_GUID = "A000000727";
    private static final String SERVICE_TO_ACCOUNT = "QRIBFTTA";

    private final SettingsService settings;

    public VietQrService(SettingsService settings) {
        this.settings = settings;
    }

    /** Tài khoản nhận tiền chủ quán đã cài (Cài đặt quán -> Tài khoản nhận tiền). */
    public BankSettings bank() {
        String bin = settings.get(SettingsService.BANK_BIN, "");
        String account = settings.get(SettingsService.BANK_ACCOUNT, "");
        return new BankSettings(bin, settings.get(SettingsService.BANK_NAME, ""), account,
                settings.get(SettingsService.BANK_HOLDER, ""), !bin.isBlank() && !account.isBlank());
    }

    /** Mã VietQR cho 1 bill chưa thu tiền. */
    public VietQrResponse forOrder(OrderResponse o) {
        if (o.paid()) {
            throw ApiException.conflict("Đơn " + o.code() + " đã thu tiền rồi");
        }
        if (o.status() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("Đơn " + o.code() + " đã hủy");
        }
        BankSettings b = bank();
        if (!b.configured()) {
            throw ApiException.conflict("Chủ quán chưa cài tài khoản nhận tiền (Thêm → Cài đặt quán & AI → Tài khoản nhận tiền VietQR)");
        }
        String content = transferContent(o.code());
        String payload = payload(b.bankBin(), b.accountNo(), o.totalAmount(), content);
        return new VietQrResponse(o.id(), o.code(), o.totalAmount(), b.bankBin(), b.bankName(), b.accountNo(), b.accountName(),
                content, payload, svg(payload));
    }

    // ============================== Chuỗi dữ liệu VietQR ==============================

    /** Tạo chuỗi dữ liệu VietQR (EMVCo) có số tiền + nội dung, kết thúc bằng CRC16. */
    public static String payload(String bankBin, String accountNo, long amount, String content) {
        String beneficiary = tlv("00", bankBin) + tlv("01", accountNo);
        String merchant = tlv("00", NAPAS_GUID) + tlv("01", beneficiary) + tlv("02", SERVICE_TO_ACCOUNT);
        String body = tlv("00", "01")
                + tlv("01", "12")
                + tlv("38", merchant)
                + tlv("53", "704")
                + tlv("54", Long.toString(amount))
                + tlv("58", "VN")
                + (content == null || content.isBlank() ? "" : tlv("62", tlv("08", content)))
                + "6304";
        return body + crc16(body);
    }

    /** 1 trường: ID + độ dài 2 chữ số + giá trị. */
    static String tlv(String id, String value) {
        if (value.length() > 99) {
            throw new IllegalArgumentException("Trường " + id + " quá dài");
        }
        return id + String.format("%02d", value.length()) + value;
    }

    /** CRC16-CCITT (đa thức 0x1021, giá trị đầu 0xFFFF) - chuẩn EMVCo dùng để app ngân hàng phát hiện mã bị lỗi. */
    public static String crc16(String s) {
        int crc = 0xFFFF;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return String.format("%04X", crc);
    }

    /** Nội dung chuyển khoản: chỉ chữ không dấu + số (app ngân hàng hiểu chắc chắn), tối đa 25 ký tự. "DH20261104-0007" -> "DH202611040007". */
    static String transferContent(String orderCode) {
        String s = Normalizer.normalize(orderCode, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9 ]", "");
        return s.length() > 25 ? s.substring(0, 25) : s;
    }

    // ============================== Vẽ mã QR ==============================

    /** Vẽ mã QR thành ảnh SVG: mỗi ô đen là 1 hình vuông 1x1, chừa viền trắng 4 ô như chuẩn QR yêu cầu. */
    public static String svg(String payload) {
        ByteMatrix m;
        try {
            m = Encoder.encode(payload, ErrorCorrectionLevel.M, Map.of(EncodeHintType.CHARACTER_SET, "UTF-8")).getMatrix();
        } catch (WriterException e) {
            throw new IllegalStateException("Không tạo được mã QR", e);
        }
        int quiet = 4;
        int size = m.getWidth() + quiet * 2;
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < m.getHeight(); y++) {
            for (int x = 0; x < m.getWidth(); x++) {
                if (m.get(x, y) == 1) {
                    path.append('M').append(x + quiet).append(',').append(y + quiet).append("h1v1h-1z");
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + size + " " + size + "\" shape-rendering=\"crispEdges\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"#fff\"/><path fill=\"#000\" d=\"" + path + "\"/></svg>";
    }
}
