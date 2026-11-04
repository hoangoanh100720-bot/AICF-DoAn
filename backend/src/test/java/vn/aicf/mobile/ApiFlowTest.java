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
    }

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

        // Đơn chưa pha: nhân viên hủy được; đơn đang pha: chỉ quản lý hủy được
        long a = read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":6,\"quantity\":1}]}"), 201).path("id").asLong();
        read(auth(patch("/api/orders/" + a + "/status"), staff).content("{\"status\":\"CANCELLED\",\"cancelReason\":\"Khách đổi ý\"}"), 200);
        long b = read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":6,\"quantity\":1}]}"), 201).path("id").asLong();
        read(auth(patch("/api/orders/" + b + "/status"), staff).content("{\"status\":\"PREPARING\"}"), 200);
        JsonNode c = read(auth(patch("/api/orders/" + b + "/status"), login("quanly", "quanly123")).content("{\"status\":\"CANCELLED\"}"), 200);
        assertThat(c.path("cancelReason").asText()).contains("Quản lý ca");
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
    void swaggerListsAll62Apis() throws Exception {
        JsonNode doc = read(get("/v3/api-docs"), 200);
        int ops = 0;
        for (JsonNode path : doc.path("paths")) {
            ops += path.size();
        }
        assertThat(ops).isEqualTo(62);
        assertThat(doc.path("tags").size()).isEqualTo(11);
        JsonNode list = doc.path("paths").path("/api/products").path("get");
        assertThat(list.path("summary").asText()).isEqualTo("Lấy danh sách món");
        assertThat(list.path("parameters").size()).isEqualTo(3);
        assertThat(doc.path("paths").path("/api/tables/{id}").path("delete").path("summary").asText()).isEqualTo("Xóa bàn (OWNER, MANAGER)");
    }
}
