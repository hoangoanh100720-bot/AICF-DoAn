package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * KIỂM THỬ KHỐI 1 - ĐĂNG NHẬP & TÀI KHOẢN (TV1): đăng nhập JWT, chặn theo quyền, quản lý tài khoản, đăng ký / đăng nhập Firebase.
 */
class AuthUserApiTest extends ApiTestBase {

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
    void userManagementRules() throws Exception {
        String owner = login("chu", "chu123");
        String manager = login("quanly", "quanly123");
        // Quản lý tạo được nhân viên (thu ngân, pha chế...), không tạo được quản lý
        JsonNode lan = read(auth(post("/api/users"), manager).content("""
                {"username":"lan","password":"lan123","fullName":"Nguyễn Thị Lan","role":"CASHIER"}
                """), 201);
        read(auth(post("/api/users"), manager).content("""
                {"username":"hung","password":"hung123","fullName":"Hùng","role":"MANAGER"}
                """), 403);
        read(auth(post("/api/users"), owner).content("""
                {"username":"lan","password":"lan123","fullName":"Trùng tên","role":"BARISTA"}
                """), 409);
        // Nhân viên mới đăng nhập được; bị khóa thì không
        login("lan", "lan123");
        long lanId = lan.path("id").asLong();
        read(auth(put("/api/users/" + lanId), manager).content("{\"fullName\":\"Nguyễn Thị Lan\",\"role\":\"WAITER\",\"active\":false}"), 200);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"lan\",\"password\":\"lan123\"}")).andExpect(status().isForbidden());
        // Chủ quán không tự khóa / tự hạ quyền mình được
        long ownerId = read(auth(get("/api/users/me"), owner), 200).path("id").asLong();
        read(auth(put("/api/users/" + ownerId), owner).content("{\"fullName\":\"Chủ quán\",\"role\":\"CASHIER\",\"active\":true}"), 400);
    }

    @Test
    void registerAndLoginWithFirebase() throws Exception {
        // 1. ĐĂNG KÝ: tạo tài khoản Thu ngân, tên đăng nhập sinh từ email, trả luôn JWT
        firebaseToken("tok-an", "uid-an", "An.Nguyen@Gmail.com");
        JsonNode reg = read(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"tok-an\",\"fullName\":\"Nguyễn Văn An\",\"phone\":\"0901234567\"}"), 201);
        assertThat(reg.path("token").asText()).isNotBlank();
        assertThat(reg.path("user").path("role").asText()).isEqualTo("CASHIER");   // tự đăng ký = Thu ngân
        assertThat(reg.path("user").path("permissions").toString()).contains("PAYMENT").doesNotContain("STATS_VIEW");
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
}
