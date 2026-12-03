package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.auth.FirebaseToken;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.aicf.mobile.service.firebase.FirebaseService;

import com.sun.net.httpserver.HttpServer;
import vn.aicf.mobile.service.SePayService;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * KIỂM THỬ TÍCH HỢP REST API của app bán hàng (chủ quán / quản lý / nhân viên) trên CSDL SQLite thật (file tạm, xóa sau khi chạy):
 * khởi động cả ứng dụng Spring, gọi API qua MockMvc (giả lập HTTP, không mở cổng mạng).
 * Firebase được GIẢ LẬP (@MockitoBean FirebaseService): test không gọi mạng tới Google, tự quy định
 * "ID token X thuộc uid / email nào" để kiểm tra luồng đăng ký / đăng nhập Firebase.
 * Chạy:  mvnw test
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiFlowTest {

    private static Path dataDir;

    @Autowired
    MockMvc mvc;

    /** Firebase giả: mặc định isEnabled() = false (như máy chưa cấu hình), verifyIdToken do từng test quy định. */
    @MockitoBean
    FirebaseService firebase;
    @Autowired
    ObjectMapper json;

    /** Trỏ CSDL vào thư mục tạm riêng cho lần chạy test (không đụng dữ liệu thật). */
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        dataDir = Files.createTempDirectory("aicf-test-");
        r.add("app.data-dir", () -> dataDir.toString().replace('\\', '/'));
        r.add("app.frontend-dir", () -> "");
        r.add("app.ai.gemini-api-key", () -> "");   // test luôn dùng chế độ cơ bản, không gọi AI thật
        r.add("app.ai.claude-api-key", () -> "");
        // "SePay giả" chạy trong test: trả danh sách giao dịch sePayBody, chỉ nhận API Token "tok-ok"
        HttpServer fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/userapi/transactions/list", ex -> {
            boolean ok = "Bearer tok-ok".equals(ex.getRequestHeaders().getFirst("Authorization"));
            byte[] out = (ok ? sePayBody : "{\"status\":401,\"error\":\"unauthorized\"}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(ok ? 200 : 401, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        fake.start();
        r.add("app.sepay.api-url", () -> "http://127.0.0.1:" + fake.getAddress().getPort() + "/userapi/transactions/list");
    }

    /** Dữ liệu "SePay giả" trả về (đổi trong bài kiểm thử SePay). */
    private static volatile String sePayBody = "{\"status\":200,\"transactions\":[]}";

    // ---------- tiện ích ----------

    private String login(String user, String pass) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("token").asText();
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private JsonNode read(MockHttpServletRequestBuilder b, int expectedStatus) throws Exception {
        String body = mvc.perform(b).andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
        return body.isEmpty() ? null : json.readTree(body);
    }

    // ---------- các bài kiểm thử ----------

    @Test
    void menuAndShopInfo() throws Exception {
        // Thông tin quán mở tự do (màn đăng nhập cần tên quán); thực đơn phải đăng nhập
        mvc.perform(get("/api/shop")).andExpect(status().isOk()).andExpect(jsonPath("$.aiMode").value("OFFLINE"))
                .andExpect(jsonPath("$.firebaseEnabled").value(false));
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        String staff = login("nhanvien", "nhanvien123");
        mvc.perform(auth(get("/api/categories"), staff)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4));
        mvc.perform(auth(get("/api/products"), staff).param("categoryId", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].categoryName").value("Cà phê"))
                .andExpect(jsonPath("$[0].bestSeller").isBoolean());
    }

    @Test
    void securityRulesByRole() throws Exception {
        mvc.perform(get("/api/orders/active")).andExpect(status().isUnauthorized());
        String staff = login("nhanvien", "nhanvien123");
        mvc.perform(auth(get("/api/stats/dashboard"), staff)).andExpect(status().isForbidden());
        mvc.perform(auth(post("/api/categories"), staff).content("{\"name\":\"X\"}")).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/users"), staff)).andExpect(status().isForbidden());
        String manager = login("quanly", "quanly123");
        mvc.perform(auth(get("/api/stats/dashboard"), manager)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/settings/ai"), manager)).andExpect(status().isForbidden());   // chỉ chủ quán
        mvc.perform(auth(get("/api/settings/ai"), login("chu", "chu123"))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"nhanvien\",\"password\":\"sai\"}")).andExpect(status().isUnauthorized());
    }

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

    @Test
    void userManagementRules() throws Exception {
        String owner = login("chu", "chu123");
        String manager = login("quanly", "quanly123");
        // Quản lý tạo được nhân viên, không tạo được quản lý
        JsonNode lan = read(auth(post("/api/users"), manager).content("""
                {"username":"lan","password":"lan123","fullName":"Nguyễn Thị Lan","role":"STAFF"}
                """), 201);
        read(auth(post("/api/users"), manager).content("""
                {"username":"hung","password":"hung123","fullName":"Hùng","role":"MANAGER"}
                """), 403);
        read(auth(post("/api/users"), owner).content("""
                {"username":"lan","password":"lan123","fullName":"Trùng tên","role":"STAFF"}
                """), 409);
        // Nhân viên mới đăng nhập được; bị khóa thì không
        login("lan", "lan123");
        long lanId = lan.path("id").asLong();
        read(auth(put("/api/users/" + lanId), manager).content("{\"fullName\":\"Nguyễn Thị Lan\",\"role\":\"STAFF\",\"active\":false}"), 200);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"lan\",\"password\":\"lan123\"}")).andExpect(status().isForbidden());
        // Chủ quán không tự khóa / tự hạ quyền mình được
        long ownerId = read(auth(get("/api/users/me"), owner), 200).path("id").asLong();
        read(auth(put("/api/users/" + ownerId), owner).content("{\"fullName\":\"Chủ quán\",\"role\":\"STAFF\",\"active\":true}"), 400);
    }

    @Test
    void validationAndCrudRules() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[]}"), 400);   // chưa chọn món
        read(auth(post("/api/orders"), staff).content("{\"orderType\":\"DINE_IN\",\"items\":[{\"productId\":1,\"quantity\":1}]}"), 400);

        String manager = login("quanly", "quanly123");
        read(auth(delete("/api/categories/1"), manager), 409);   // danh mục còn món
        JsonNode t = read(auth(post("/api/tables"), manager).content("{\"name\":\"Bàn test\",\"seats\":2,\"active\":true}"), 201);
        read(auth(post("/api/tables"), manager).content("{\"name\":\"Bàn test\",\"seats\":2,\"active\":true}"), 409); // trùng tên
        long tid = t.path("id").asLong();
        JsonNode upd = read(auth(put("/api/tables/" + tid), manager).content("{\"name\":\"Bàn test 2\",\"seats\":6,\"active\":false}"), 200);
        assertThat(upd.path("seats").asInt()).isEqualTo(6);
        read(auth(delete("/api/tables/" + tid), manager), 204);
        read(auth(get("/api/tables/" + tid), manager), 404);
    }

    @Test
    void chatAnswersInOfflineModeWithRealData() throws Exception {
        String manager = login("quanly", "quanly123");
        JsonNode r = read(auth(post("/api/chat"), manager).content("{\"message\":\"Thực đơn có gì?\"}"), 200);
        assertThat(r.path("mode").asText()).isEqualTo("OFFLINE");
        assertThat(r.path("reply").asText()).contains("Cà phê sữa đá");
        JsonNode history = read(auth(get("/api/chat"), manager), 200);
        assertThat(history.size()).isEqualTo(2);   // câu hỏi + câu trả lời được lưu vào chat_messages
        // Nhân viên hỏi doanh thu -> bị từ chối bằng lời, không lộ số
        JsonNode s = read(auth(post("/api/chat"), login("nhanvien", "nhanvien123")).content("{\"message\":\"Doanh thu hôm nay?\"}"), 200);
        assertThat(s.path("reply").asText()).contains("chỉ chủ quán");
    }

    @Test
    void shopOpeningHoursParser() {
        java.time.LocalTime noon = java.time.LocalTime.NOON;
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("7:00 - 22:00 hằng ngày", noon)).isTrue();
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("6h - 11h30", noon)).isFalse();
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("18:00 - 2:00", java.time.LocalTime.of(1, 0))).isTrue();
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("Liên hệ", noon)).isNull();
    }

    /** Giả lập: Firebase xác nhận ID token này thuộc tài khoản Firebase (uid, email). */
    private void firebaseToken(String idToken, String uid, String email) {
        FirebaseToken t = mock(FirebaseToken.class);
        when(t.getUid()).thenReturn(uid);
        when(t.getEmail()).thenReturn(email);
        when(firebase.verifyIdToken(idToken)).thenReturn(t);
    }

    @Test
    void registerAndLoginWithFirebase() throws Exception {
        // 1. ĐĂNG KÝ: tạo tài khoản Nhân viên, tên đăng nhập sinh từ email, trả luôn JWT
        firebaseToken("tok-an", "uid-an", "An.Nguyen@Gmail.com");
        JsonNode reg = read(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-an\",\"fullName\":\"Nguyễn Văn An\",\"phone\":\"0901234567\"}"), 201);
        assertThat(reg.path("token").asText()).isNotBlank();
        assertThat(reg.path("user").path("role").asText()).isEqualTo("STAFF");
        assertThat(reg.path("user").path("username").asText()).isEqualTo("an.nguyen");
        assertThat(reg.path("user").path("email").asText()).isEqualTo("an.nguyen@gmail.com");
        long anId = reg.path("user").path("id").asLong();
        // Token vừa nhận dùng được ngay (vào app luôn sau khi đăng ký)
        assertThat(read(auth(get("/api/users/me"), reg.path("token").asText()), 200).path("id").asLong()).isEqualTo(anId);

        // 2. ĐĂNG NHẬP bằng Firebase: đúng tài khoản vừa đăng ký
        JsonNode in = read(post("/api/auth/firebase").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-an\"}"), 200);
        assertThat(in.path("user").path("id").asLong()).isEqualTo(anId);

        // Đăng ký lại cùng tài khoản Firebase: không tạo trùng
        JsonNode again = read(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-an\",\"fullName\":\"An\"}"), 201);
        assertThat(again.path("user").path("id").asLong()).isEqualTo(anId);

        // Email chưa đăng ký mà đăng nhập -> 403 (phải đăng ký trước); thiếu họ tên -> 400
        firebaseToken("tok-la", "uid-la", "nguoila@gmail.com");
        read(post("/api/auth/firebase").contentType(MediaType.APPLICATION_JSON).content("{\"idToken\":\"tok-la\"}"), 403);
        read(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-la\",\"fullName\":\"\"}"), 400);

        // Chủ quán đã tạo sẵn tài khoản có email -> đăng ký Firebase bằng email đó chỉ LIÊN KẾT, giữ nguyên vai trò
        String owner = login("chu", "chu123");
        long minhId = read(auth(post("/api/users"), owner).content("""
                {"username":"minh","password":"minh123","fullName":"Trần Minh","role":"MANAGER","email":"minh@quan.vn"}
                """), 201).path("id").asLong();
        firebaseToken("tok-minh", "uid-minh", "minh@quan.vn");
        JsonNode linked = read(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-minh\",\"fullName\":\"Minh\"}"), 201);
        assertThat(linked.path("user").path("id").asLong()).isEqualTo(minhId);
        assertThat(linked.path("user").path("role").asText()).isEqualTo("MANAGER");

        // Chủ quán gõ email có chữ HOA -> vẫn lưu chữ thường, đăng nhập Firebase khớp đúng tài khoản (không bị 403)
        long hoaId = read(auth(post("/api/users"), owner).content("""
                {"username":"hoa","password":"hoa123","fullName":"Lê Hoa","role":"MANAGER","email":"Hoa@Quan.VN"}
                """), 201).path("id").asLong();
        firebaseToken("tok-hoa", "uid-hoa", "hoa@quan.vn");
        JsonNode hoa = read(post("/api/auth/firebase").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-hoa\"}"), 200);
        assertThat(hoa.path("user").path("id").asLong()).isEqualTo(hoaId);
        assertThat(hoa.path("user").path("email").asText()).isEqualTo("hoa@quan.vn");

        // Chủ quán nhận thông báo có người tự đăng ký
        JsonNode inbox = read(auth(get("/api/notifications"), owner), 200);
        boolean notified = false;
        for (JsonNode n : inbox) {
            notified |= n.path("title").asText().equals("Tài khoản mới đăng ký");
        }
        assertThat(notified).isTrue();
    }

    /** Tồn kho hiện tại của 1 nguyên liệu (tìm theo tên). */
    private JsonNode ingredient(String token, String name) throws Exception {
        for (JsonNode i : read(auth(get("/api/ingredients"), token), 200)) {
            if (i.path("name").asText().equals(name)) {
                return i;
            }
        }
        throw new AssertionError("Không có nguyên liệu " + name);
    }

    /** Mở bill mang đi N ly món productId, trả id bill. */
    private long takeaway(String token, long productId, int qty) throws Exception {
        return read(auth(post("/api/orders"), token).content(
                "{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":" + productId + ",\"quantity\":" + qty + "}]}"), 201).path("id").asLong();
    }

    private void moveTo(String token, long orderId, String st) throws Exception {
        read(auth(patch("/api/orders/" + orderId + "/status"), token).content("{\"status\":\"" + st + "\"}"), 200);
    }

    @Test
    void inventoryDeductsByRecipeWhenReady() throws Exception {
        String manager = login("quanly", "quanly123");
        String staff = login("nhanvien", "nhanvien123");
        // Dữ liệu mẫu: 16 nguyên liệu; 1 ly Cà phê sữa đá (món #1) = 25 g cà phê bột + 30 ml sữa đặc
        assertThat(read(auth(get("/api/ingredients"), staff), 200).size()).isEqualTo(16);
        JsonNode recipe = read(auth(get("/api/products/1/recipe"), staff), 200);
        assertThat(recipe.path("lines").size()).isEqualTo(2);
        double coffee0 = ingredient(staff, "Cà phê bột").path("stock").asDouble();

        // Gọi 2 ly: chưa pha thì chưa trừ; bấm Xong (READY) -> trừ 2 x 25 g
        long id = takeaway(staff, 1, 2);
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(coffee0);
        moveTo(staff, id, "PREPARING");
        moveTo(staff, id, "READY");
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(coffee0 - 50);
        // Gọi thêm 1 ly -> pha xong lần nữa chỉ trừ món MỚI (không trừ lại 2 ly cũ)
        read(auth(post("/api/orders/" + id + "/items"), staff).content("{\"items\":[{\"productId\":1,\"quantity\":1}]}"), 200);
        moveTo(staff, id, "READY");
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(coffee0 - 75);
        JsonNode hist = read(auth(get("/api/ingredients/movements"), staff), 200);
        assertThat(hist.get(0).path("reason").asText()).isEqualTo("SALE");
        assertThat(hist.get(0).path("orderCode").asText()).startsWith("DH");

        // Nhập hàng / kiểm kho: quản lý được, nhân viên không
        long coffeeId = ingredient(staff, "Cà phê bột").path("id").asLong();
        read(auth(post("/api/ingredients/" + coffeeId + "/import"), staff).content("{\"quantity\":100}"), 403);
        JsonNode imported = read(auth(post("/api/ingredients/" + coffeeId + "/import"), manager).content("{\"quantity\":1000,\"note\":\"Nhập đại lý\"}"), 200);
        assertThat(imported.path("stock").asDouble()).isEqualTo(coffee0 - 75 + 1000);
        JsonNode counted = read(auth(post("/api/ingredients/" + coffeeId + "/adjust"), manager).content("{\"actualStock\":2500}"), 200);
        assertThat(counted.path("stock").asDouble()).isEqualTo(2500);
        // Sửa nguyên liệu (PUT) không đổi tồn kho; xóa nguyên liệu còn trong công thức -> 409
        read(auth(put("/api/ingredients/" + coffeeId), manager).content("{\"name\":\"Cà phê bột\",\"unit\":\"g\",\"stock\":1,\"minStock\":800}"), 200);
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(2500);
        read(auth(delete("/api/ingredients/" + coffeeId), manager), 409);
        // Nguyên liệu đã có lịch sử kho (đã nhập hàng) -> không xóa được, lịch sử còn nguyên; chưa có lịch sử thì xóa được
        long used = read(auth(post("/api/ingredients"), manager).content("{\"name\":\"Bột thử\",\"unit\":\"g\",\"minStock\":0}"), 201)
                .path("id").asLong();
        read(auth(post("/api/ingredients/" + used + "/import"), manager).content("{\"quantity\":100}"), 200);
        read(auth(delete("/api/ingredients/" + used), manager), 409);
        assertThat(read(auth(get("/api/ingredients/movements"), manager).param("ingredientId", String.valueOf(used)), 200).size()).isEqualTo(1);
        long unused = read(auth(post("/api/ingredients"), manager).content("{\"name\":\"Bột thử 2\",\"unit\":\"g\",\"minStock\":0}"), 201)
                .path("id").asLong();
        read(auth(delete("/api/ingredients/" + unused), manager), 204);

        // Xuống dưới ngưỡng -> quản lý nhận thông báo "Nguyên liệu sắp hết"
        JsonNode milk = ingredient(staff, "Sữa đặc");
        read(auth(put("/api/ingredients/" + milk.path("id").asLong()), manager).content(
                "{\"name\":\"Sữa đặc\",\"unit\":\"ml\",\"minStock\":" + (milk.path("stock").asDouble() - 10) + "}"), 200);
        long id2 = takeaway(staff, 1, 1);
        moveTo(staff, id2, "READY");
        assertThat(ingredient(staff, "Sữa đặc").path("low").asBoolean()).isTrue();
        boolean warned = false;
        for (JsonNode n : read(auth(get("/api/notifications"), manager), 200)) {
            warned |= n.path("title").asText().equals("Nguyên liệu sắp hết") && n.path("body").asText().contains("Sữa đặc");
        }
        assertThat(warned).isTrue();

        // Gợi ý nhập hàng: Sữa đặc đã dùng trong 7 ngày, đang sắp hết, nên nhập > 0
        JsonNode milkForecast = null;
        for (JsonNode fi : read(auth(get("/api/ingredients/forecast"), manager), 200).path("items")) {
            if (fi.path("name").asText().equals("Sữa đặc")) {
                milkForecast = fi;
            }
        }
        assertThat(milkForecast).isNotNull();
        assertThat(milkForecast.path("usedLast7Days").asDouble()).isGreaterThanOrEqualTo(120);
        assertThat(milkForecast.path("status").asText()).isEqualTo("LOW");
        assertThat(milkForecast.path("suggestImport").asDouble()).isGreaterThan(0);
        // Trợ lý AI (chế độ cơ bản) trả lời bằng đúng số liệu kho
        JsonNode chat = read(auth(post("/api/chat"), staff).content("{\"message\":\"Nguyên liệu nào sắp hết?\"}"), 200);
        assertThat(chat.path("reply").asText()).contains("Sữa đặc").contains("nên nhập");
        // "không" (bỏ dấu = "khong") chứa chữ "kho" nhưng KHÔNG phải câu hỏi về kho
        JsonNode tablesReply = read(auth(post("/api/chat"), staff).content("{\"message\":\"Còn bàn trống không?\"}"), 200);
        assertThat(tablesReply.path("reply").asText()).contains("bàn").doesNotContain("nhập hàng");

        // Công thức: sửa được, trùng nguyên liệu -> 400, nhân viên không sửa được
        long sugar = ingredient(staff, "Đường").path("id").asLong();
        read(auth(put("/api/products/2/recipe"), manager).content(
                "{\"lines\":[{\"ingredientId\":" + coffeeId + ",\"quantity\":20},{\"ingredientId\":" + coffeeId + ",\"quantity\":5}]}"), 400);
        read(auth(put("/api/products/2/recipe"), staff).content("{\"lines\":[]}"), 403);
        JsonNode newRecipe = read(auth(put("/api/products/2/recipe"), manager).content(
                "{\"lines\":[{\"ingredientId\":" + coffeeId + ",\"quantity\":22},{\"ingredientId\":" + sugar + ",\"quantity\":10}]}"), 200);
        assertThat(newRecipe.path("lines").size()).isEqualTo(2);
    }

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

        // Tắt SePay
        JsonNode off = read(auth(put("/api/settings/sepay"), owner).content("{\"clear\":true}"), 200);
        assertThat(off.path("apiTokenSet").asBoolean()).isFalse();
        assertThat(off.path("webhookKeySet").asBoolean()).isFalse();
        sePayBody = "{\"status\":200,\"transactions\":[]}";
    }

    /** Id tùy chọn có tên name trong danh sách GET /api/product-options. */
    private static long optionId(JsonNode list, String name) {
        for (JsonNode o : list) {
            if (o.path("name").asText().equals(name)) {
                return o.path("id").asLong();
            }
        }
        throw new AssertionError("Không có tùy chọn " + name);
    }

    @Test
    void toppingsArePricedCheckedAndDeducted() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        String manager = login("quanly", "quanly123");
        // Tùy chọn mẫu của Trà & Trà sữa (danh mục 2): Size M / L (chọn 1) + Topping; không lẫn tùy chọn của Cà phê
        JsonNode tea = read(auth(get("/api/product-options"), staff).param("categoryId", "2"), 200);
        long sizeM = optionId(tea, "Size M");
        long sizeL = optionId(tea, "Size L");
        long pearl = optionId(tea, "Trân châu đường đen");
        assertThat(tea.toString()).doesNotContain("Thêm shot cà phê");
        long shot = optionId(read(auth(get("/api/product-options"), staff).param("categoryId", "1"), 200), "Thêm shot cà phê");

        // 2 Trà sữa trân châu (35.000) + Size L (8.000) + trân châu (8.000) = 51.000 / ly -> 102.000; giá do máy chủ tính
        double pearl0 = ingredient(staff, "Trân châu đường đen").path("stock").asDouble();
        String item = "{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":7,\"quantity\":2,\"optionIds\":[%s]}]}";
        JsonNode o = read(auth(post("/api/orders"), staff).content(item.formatted(pearl + "," + sizeL)), 201);
        JsonNode line = o.path("items").get(0);
        assertThat(line.path("optionsText").asText()).isEqualTo("Size L, Trân châu đường đen");
        assertThat(line.path("optionsPrice").asLong()).isEqualTo(16000);
        assertThat(line.path("unitPrice").asLong()).isEqualTo(35000);
        assertThat(line.path("lineTotal").asLong()).isEqualTo(102000);
        assertThat(o.path("totalAmount").asLong()).isEqualTo(102000);

        // Nhóm "chọn 1" mà chọn 2 size -> 400; tùy chọn của Cà phê gắn vào Trà sữa -> 400; tùy chọn không tồn tại -> 400
        read(auth(post("/api/orders"), staff).content(item.formatted(sizeM + "," + sizeL)), 400);
        read(auth(post("/api/orders"), staff).content(item.formatted(String.valueOf(shot))), 400);
        read(auth(post("/api/orders"), staff).content(item.formatted("999999")), 400);

        // Quầy bấm Xong: trừ trân châu của công thức (50 g x 2) VÀ của topping (30 g x 2)
        moveTo(staff, o.path("id").asLong(), "READY");
        assertThat(ingredient(staff, "Trân châu đường đen").path("stock").asDouble()).isEqualTo(pearl0 - 100 - 60);

        // Nhân viên không sửa được tùy chọn; quản lý tắt "Đang bán" -> app thấy soldOut, gọi món kèm topping đó -> 409
        JsonNode p = read(auth(get("/api/product-options/" + pearl), staff), 200);
        String body = """
                {"groupName":"Topping","name":"Trân châu đường đen","price":8000,"singleChoice":false,"categoryId":%d,
                 "ingredientId":%d,"ingredientQty":30,"available":%s,"sortOrder":1}""";
        read(auth(put("/api/product-options/" + pearl), staff)
                .content(body.formatted(p.path("categoryId").asLong(), p.path("ingredientId").asLong(), "false")), 403);
        JsonNode off = read(auth(put("/api/product-options/" + pearl), manager)
                .content(body.formatted(p.path("categoryId").asLong(), p.path("ingredientId").asLong(), "false")), 200);
        assertThat(off.path("soldOut").asBoolean()).isTrue();
        read(auth(post("/api/orders"), staff).content(item.formatted(String.valueOf(pearl))), 409);
        read(auth(put("/api/product-options/" + pearl), manager)
                .content(body.formatted(p.path("categoryId").asLong(), p.path("ingredientId").asLong(), "true")), 200);

        // Kho không đủ 1 phần -> tự hiện "hết" dù đang bán; thiếu lượng nguyên liệu -> 400; trùng tên trong nhóm -> 409
        long jelly = read(auth(post("/api/ingredients"), manager).content("{\"name\":\"Thạch thử\",\"unit\":\"g\",\"stock\":10,\"minStock\":0}"), 201)
                .path("id").asLong();
        String newOpt = "{\"groupName\":\"Topping\",\"name\":\"Thạch thử\",\"price\":5000,\"categoryId\":2,\"ingredientId\":" + jelly
                + "%s,\"available\":true}";
        read(auth(post("/api/product-options"), manager).content(newOpt.formatted("")), 400);
        JsonNode jellyOpt = read(auth(post("/api/product-options"), manager).content(newOpt.formatted(",\"ingredientQty\":30")), 201);
        assertThat(jellyOpt.path("soldOut").asBoolean()).isTrue();
        read(auth(post("/api/product-options"), manager).content(newOpt.formatted(",\"ingredientQty\":30")), 409);
        // Nguyên liệu đang được tùy chọn trừ kho -> không xóa được; tùy chọn chưa vào đơn nào thì xóa được
        read(auth(delete("/api/ingredients/" + jelly), manager), 409);
        read(auth(delete("/api/product-options/" + jellyOpt.path("id").asLong()), manager), 204);
        read(auth(delete("/api/ingredients/" + jelly), manager), 204);
        // Tùy chọn đã có trong đơn -> không xóa (giữ đúng bill cũ), chỉ tắt "Đang bán"
        read(auth(delete("/api/product-options/" + sizeL), manager), 409);

        // Trợ lý AI (chế độ cơ bản) trả lời về topping
        JsonNode chat = read(auth(post("/api/chat"), staff).content("{\"message\":\"Có topping gì?\"}"), 200);
        assertThat(chat.path("reply").asText()).contains("Trân châu đường đen").contains("Size L");
    }

    @Test
    void swaggerListsAll71Apis() throws Exception {
        JsonNode doc = read(get("/v3/api-docs"), 200);
        int ops = 0;
        for (JsonNode path : doc.path("paths")) {
            ops += path.size();
        }
        assertThat(ops).isEqualTo(71);   // 62 + 5 API tùy chọn món (size, topping) + 4 API SePay
        assertThat(doc.path("tags").size()).isEqualTo(13);
        JsonNode list = doc.path("paths").path("/api/products").path("get");
        assertThat(list.path("summary").asText()).isEqualTo("Lấy danh sách món");
        assertThat(list.path("parameters").size()).isEqualTo(3);
        assertThat(doc.path("paths").path("/api/tables/{id}").path("delete").path("summary").asText()).isEqualTo("Xóa bàn (OWNER, MANAGER)");
    }
}
