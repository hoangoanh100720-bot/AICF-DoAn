package vn.aicf.mobile.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;
import vn.aicf.mobile.web.dto.SePayDtos.PaymentCheck;
import vn.aicf.mobile.web.dto.SePayDtos.SePaySettings;
import vn.aicf.mobile.web.dto.SePayDtos.SePayWebhook;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SEPAY - TỰ XÁC NHẬN "ĐÃ THU" KHI TIỀN CHUYỂN KHOẢN VỀ.
 *
 * <p>SePay (sepay.vn) theo dõi tài khoản ngân hàng của quán. Mã VietQR trên màn Thanh toán đã điền sẵn
 * số tiền + nội dung = mã đơn (vd "DH202612030007", xem {@link VietQrService}). Khi khách chuyển xong,
 * máy chủ tìm bill chưa thu có mã đơn nằm trong nội dung giao dịch và đủ số tiền -> ghi đã thu
 * ({@link OrderService#confirmTransfer}), nhân viên thấy ngay "Đã nhận tiền".
 *
 * <p>Máy chủ biết có giao dịch mới bằng 1 trong 2 cách (bật cả 2 cũng được, không ghi trùng):
 * <ol>
 *   <li><b>API Token (hỏi SePay)</b>: app đang hiện mã QR thì vài giây gọi {@link #check} 1 lần, máy chủ hỏi SePay
 *       "các giao dịch gần đây" ({@value #DEFAULT_API_URL}). Chạy được cả khi máy chủ ở localhost -> hợp để demo.</li>
 *   <li><b>Webhook (SePay báo)</b>: SePay tự POST giao dịch tới {@value #WEBHOOK_PATH} ({@link #handleWebhook}).
 *       Nhanh hơn nhưng máy chủ phải có địa chỉ Internet công khai (deploy, hoặc ngrok / cloudflared khi chạy ở máy).</li>
 * </ol>
 */
@Service
public class SePayService {

    public static final String WEBHOOK_PATH = "/api/payments/sepay/webhook";
    static final String DEFAULT_API_URL = "https://my.sepay.vn/userapi/transactions/list";
    /** API v2 của SePay: danh sách tài khoản ngân hàng + tài khoản ảo (VA). */
    static final String DEFAULT_V2_URL = "https://userapi.sepay.vn/v2";

    /** Hỏi SePay tối đa 1 lần / 3 giây dù nhiều máy cùng đang mở mã QR (tránh bị SePay chặn vì gọi quá nhiều). */
    private static final Duration MIN_FETCH_INTERVAL = Duration.ofSeconds(3);
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final Logger log = LoggerFactory.getLogger(SePayService.class);

    private final SettingsService settings;
    private final OrderService orders;
    private final ObjectMapper json;
    private final String apiUrl;
    private final String v2Url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    /** Mã giao dịch SePay đã xử lý: webhook gửi lại, hoặc lần hỏi sau thấy lại giao dịch cũ -> bỏ qua. */
    private final Set<String> handled = ConcurrentHashMap.newKeySet();
    private Instant lastFetch = Instant.EPOCH;
    private String lastError;

    public SePayService(SettingsService settings, OrderService orders, ObjectMapper json,
                        @Value("${app.sepay.api-url:" + DEFAULT_API_URL + "}") String apiUrl,
                        @Value("${app.sepay.v2-url:" + DEFAULT_V2_URL + "}") String v2Url) {
        this.settings = settings;
        this.orders = orders;
        this.json = json;
        this.apiUrl = apiUrl;
        this.v2Url = v2Url;
    }

    // ============================== Cài đặt ==============================

    public SePaySettings status() {
        return new SePaySettings(!token().isBlank(), !webhookKey().isBlank(), WEBHOOK_PATH);
    }

    /** Lưu cấu hình. Token mới được thử gọi SePay trước: sai token thì báo lỗi, không lưu. */
    public SePaySettings update(String apiToken, String webhookKey, boolean clear) {
        if (clear) {
            settings.set(SettingsService.SEPAY_API_TOKEN, "");
            settings.set(SettingsService.SEPAY_WEBHOOK_KEY, "");
            return status();
        }
        if (apiToken != null && !apiToken.isBlank()) {
            try {
                fetchIncoming(apiToken.trim(), 1);
            } catch (ApiException e) {
                throw ApiException.badRequest(e.getMessage());
            }
            settings.set(SettingsService.SEPAY_API_TOKEN, apiToken.trim());
            try {
                importBankAccount();   // nối SePay xong là có luôn tài khoản nhận tiền cho mã VietQR
            } catch (ApiException e) {
                log.info("Chưa lấy được tài khoản ngân hàng từ SePay: {}", e.getMessage());
            }
        }
        if (webhookKey != null && !webhookKey.isBlank()) {
            settings.set(SettingsService.SEPAY_WEBHOOK_KEY, webhookKey.trim());
        }
        return status();
    }

    private String token() {
        return settings.get(SettingsService.SEPAY_API_TOKEN, "");
    }

    private String webhookKey() {
        return settings.get(SettingsService.SEPAY_WEBHOOK_KEY, "");
    }

    // ============================== Cách 2: SePay gọi tới (webhook) ==============================

    /**
     * SePay báo có giao dịch. Header phải là {@code Authorization: Apikey <khóa>} đúng khóa chủ quán đã cài
     * (chọn kiểu bảo mật "API Key" khi tạo webhook trên my.sepay.vn) - không thì ai cũng gửi được "tiền đã về" giả.
     */
    public void handleWebhook(String authorization, SePayWebhook tx) {
        String key = webhookKey();
        if (key.isBlank()) {
            throw ApiException.forbidden("Quán chưa cài khóa webhook SePay (Cài đặt quán → SePay)");
        }
        String sent = authorization == null ? "" : authorization.trim();
        if (sent.regionMatches(true, 0, "Apikey ", 0, 7)) {
            sent = sent.substring(7).trim();
        }
        if (!MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized("Sai khóa webhook SePay");
        }
        if (tx == null || tx.id() == null || !"in".equalsIgnoreCase(tx.transferType()) || tx.transferAmount() == null) {
            return;   // tiền ra / dữ liệu thiếu: không liên quan thu tiền
        }
        String content = (tx.content() == null ? "" : tx.content()) + " " + (tx.code() == null ? "" : tx.code());
        process(String.valueOf(tx.id()), content, tx.transferAmount(), tx.referenceCode());
    }

    // ============================== Cách 1: máy chủ hỏi SePay (API Token) ==============================

    /**
     * App gọi khi đang hiện mã QR của bill: bill đã thu chưa? Có API Token thì hỏi SePay các giao dịch
     * gần đây trước (khớp được bill nào - kể cả bill khác - thì ghi đã thu luôn).
     */
    public PaymentCheck check(Long orderId) {
        OrderResponse o = orders.get(orderId);
        boolean auto = !token().isBlank() || !webhookKey().isBlank();
        if (o.paid()) {
            return new PaymentCheck(true, auto, "Đã nhận tiền", o);
        }
        if (token().isBlank()) {
            return new PaymentCheck(false, auto, auto
                    ? "Đang chờ SePay báo tiền về…"
                    : "Chưa nối SePay: kiểm tra tiền về rồi bấm xác nhận", o);
        }
        String error = pollSePay();
        o = orders.get(orderId);
        if (o.paid()) {
            return new PaymentCheck(true, true, "Đã nhận tiền", o);
        }
        return new PaymentCheck(false, true, error != null ? error : "Đang chờ tiền về… (SePay tự xác nhận)", o);
    }

    /** Hỏi SePay (tối đa 1 lần / 3 giây). Trả câu báo lỗi để hiện dưới mã QR, null = ổn. */
    private String pollSePay() {
        List<Incoming> list;
        synchronized (this) {
            if (Duration.between(lastFetch, Instant.now()).compareTo(MIN_FETCH_INTERVAL) < 0) {
                return lastError;
            }
            lastFetch = Instant.now();
            try {
                list = fetchIncoming(token(), 200);
                lastError = null;
            } catch (ApiException e) {
                lastError = e.getMessage();
                return lastError;
            }
        }
        for (Incoming tx : list) {
            process(tx.id(), tx.content(), tx.amount(), tx.reference());
        }
        return null;
    }

    /** 1 giao dịch TIỀN VÀO lấy từ API SePay. */
    record Incoming(String id, String content, long amount, String reference) {
    }

    /**
     * GET https://my.sepay.vn/userapi/transactions/list (header {@code Authorization: Bearer <API Token>}):
     * giao dịch từ hôm qua tới giờ, chỉ giữ tiền vào.
     */
    List<Incoming> fetchIncoming(String apiToken, int limit) {
        JsonNode body = getJson(apiUrl + "?limit=" + limit + "&transaction_date_min=" + LocalDate.now(VN).minusDays(1), apiToken);
        List<Incoming> list = new ArrayList<>();
        try {
            for (JsonNode t : body.path("transactions")) {
                long amountIn = new BigDecimal(t.path("amount_in").asText("0").isBlank() ? "0" : t.path("amount_in").asText()).longValue();
                if (amountIn > 0) {
                    String content = t.path("transaction_content").asText("") + " " + t.path("code").asText("");
                    list.add(new Incoming(t.path("id").asText(), content, amountIn, t.path("reference_number").asText("")));
                }
            }
        } catch (NumberFormatException e) {
            throw ApiException.unavailable("Không đọc được dữ liệu SePay trả về");
        }
        return list;
    }

    // ============================== Tài khoản ngân hàng đã liên kết trên SePay ==============================

    /**
     * Lấy tài khoản ngân hàng quán đã liên kết trên SePay, lưu làm tài khoản nhận tiền VietQR: khỏi gõ tay,
     * và mã QR chắc chắn trỏ đúng tài khoản SePay đang theo dõi. Có ngân hàng (vd BIDV cá nhân) SePay chỉ thấy
     * tiền chuyển vào TÀI KHOẢN ẢO (VA) - "va_only": true - nên mã QR phải dùng số VA thì SePay mới báo tiền về.
     * API SePay: GET {v2}/bank-accounts rồi GET {v2}/bank-accounts/{id}/va.
     */
    public void importBankAccount() {
        String token = token();
        if (token.isBlank()) {
            throw ApiException.conflict("Chưa nối SePay: nhập API Token SePay trước");
        }
        JsonNode bank = firstActive(getJson(v2Url + "/bank-accounts", token));
        if (bank == null) {
            throw ApiException.conflict("Tài khoản SePay chưa liên kết ngân hàng nào (my.sepay.vn → Ngân hàng)");
        }
        String account = bank.path("account_number").asText();
        String holder = bank.path("account_holder_name").asText("");
        if (bank.path("va_only").asBoolean(false)) {
            JsonNode va = firstActive(getJson(v2Url + "/bank-accounts/" + bank.path("id").asText() + "/va", token));
            if (va == null) {
                throw ApiException.conflict(bank.path("bank_short_name").asText() + " chỉ nhận qua tài khoản ảo (VA): tạo VA trên my.sepay.vn rồi thử lại");
            }
            account = va.path("va").asText();
            holder = va.path("sub_holder_name").asText("").isBlank() ? holder : va.path("sub_holder_name").asText();
        }
        settings.set(SettingsService.BANK_BIN, bank.path("bank_bin").asText());
        settings.set(SettingsService.BANK_NAME, bank.path("bank_short_name").asText());
        settings.set(SettingsService.BANK_ACCOUNT, account);
        settings.set(SettingsService.BANK_HOLDER, holder.toUpperCase(Locale.ROOT));
    }

    /** Phần tử đầu tiên đang hoạt động ("active": "1") trong mảng "data" SePay trả về, không có -> null. */
    private static JsonNode firstActive(JsonNode body) {
        for (JsonNode n : body.path("data")) {
            if ("1".equals(n.path("active").asText())) {
                return n;
            }
        }
        return null;
    }

    /** GET 1 API SePay (header {@code Authorization: Bearer <API Token>}); lỗi -> câu báo dễ hiểu. */
    private JsonNode getJson(String url, String apiToken) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + apiToken)
                .header("Content-Type", "application/json")
                .GET().build();
        HttpResponse<String> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw ApiException.unavailable("Không kết nối được SePay (kiểm tra Internet của máy chủ)");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ApiException.unavailable("Không kết nối được SePay");
        }
        if (res.statusCode() == 401 || res.statusCode() == 403) {
            throw ApiException.unauthorized("SePay từ chối API Token (sai, hết hạn hoặc chưa ở trạng thái Hoạt động)");
        }
        if (res.statusCode() != 200) {
            log.warn("SePay trả HTTP {}: {}", res.statusCode(), res.body());
            throw ApiException.unavailable("SePay đang lỗi (HTTP " + res.statusCode() + "), thử lại sau");
        }
        try {
            return json.readTree(res.body());
        } catch (IOException e) {
            throw ApiException.unavailable("Không đọc được dữ liệu SePay trả về");
        }
    }

    // ============================== Đối chiếu giao dịch với bill ==============================

    /** Tìm bill CHƯA THU có mã đơn nằm trong nội dung chuyển khoản -> ghi đã thu (mỗi giao dịch chỉ xử lý 1 lần). */
    void process(String txId, String content, long amount, String reference) {
        if (handled.size() > 20_000) {
            handled.clear();   // chỉ để bộ nhớ không phình mãi; bill đã thu thì confirmTransfer tự bỏ qua
        }
        if (!handled.add(txId)) {
            return;
        }
        for (OrderResponse o : orders.openOrders()) {
            if (!o.paid() && contentHasCode(content, o.code())) {
                boolean ok = orders.confirmTransfer(o.id(), amount, reference);
                log.info("SePay giao dịch {} ({} đ) khớp đơn {} -> {}", txId, amount, o.code(), ok ? "đã thu" : "chưa đủ tiền");
                return;
            }
        }
    }

    /**
     * Nội dung chuyển khoản có chứa mã đơn không. So sánh sau khi bỏ dấu, dấu cách, gạch ngang, đổi chữ HOA,
     * vì ngân hàng hay thêm chữ ("MBVCB.123.DH202612030007.CT tu ...") hoặc tự bỏ ký tự "-".
     * Sau mã đơn không được là chữ số: đơn DH...-1000 không khớp nhầm giao dịch của đơn DH...-10007.
     */
    public static boolean contentHasCode(String content, String orderCode) {
        String k = upper(orderCode).replaceAll("[^A-Z0-9]", "");
        if (k.isEmpty()) {
            return false;
        }
        String c = upper(content);
        // Cách 1: dấu cách là ranh giới, bỏ "-" "." trong chữ: "dh20261203-0007 103000" -> "DH202612030007 103000"
        // Cách 2: mọi ký tự lạ là ranh giới: "MBVCB.123.DH202612030007.103000"
        return containsWord(c.replaceAll("\\s+", " ").replaceAll("[^A-Z0-9 ]", ""), k)
                || containsWord(c.replaceAll("[^A-Z0-9]+", " "), k);
    }

    private static boolean containsWord(String text, String code) {
        for (int i = text.indexOf(code); i >= 0; i = text.indexOf(code, i + 1)) {
            int end = i + code.length();
            if (end >= text.length() || !Character.isDigit(text.charAt(end))) {
                return true;
            }
        }
        return false;
    }

    /** Bỏ dấu tiếng Việt, đổi chữ HOA. */
    private static String upper(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toUpperCase(Locale.ROOT);
    }
}
