package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * KIỂM THỬ KHỐI 4 - GỌI MÓN & PHA CHẾ (TV3): mở bill, gọi thêm, bớt món, trạng thái từng món, hủy đơn, chống gửi trùng.
 * Thu tiền mặt cần ca đang mở (nối khối Ca & két) -> gọi ensureShiftOpen() trước.
 */
class OrderApiTest extends ApiTestBase {

    @Test
    void tableOrderFullFlow() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        // Mở bill bàn 1: 2 cà phê sữa đá + 1 cà phê đen
        JsonNode order = read(auth(post("/api/orders"), staff).content("""
                {"orderType":"DINE_IN","tableId":1,"items":[{"productId":1,"quantity":2,"note":"ít đá"},{"productId":2,"quantity":1}]}
                """), 201);
        long id = order.path("id").asLong();
        assertThat(order.path("status").asText()).isEqualTo("NEW");
        assertThat(order.path("totalAmount").asLong()).isEqualTo(2 * 29000 + 25000);   // giá lấy từ CSDL
        assertThat(order.path("code").asText()).startsWith("DH").endsWith(String.format("%04d", id));
        assertThat(order.path("createdByName").asText()).isEqualTo("Nhân viên bán hàng");

        // Bàn đang có bill thì không mở bill thứ 2
        read(auth(post("/api/orders"), staff).content("{\"orderType\":\"DINE_IN\",\"tableId\":1,\"items\":[{\"productId\":1,\"quantity\":1}]}"), 409);

        // Gọi thêm 1 bạc xỉu, bớt cà phê đen gọi nhầm
        JsonNode more = read(auth(post("/api/orders/" + id + "/items"), staff).content("{\"items\":[{\"productId\":3,\"quantity\":1}]}"), 200);
        assertThat(more.path("items").size()).isEqualTo(3);
        long blackId = more.path("items").get(1).path("id").asLong();
        JsonNode less = read(auth(delete("/api/orders/" + id + "/items/" + blackId), staff), 200);
        assertThat(less.path("totalAmount").asLong()).isEqualTo(2 * 29000 + 32000);

        // Pha chế đi đúng luồng; nhảy cóc sang SERVED / chuyển tay COMPLETED bị từ chối
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"SERVED\"}"), 409);
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"COMPLETED\"}"), 400);
        for (String s : new String[]{"PREPARING", "READY"}) {
            read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"" + s + "\"}"), 200);
        }
        // Đã pha: không bớt món được nữa; nhân viên không hủy được nữa
        read(auth(delete("/api/orders/" + id + "/items/" + less.path("items").get(0).path("id").asLong()), staff), 409);
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"CANCELLED\"}"), 403);
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"SERVED\"}"), 200);

        // Thu tiền mặt: đưa thiếu -> 400; đưa 100.000 -> thối 10.000, bill hoàn tất, bàn trống lại
        ensureShiftOpen();   // tiền mặt phải vào két của 1 ca đang mở
        read(auth(post("/api/orders/" + id + "/pay"), staff).content("{\"paymentMethod\":\"CASH\",\"amountReceived\":50000}"), 400);
        JsonNode paid = read(auth(post("/api/orders/" + id + "/pay"), staff).content("{\"paymentMethod\":\"CASH\",\"amountReceived\":100000}"), 200);
        assertThat(paid.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(paid.path("changeAmount").asLong()).isEqualTo(100000 - 90000);
        read(auth(post("/api/orders/" + id + "/pay"), staff).content("{\"paymentMethod\":\"CASH\"}"), 409);
        read(auth(post("/api/orders"), staff).content("{\"orderType\":\"DINE_IN\",\"tableId\":1,\"items\":[{\"productId\":4,\"quantity\":1}]}"), 201);

        // Quản lý nhận thông báo đơn mới; tổng quan có doanh thu tiền mặt
        String manager = login("quanly", "quanly123");
        JsonNode unread = read(auth(get("/api/notifications/unread-count"), manager), 200);
        assertThat(unread.path("unread").asLong()).isGreaterThanOrEqualTo(1);
        JsonNode dash = read(auth(get("/api/stats/dashboard"), manager), 200);
        assertThat(dash.path("revenue").asLong()).isGreaterThanOrEqualTo(90000);
        assertThat(dash.path("cashRevenue").asLong()).isGreaterThanOrEqualTo(90000);
    }

    @Test
    void takeawayPrepaidAndCancelRules() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        // Mang đi trả trước bằng chuyển khoản: đã thu tiền nhưng chưa giao -> vẫn mở
        JsonNode o = read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":5,\"quantity\":1}]}"), 201);
        long id = o.path("id").asLong();
        JsonNode paid = read(auth(post("/api/orders/" + id + "/pay"), staff).content("{\"paymentMethod\":\"BANK_TRANSFER\"}"), 200);
        assertThat(paid.path("status").asText()).isEqualTo("NEW");
        assertThat(paid.path("paid").asBoolean()).isTrue();
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"CANCELLED\"}"), 409);   // đã thu tiền
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"READY\"}"), 200);
        JsonNode done = read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"SERVED\"}"), 200);
        assertThat(done.path("status").asText()).isEqualTo("COMPLETED");

        // Đơn chưa pha: nhân viên hủy được, nhưng BẮT BUỘC ghi lý do (bỏ trống / toàn dấu cách -> 400)
        long a = read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":6,\"quantity\":1}]}"), 201).path("id").asLong();
        read(auth(patch("/api/orders/" + a + "/status"), staff).content("{\"status\":\"CANCELLED\"}"), 400);
        read(auth(patch("/api/orders/" + a + "/status"), staff).content("{\"status\":\"CANCELLED\",\"cancelReason\":\"   \"}"), 400);
        JsonNode cancelled = read(auth(patch("/api/orders/" + a + "/status"), staff)
                .content("{\"status\":\"CANCELLED\",\"cancelReason\":\" Khách đổi ý \"}"), 200);
        assertThat(cancelled.path("cancelReason").asText()).isEqualTo("Khách đổi ý");
        // Đơn đang pha: chỉ quản lý hủy được (cũng phải có lý do)
        long b = read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":6,\"quantity\":1}]}"), 201).path("id").asLong();
        read(auth(patch("/api/orders/" + b + "/status"), staff).content("{\"status\":\"PREPARING\"}"), 200);
        read(auth(patch("/api/orders/" + b + "/status"), staff).content("{\"status\":\"CANCELLED\",\"cancelReason\":\"Khách chờ lâu\"}"), 403);
        String manager = login("quanly", "quanly123");
        read(auth(patch("/api/orders/" + b + "/status"), manager).content("{\"status\":\"CANCELLED\"}"), 400);
        JsonNode c = read(auth(patch("/api/orders/" + b + "/status"), manager)
                .content("{\"status\":\"CANCELLED\",\"cancelReason\":\"Khách bỏ về\"}"), 200);
        assertThat(c.path("cancelReason").asText()).isEqualTo("Khách bỏ về");
    }

    /** Trạng thái (stage) của món có tên productName trong bill. */
    private static String stageOf(JsonNode order, String productName) {
        for (JsonNode i : order.path("items")) {
            if (i.path("productName").asText().equals(productName)) {
                return i.path("stage").asText();
            }
        }
        throw new AssertionError("Bill không có món " + productName);
    }

    /** Id dòng món có tên productName trong bill. */
    private static long itemIdOf(JsonNode order, String productName) {
        for (JsonNode i : order.path("items")) {
            if (i.path("productName").asText().equals(productName)) {
                return i.path("id").asLong();
            }
        }
        throw new AssertionError("Bill không có món " + productName);
    }

    @Test
    void addMoreAfterServedKeepsEachItemStage() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        // Bàn 2: 2 Cà phê sữa đá -> pha xong -> mang ra
        long id = read(auth(post("/api/orders"), staff).content(
                "{\"orderType\":\"DINE_IN\",\"tableId\":2,\"items\":[{\"productId\":1,\"quantity\":2}]}"), 201).path("id").asLong();
        moveTo(staff, id, "PREPARING");
        JsonNode ready = read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"READY\"}"), 200);
        assertThat(stageOf(ready, "Cà phê sữa đá")).isEqualTo("READY");
        assertThat(ready.path("items").get(0).path("madeAt").isNull()).isFalse();
        moveTo(staff, id, "SERVED");

        // Khách gọi thêm 1 Trà đào: cả bill về "Chờ pha" nhưng 2 ly cà phê VẪN là "Đã mang ra"
        JsonNode more = read(auth(post("/api/orders/" + id + "/items"), staff).content("{\"items\":[{\"productId\":6,\"quantity\":1}]}"), 200);
        assertThat(more.path("status").asText()).isEqualTo("NEW");
        assertThat(stageOf(more, "Cà phê sữa đá")).isEqualTo("SERVED");
        assertThat(stageOf(more, "Trà đào cam sả")).isEqualTo("PENDING");

        // Món đã mang ra: không ai bớt được; nhân viên không hủy được cả bill (kể cả có lý do)
        read(auth(delete("/api/orders/" + id + "/items/" + itemIdOf(more, "Cà phê sữa đá")), staff), 409);
        read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"CANCELLED\",\"cancelReason\":\"Khách đổi ý\"}"), 403);

        // Bớt món gọi thêm (chưa pha) được; bớt xong không còn gì để pha -> bill về lại "Đã phục vụ"
        JsonNode less = read(auth(delete("/api/orders/" + id + "/items/" + itemIdOf(more, "Trà đào cam sả")), staff), 200);
        assertThat(less.path("status").asText()).isEqualTo("SERVED");
        assertThat(less.path("items").size()).isEqualTo(1);

        // Gọi thêm lại -> quầy bấm Xong: chỉ món mới được ghi "xong", 2 ly cũ giữ "Đã mang ra"
        read(auth(post("/api/orders/" + id + "/items"), staff).content("{\"items\":[{\"productId\":6,\"quantity\":1}]}"), 200);
        JsonNode ready2 = read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"READY\"}"), 200);
        assertThat(stageOf(ready2, "Cà phê sữa đá")).isEqualTo("SERVED");
        assertThat(stageOf(ready2, "Trà đào cam sả")).isEqualTo("READY");
        JsonNode served = read(auth(patch("/api/orders/" + id + "/status"), staff).content("{\"status\":\"SERVED\"}"), 200);
        assertThat(stageOf(served, "Trà đào cam sả")).isEqualTo("SERVED");

        // Thu tiền theo tổng CŨ (màn Thu tiền mở trước khi gọi thêm) -> 409; đúng tổng -> hoàn tất
        long total = served.path("totalAmount").asLong();
        assertThat(total).isEqualTo(2 * 29000 + 39000);
        read(auth(post("/api/orders/" + id + "/pay"), staff).content("{\"paymentMethod\":\"BANK_TRANSFER\",\"expectedTotal\":58000}"), 409);
        assertThat(read(auth(get("/api/orders/" + id), staff), 200).path("paid").asBoolean()).isFalse();
        JsonNode paid = read(auth(post("/api/orders/" + id + "/pay"), staff)
                .content("{\"paymentMethod\":\"BANK_TRANSFER\",\"expectedTotal\":" + total + "}"), 200);
        assertThat(paid.path("status").asText()).isEqualTo("COMPLETED");
    }

    @Test
    void sameRequestIdIsSavedOnlyOnce() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        // Mang đi: mạng chậm, app gửi lại cùng mã -> vẫn 1 bill
        String body = "{\"orderType\":\"TAKEAWAY\",\"requestId\":\"phieu-mang-di-1\",\"items\":[{\"productId\":2,\"quantity\":1}]}";
        long first = read(auth(post("/api/orders"), staff).content(body), 201).path("id").asLong();
        long again = read(auth(post("/api/orders"), staff).content(body), 201).path("id").asLong();
        assertThat(again).isEqualTo(first);

        // Tại bàn: lần gửi lại nhận đúng bill vừa mở, KHÔNG bị báo "bàn đang có bill"
        String table = "{\"orderType\":\"DINE_IN\",\"tableId\":3,\"requestId\":\"phieu-ban-3\",\"items\":[{\"productId\":1,\"quantity\":1}]}";
        long t1 = read(auth(post("/api/orders"), staff).content(table), 201).path("id").asLong();
        assertThat(read(auth(post("/api/orders"), staff).content(table), 201).path("id").asLong()).isEqualTo(t1);
        // Mã khác (phiếu mới) cho bàn đang có bill -> vẫn 409 như cũ
        read(auth(post("/api/orders"), staff).content(table.replace("phieu-ban-3", "phieu-khac")), 409);

        // Gọi thêm 2 lần cùng mã -> chỉ thêm 1 lần
        String add = "{\"requestId\":\"goi-them-1\",\"items\":[{\"productId\":3,\"quantity\":2}]}";
        assertThat(read(auth(post("/api/orders/" + t1 + "/items"), staff).content(add), 200).path("itemCount").asInt()).isEqualTo(3);
        assertThat(read(auth(post("/api/orders/" + t1 + "/items"), staff).content(add), 200).path("itemCount").asInt()).isEqualTo(3);
        // Không gửi mã (Swagger / app cũ) thì vẫn thêm bình thường
        assertThat(read(auth(post("/api/orders/" + t1 + "/items"), staff).content("{\"items\":[{\"productId\":3,\"quantity\":1}]}"), 200)
                .path("itemCount").asInt()).isEqualTo(4);
        // Mã quá dài -> 400
        read(auth(post("/api/orders"), staff).content(body.replace("phieu-mang-di-1", "x".repeat(65))), 400);
    }
}
