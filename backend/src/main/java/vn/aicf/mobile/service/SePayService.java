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

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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

@Service
public class SePayService {

    static final String DEFAULT_API_URL = "https://my.sepay.vn/userapi/transactions/list";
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

    public SePaySettings status() {
        return new SePaySettings(!token().isBlank());
    }

    public SePaySettings update(String apiToken, boolean clear) {
        if (clear) {
            settings.set(SettingsService.SEPAY_API_TOKEN, "");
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
                importBankAccount();
            } catch (ApiException e) {
                log.info("Chưa lấy được tài khoản ngân hàng từ SePay: {}", e.getMessage());
            }
        }
        return status();
    }

    private String token() {
        return settings.get(SettingsService.SEPAY_API_TOKEN, "");
    }

    public PaymentCheck check(Long orderId) {
        OrderResponse o = orders.get(orderId);
        boolean auto = !token().isBlank();
        if (o.paid()) {
            return new PaymentCheck(true, auto, "Đã nhận tiền", o);
        }
        if (!auto) {
            return new PaymentCheck(false, false, "Chưa nối SePay: kiểm tra tiền về rồi bấm xác nhận", o);
        }
        String error = pollSePay();
        o = orders.get(orderId);
        if (o.paid()) {
            return new PaymentCheck(true, true, "Đã nhận tiền", o);
        }
        return new PaymentCheck(false, true, error != null ? error : "Đang chờ tiền về… (SePay tự xác nhận)", o);
    }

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

    record Incoming(String id, String content, long amount, String reference) {
    }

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

    // Có ngân hàng (vd BIDV cá nhân) SePay chỉ thấy tiền vào TÀI KHOẢN ẢO (VA, "va_only": true),
    // nên mã QR phải dùng số VA thì SePay mới báo tiền về.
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

    private static JsonNode firstActive(JsonNode body) {
        for (JsonNode n : body.path("data")) {
            if ("1".equals(n.path("active").asText())) {
                return n;
            }
        }
        return null;
    }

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

    // Ngân hàng hay thêm chữ ("MBVCB.123.DH202612030007.CT tu ...") hoặc tự bỏ "-", nên so sau khi bỏ dấu, dấu cách, gạch ngang.
    // Sau mã đơn không được là chữ số: đơn DH...-1000 không khớp nhầm giao dịch của đơn DH...-10007.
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

    private static String upper(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toUpperCase(Locale.ROOT);
    }
}
