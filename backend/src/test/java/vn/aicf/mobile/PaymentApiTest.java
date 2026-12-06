package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import vn.aicf.mobile.service.SePayService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * KIỂM THỬ KHỐI 5 - THANH TOÁN CHUYỂN KHOẢN (TV3): mã VietQR đúng chuẩn NAPAS, SePay tự xác nhận khi tiền về.
 */
class PaymentApiTest extends ApiTestBase {

    @Test
    void vietQrForBankTransfer() throws Exception {
        // Mã kiểm tra CRC16-CCITT chuẩn: "123456789" -> 29B1
        assertThat(vn.aicf.mobile.service.VietQrService.crc16("123456789")).isEqualTo("29B1");
        String owner = login("chu", "chu123");
        String staff = login("nhanvien", "nhanvien123");
        long id = takeaway(staff, 4, 1);   // 1 Latte = 45.000 đ
        // Chưa cài tài khoản nhận tiền -> 409; quản lý không được cài
        read(auth(get("/api/orders/" + id + "/vietqr"), staff), 409);
        read(auth(put("/api/settings/bank"), login("quanly", "quanly123")).content("{\"bankBin\":\"970436\"}"), 403);
        read(auth(put("/api/settings/bank"), owner).content("{\"bankBin\":\"12\"}"), 400);
        JsonNode bank = read(auth(put("/api/settings/bank"), owner).content(
                "{\"bankBin\":\"970436\",\"bankName\":\"Vietcombank\",\"accountNo\":\"0123456789\",\"accountName\":\"nguyen van an\"}"), 200);
        assertThat(bank.path("configured").asBoolean()).isTrue();
        assertThat(bank.path("accountName").asText()).isEqualTo("NGUYEN VAN AN");

        JsonNode qr = read(auth(get("/api/orders/" + id + "/vietqr"), staff), 200);
        String payload = qr.path("payload").asText();
        assertThat(payload).startsWith("000201010212");                      // mã động
        assertThat(payload).contains("0010A000000727");                       // NAPAS
        assertThat(payload).contains("0006970436").contains("01100123456789"); // BIN + số tài khoản
        assertThat(payload).contains("5303704").contains("540545000").contains("5802VN");
        assertThat(payload).contains(qr.path("content").asText());
        String body = payload.substring(0, payload.length() - 4);
        assertThat(payload.substring(payload.length() - 4)).isEqualTo(vn.aicf.mobile.service.VietQrService.crc16(body));
        assertThat(qr.path("svg").asText()).startsWith("<svg");
        // Thu tiền rồi thì không lấy mã nữa
        read(auth(post("/api/orders/" + id + "/pay"), staff).content("{\"paymentMethod\":\"BANK_TRANSFER\"}"), 200);
        read(auth(get("/api/orders/" + id + "/vietqr"), staff), 409);
    }

    @Test
    void sePayConfirmsBankTransferAutomatically() throws Exception {
        // Đối chiếu nội dung chuyển khoản với mã đơn: ngân hàng thêm chữ, bỏ dấu "-", nhưng không khớp nhầm đơn số dài hơn
        assertThat(SePayService.contentHasCode("MBVCB.123.DH202612030007.CT tu NGUYEN VAN A", "DH20261203-0007")).isTrue();
        assertThat(SePayService.contentHasCode("dh20261203-0007 103000", "DH20261203-0007")).isTrue();
        assertThat(SePayService.contentHasCode("DH2026120310007", "DH20261203-1000")).isFalse();
        assertThat(SePayService.contentHasCode("chuyen tien", "DH20261203-0007")).isFalse();

        String owner = login("chu", "chu123");
        String staff = login("nhanvien", "nhanvien123");
        long id = takeaway(staff, 4, 1);   // 1 Latte = 45.000 đ
        String code = read(auth(get("/api/orders/" + id), staff), 200).path("code").asText();
        String hook = "/api/payments/sepay/webhook";
        java.util.function.BiFunction<Long, Long, String> tx = (txId, amount) -> "{\"id\":" + txId
                + ",\"gateway\":\"Vietcombank\",\"transferType\":\"in\",\"transferAmount\":" + amount
                + ",\"content\":\"MBVCB.88 " + code.replace("-", "") + " CT tu NGUYEN VAN A\",\"referenceCode\":\"FT1\"}";

        // Chưa cài khóa webhook -> 403; chỉ chủ quán cài được; sai khóa -> 401
        mvc.perform(post(hook).contentType(MediaType.APPLICATION_JSON).header("Authorization", "Apikey abc").content(tx.apply(1L, 45000L)))
                .andExpect(status().isForbidden());
        read(auth(put("/api/settings/sepay"), staff).content("{\"webhookKey\":\"khoa-bi-mat-123\"}"), 403);
        JsonNode st = read(auth(put("/api/settings/sepay"), owner).content("{\"webhookKey\":\"khoa-bi-mat-123\"}"), 200);
        assertThat(st.path("webhookKeySet").asBoolean()).isTrue();
        assertThat(st.path("apiTokenSet").asBoolean()).isFalse();
        mvc.perform(post(hook).contentType(MediaType.APPLICATION_JSON).header("Authorization", "Apikey sai").content(tx.apply(1L, 45000L)))
                .andExpect(status().isUnauthorized());

        // Chuyển THIẾU: SePay vẫn nhận success, bill chưa thu
        mvc.perform(post(hook).contentType(MediaType.APPLICATION_JSON).header("Authorization", "Apikey khoa-bi-mat-123")
                .content(tx.apply(9001L, 40000L))).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        JsonNode check = read(auth(post("/api/payments/sepay/check/" + id), staff), 200);
        assertThat(check.path("paid").asBoolean()).isFalse();
        assertThat(check.path("autoConfirm").asBoolean()).isTrue();
        // Chuyển ĐỦ -> tự ghi đã thu bằng Chuyển khoản; SePay gửi lại cùng giao dịch cũng không sao
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(hook).contentType(MediaType.APPLICATION_JSON).header("Authorization", "Apikey khoa-bi-mat-123")
                    .content(tx.apply(9002L, 45000L))).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        }
        JsonNode paid = read(auth(get("/api/orders/" + id), staff), 200);
        assertThat(paid.path("paid").asBoolean()).isTrue();
        assertThat(paid.path("paymentMethod").asText()).isEqualTo("BANK_TRANSFER");
        assertThat(read(auth(post("/api/payments/sepay/check/" + id), staff), 200).path("paid").asBoolean()).isTrue();

        // Cách 1 - API Token: token sai bị từ chối khi lưu; đúng thì app hỏi -> máy chủ hỏi SePay -> tự ghi đã thu
        read(auth(put("/api/settings/sepay"), owner).content("{\"apiToken\":\"tok-sai\"}"), 400);
        long id2 = takeaway(staff, 4, 2);   // 90.000 đ
        String code2 = read(auth(get("/api/orders/" + id2), staff), 200).path("code").asText();
        sePayBody = "{\"status\":200,\"messages\":{\"success\":true},\"transactions\":[{\"id\":\"77001\",\"amount_in\":\"90000.00\","
                + "\"amount_out\":\"0.00\",\"transaction_content\":\"" + code2 + " chuyen khoan\",\"reference_number\":\"FT2\"}]}";
        assertThat(read(auth(put("/api/settings/sepay"), owner).content("{\"apiToken\":\"tok-ok\"}"), 200)
                .path("apiTokenSet").asBoolean()).isTrue();
        JsonNode polled = read(auth(post("/api/payments/sepay/check/" + id2), staff), 200);
        assertThat(polled.path("paid").asBoolean()).isTrue();
        assertThat(polled.path("order").path("paymentMethod").asText()).isEqualTo("BANK_TRANSFER");

        // Lưu token xong máy chủ tự lấy tài khoản đã liên kết trên SePay: BIDV chỉ nhận qua VA -> mã QR dùng số VA
        JsonNode bank = read(auth(get("/api/settings/bank"), owner), 200);
        assertThat(bank.path("bankBin").asText()).isEqualTo("970418");
        assertThat(bank.path("accountNo").asText()).isEqualTo("96247000001");
        assertThat(bank.path("accountName").asText()).isEqualTo("NGUYEN VAN AN");
        read(auth(put("/api/settings/bank"), owner).content("{\"accountNo\":\"0123456789\"}"), 200);
        assertThat(read(auth(put("/api/settings/bank"), owner).content("{\"fromSePay\":true}"), 200)
                .path("accountNo").asText()).isEqualTo("96247000001");

        // Tắt SePay
        JsonNode off = read(auth(put("/api/settings/sepay"), owner).content("{\"clear\":true}"), 200);
        assertThat(off.path("apiTokenSet").asBoolean()).isFalse();
        assertThat(off.path("webhookKeySet").asBoolean()).isFalse();
        read(auth(put("/api/settings/bank"), owner).content("{\"fromSePay\":true}"), 409);   // chưa nối SePay
        sePayBody = "{\"status\":200,\"transactions\":[]}";
    }
}
