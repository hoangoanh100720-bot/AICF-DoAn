package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * KIỂM THỬ KHỐI 9 - CA LÀM & KÉT (TV2): mở ca, thu tiền mặt chỉ khi có ca, thu / chi kèm lý do, đóng ca tính chênh lệch,
 * lệch két thì báo quản lý.
 */
class ShiftApiTest extends ApiTestBase {

    @Test
    void openSellCloseShiftWithCashDifference() throws Exception {
        closeShiftIfOpen();   // bắt đầu từ trạng thái "chưa mở ca"
        String staff = staff();
        String manager = manager();

        // Chưa mở ca: thu tiền mặt bị từ chối (409), chuyển khoản vẫn thu được
        long a = takeaway(staff, 4, 1);   // 1 Latte = 45.000 đ
        read(auth(post("/api/orders/" + a + "/pay"), staff).content("{\"paymentMethod\":\"CASH\",\"amountReceived\":50000}"), 409);
        assertThat(currentShift(staff)).isNull();

        // Pha chế không có quyền mở ca; thu ngân mở ca với 500.000 đ; mở lần 2 -> 409
        read(auth(post("/api/shifts/open"), barista()).content("{\"openingCash\":500000}"), 403);
        read(auth(post("/api/shifts/open"), staff).content("{\"openingCash\":-1}"), 400);
        JsonNode opened = read(auth(post("/api/shifts/open"), staff).content("{\"openingCash\":500000,\"note\":\"Ca sáng\"}"), 201);
        assertThat(opened.path("status").asText()).isEqualTo("OPEN");
        assertThat(opened.path("openedByName").asText()).isEqualTo("Nhân viên bán hàng");
        read(auth(post("/api/shifts/open"), manager).content("{\"openingCash\":0}"), 409);
        long sales0 = opened.path("cashSales").asLong();

        // Thu tiền mặt bill 45.000 -> vào két của ca
        read(auth(post("/api/orders/" + a + "/pay"), staff).content("{\"paymentMethod\":\"CASH\",\"amountReceived\":50000}"), 200);

        // Chi mua đá 20.000, thu khách trả nợ 10.000; thiếu lý do / số tiền 0 -> 400
        read(auth(post("/api/shifts/current/entries"), staff).content("{\"type\":\"OUT\",\"amount\":20000,\"reason\":\" \"}"), 400);
        read(auth(post("/api/shifts/current/entries"), staff).content("{\"type\":\"IN\",\"amount\":0,\"reason\":\"x\"}"), 400);
        read(auth(post("/api/shifts/current/entries"), staff).content("{\"type\":\"OUT\",\"amount\":20000,\"reason\":\"Mua đá\"}"), 201);
        JsonNode cur = read(auth(post("/api/shifts/current/entries"), staff)
                .content("{\"type\":\"IN\",\"amount\":10000,\"reason\":\"Khách trả nợ\"}"), 201);
        assertThat(cur.path("cashSales").asLong()).isEqualTo(sales0 + 45000);
        assertThat(cur.path("cashIn").asLong()).isEqualTo(10000);
        assertThat(cur.path("cashOut").asLong()).isEqualTo(20000);
        long expected = 500000 + sales0 + 45000 + 10000 - 20000;
        assertThat(cur.path("expectedCash").asLong()).isEqualTo(expected);
        assertThat(cur.path("entries").size()).isEqualTo(2);
        assertThat(cur.path("entries").get(0).path("typeLabel").asText()).isEqualTo("Chi ra");

        // Đóng ca: đếm thiếu 5.000 -> chênh lệch -5.000, quản lý nhận thông báo "Két THIẾU"
        JsonNode closed = read(auth(post("/api/shifts/current/close"), staff)
                .content("{\"countedCash\":" + (expected - 5000) + ",\"note\":\"Thối nhầm\"}"), 200);
        assertThat(closed.path("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.path("difference").asLong()).isEqualTo(-5000);
        assertThat(closed.path("note").asText()).isEqualTo("Ca sáng | Thối nhầm");
        assertThat(hasNotification(manager, "Két THIẾU 5.000 đ", "Thối nhầm")).isTrue();

        // Đóng rồi: không còn ca mở -> thu tiền mặt / thu chi / đóng lại đều 409
        assertThat(currentShift(staff)).isNull();
        read(auth(post("/api/shifts/current/close"), staff).content("{\"countedCash\":0}"), 409);
        read(auth(post("/api/shifts/current/entries"), staff).content("{\"type\":\"IN\",\"amount\":1000,\"reason\":\"x\"}"), 409);

        // Lịch sử ca: quản lý xem được, thu ngân không; ca đã đóng giữ nguyên số đã chốt
        read(auth(get("/api/shifts"), staff), 403);
        JsonNode history = read(auth(get("/api/shifts"), manager), 200);
        long shiftId = closed.path("id").asLong();
        assertThat(history.get(0).path("id").asLong()).isEqualTo(shiftId);
        JsonNode one = read(auth(get("/api/shifts/" + shiftId), manager), 200);
        assertThat(one.path("countedCash").asLong()).isEqualTo(expected - 5000);
        assertThat(one.path("closedByName").asText()).isEqualTo("Nhân viên bán hàng");
        read(auth(get("/api/shifts/999999"), manager), 404);
    }
}
