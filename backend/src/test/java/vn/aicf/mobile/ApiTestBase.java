package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.auth.FirebaseToken;
import com.sun.net.httpserver.HttpServer;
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

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * LỚP CHA CỦA MỌI BÀI KIỂM THỬ TÍCH HỢP REST API - mỗi khối (Lego) có 1 file test riêng kế thừa lớp này:
 * <pre>
 *   AuthUserApiTest        Khối 1  Đăng nhập & tài khoản          TV1
 *   PermissionApiTest      Khối 2  Phân quyền 6 vai trò           TV1
 *   MenuTableApiTest       Khối 3  Thực đơn, bàn, size / topping  TV2
 *   ShiftApiTest           Khối 9  Ca làm & két                   TV2
 *   OrderApiTest           Khối 4  Gọi món & pha chế              TV3
 *   PaymentApiTest         Khối 5  Thanh toán VietQR / SePay      TV3
 *   InventoryApiTest       Khối 6  Kho & công thức                TV5
 *   SystemApiTest          Khối 7  Thông báo, cài đặt, Swagger    TV4
 *   AttendanceHrApiTest    Khối 10 Chấm công & nhân sự            TV4
 *   AiReportApiTest        Khối 8  Chat AI & báo cáo              TV5
 * </pre>
 * Chạy trên CSDL SQLite thật (file tạm, xóa sau khi chạy): khởi động cả ứng dụng Spring, gọi API qua MockMvc
 * (giả lập HTTP, không mở cổng mạng). Các lớp con có CÙNG cấu hình nên Spring khởi động ứng dụng 1 LẦN rồi dùng chung
 * (context caching) - các bài test dùng chung 1 CSDL, nên mỗi bài tự tạo dữ liệu riêng (bàn khác nhau, đơn mới...).
 * Firebase được GIẢ LẬP (@MockitoBean FirebaseService): test không gọi mạng tới Google.
 * Chạy:  mvnw test
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiTestBase {

    private static Path dataDir;

    @Autowired
    MockMvc mvc;

    /** Firebase giả: mặc định isEnabled() = false (như máy chưa cấu hình), verifyIdToken do từng test quy định. */
    @MockitoBean
    FirebaseService firebase;

    @Autowired
    ObjectMapper json;

    /** Dữ liệu "SePay giả" trả về (đổi trong bài kiểm thử SePay). */
    static volatile String sePayBody = "{\"status\":200,\"transactions\":[]}";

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
        fake.createContext("/userapi/transactions/list", ex -> fakeReply(ex, sePayBody));
        // API v2: 1 tài khoản BIDV chỉ nhận qua tài khoản ảo (va_only) + 1 tài khoản ảo của nó
        fake.createContext("/v2/bank-accounts", ex -> fakeReply(ex, ex.getRequestURI().getPath().endsWith("/va")
                ? "{\"status\":\"success\",\"data\":[{\"id\":\"va-1\",\"va\":\"96247000001\",\"sub_holder_name\":\"NGUYEN VAN AN\",\"active\":\"1\"}]}"
                : "{\"status\":\"success\",\"data\":[{\"id\":\"ba-1\",\"account_holder_name\":\"NGUYEN VAN AN\",\"account_number\":\"8800001111\","
                + "\"active\":\"1\",\"bank_short_name\":\"BIDV\",\"bank_bin\":\"970418\",\"va_only\":true}]}"));
        fake.start();
        String base = "http://127.0.0.1:" + fake.getAddress().getPort();
        r.add("app.sepay.api-url", () -> base + "/userapi/transactions/list");
        r.add("app.sepay.v2-url", () -> base + "/v2");
    }

    /** SePay giả trả lời: chỉ nhận API Token "tok-ok". */
    private static void fakeReply(com.sun.net.httpserver.HttpExchange ex, String body) throws java.io.IOException {
        boolean ok = "Bearer tok-ok".equals(ex.getRequestHeaders().getFirst("Authorization"));
        byte[] out = (ok ? body : "{\"status\":401,\"error\":\"unauthorized\"}").getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(ok ? 200 : 401, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    // ============================== Tài khoản mẫu (DataSeeder) ==============================

    String owner() throws Exception {
        return login("chu", "chu123");          // ADMIN - chủ quán
    }

    String manager() throws Exception {
        return login("quanly", "quanly123");    // MANAGER - quản lý
    }

    String staff() throws Exception {
        return login("nhanvien", "nhanvien123"); // CASHIER - thu ngân (vai trò STAFF cũ)
    }

    String barista() throws Exception {
        return login("phache", "phache123");    // BARISTA - pha chế
    }

    String waiter() throws Exception {
        return login("phucvu", "phucvu123");    // WAITER - phục vụ
    }

    String delivery() throws Exception {
        return login("giaohang", "giaohang123"); // DELIVERY - giao hàng
    }

    // ============================== Tiện ích gọi API ==============================

    String login(String user, String pass) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("token").asText();
    }

    static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    /** Gọi API, kiểm tra mã trả về, trả JSON (null nếu không có nội dung). */
    JsonNode read(MockHttpServletRequestBuilder b, int expectedStatus) throws Exception {
        String body = mvc.perform(b).andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
        return body.isEmpty() ? null : json.readTree(body);
    }

    /** Mở bill mang đi N ly món productId, trả id bill. */
    long takeaway(String token, long productId, int qty) throws Exception {
        return read(auth(post("/api/orders"), token).content(
                "{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":" + productId + ",\"quantity\":" + qty + "}]}"), 201).path("id").asLong();
    }

    void moveTo(String token, long orderId, String st) throws Exception {
        read(auth(patch("/api/orders/" + orderId + "/status"), token).content("{\"status\":\"" + st + "\"}"), 200);
    }

    /** Ca đang mở (GET /api/shifts/current: 200 có ca / 204 chưa mở ca), null = chưa mở ca. */
    JsonNode currentShift(String token) throws Exception {
        var res = mvc.perform(auth(get("/api/shifts/current"), token)).andReturn().getResponse();
        assertThat(res.getStatus()).isIn(200, 204);
        String body = res.getContentAsString(StandardCharsets.UTF_8);
        return body.isEmpty() ? null : json.readTree(body);
    }

    /**
     * Thu tiền mặt cần đang có ca mở (khối Ca & két). Bài test nào thu tiền mặt gọi hàm này trước:
     * chưa có ca thì chủ quán mở 1 ca với 0 đ đầu ca.
     */
    void ensureShiftOpen() throws Exception {
        String owner = owner();
        if (currentShift(owner) == null) {
            read(auth(post("/api/shifts/open"), owner).content("{\"openingCash\":0}"), 201);
        }
    }

    /** Đóng ca đang mở (nếu có) để bài test Ca & két bắt đầu từ trạng thái "chưa mở ca". */
    void closeShiftIfOpen() throws Exception {
        String owner = owner();
        JsonNode cur = currentShift(owner);
        if (cur != null) {
            read(auth(post("/api/shifts/current/close"), owner)
                    .content("{\"countedCash\":" + cur.path("expectedCash").asLong() + "}"), 200);
        }
    }

    /** Giả lập: Firebase xác nhận ID token này thuộc tài khoản Firebase (uid, email). */
    void firebaseToken(String idToken, String uid, String email) {
        FirebaseToken t = mock(FirebaseToken.class);
        when(t.getUid()).thenReturn(uid);
        when(t.getEmail()).thenReturn(email);
        when(firebase.verifyIdToken(idToken)).thenReturn(t);
    }

    /** Có thông báo nào có tiêu đề bắt đầu bằng title (và nội dung chứa bodyPart) trong hộp thư của token không. */
    boolean hasNotification(String token, String title, String bodyPart) throws Exception {
        for (JsonNode n : read(auth(get("/api/notifications"), token), 200)) {
            if (n.path("title").asText().startsWith(title) && n.path("body").asText().contains(bodyPart)) {
                return true;
            }
        }
        return false;
    }

    /** Tồn kho hiện tại của 1 nguyên liệu (tìm theo tên). */
    JsonNode ingredient(String token, String name) throws Exception {
        for (JsonNode i : read(auth(get("/api/ingredients"), token), 200)) {
            if (i.path("name").asText().equals(name)) {
                return i;
            }
        }
        throw new AssertionError("Không có nguyên liệu " + name);
    }
}
