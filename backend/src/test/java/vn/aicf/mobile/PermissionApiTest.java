package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * KIỂM THỬ KHỐI 2 - PHÂN QUYỀN 6 VAI TRÒ (TV1): quyền mặc định, tick / bỏ tick có hiệu lực ngay, chủ quán luôn đủ quyền.
 */
class PermissionApiTest extends ApiTestBase {

    @Test
    void defaultPermissionsOfSixRoles() throws Exception {
        // Đăng nhập trả kèm danh sách quyền để app ẩn / hiện màn hình
        JsonNode me = read(auth(get("/api/users/me"), barista()), 200);
        assertThat(me.path("role").asText()).isEqualTo("BARISTA");
        assertThat(me.path("roleLabel").asText()).isEqualTo("Pha chế");
        assertThat(me.path("permissions").toString()).contains("KITCHEN").doesNotContain("PAYMENT");
        assertThat(read(auth(get("/api/users/me"), owner()), 200).path("permissions").size()).isEqualTo(14);   // chủ quán: tất cả

        // Pha chế không thu tiền được; phục vụ không bấm Xong ở quầy được; giao hàng không thu tiền được
        long id = takeaway(waiter(), 2, 1);                    // phục vụ được gọi món (quyền ORDER)
        read(auth(post("/api/orders/" + id + "/pay"), barista()).content("{\"paymentMethod\":\"BANK_TRANSFER\"}"), 403);
        read(auth(patch("/api/orders/" + id + "/status"), waiter()).content("{\"status\":\"PREPARING\"}"), 403);
        read(auth(post("/api/orders/" + id + "/pay"), delivery()).content("{\"paymentMethod\":\"BANK_TRANSFER\"}"), 403);
        moveTo(barista(), id, "PREPARING");                    // pha chế bấm Bắt đầu được (quyền KITCHEN)
        read(auth(post("/api/orders/" + id + "/pay"), waiter()).content("{\"paymentMethod\":\"BANK_TRANSFER\"}"), 200);

        // Bảng phân quyền: chỉ chủ quán xem / sửa
        read(auth(get("/api/permissions"), manager()), 403);
        JsonNode m = read(auth(get("/api/permissions"), owner()), 200);
        assertThat(m.path("perms").size()).isEqualTo(14);
        assertThat(m.path("roles").size()).isEqualTo(6);
        assertThat(m.path("roles").get(0).path("role").asText()).isEqualTo("ADMIN");
        assertThat(m.path("roles").get(0).path("editable").asBoolean()).isFalse();
    }

    @Test
    void tickingPermissionTakesEffectImmediately() throws Exception {
        String owner = owner();
        String waiter = waiter();
        String manager = manager();
        try {
            // Cho phục vụ thêm quyền Pha chế -> cùng token cũ, request tiếp theo bấm Bắt đầu được ngay
            long id = takeaway(waiter, 3, 1);
            read(auth(patch("/api/orders/" + id + "/status"), waiter).content("{\"status\":\"PREPARING\"}"), 403);
            JsonNode w = read(auth(put("/api/permissions/WAITER"), owner)
                    .content("{\"perms\":[\"ORDER\",\"PAYMENT\",\"KITCHEN\",\"ATTENDANCE\",\"AI_CHAT\"]}"), 200);
            assertThat(w.path("perms").toString()).contains("KITCHEN");
            moveTo(waiter, id, "PREPARING");
            assertThat(read(auth(get("/api/users/me"), waiter), 200).path("permissions").toString()).contains("KITCHEN");

            // Bỏ quyền xem thống kê của quản lý -> 403 ngay; AI cũng không trả lời doanh thu nữa
            read(auth(get("/api/stats/dashboard"), manager), 200);
            read(auth(put("/api/permissions/MANAGER"), owner).content("{\"perms\":[\"ORDER\",\"USER_MANAGE\",\"AI_CHAT\"]}"), 200);
            read(auth(get("/api/stats/dashboard"), manager), 403);
            JsonNode chat = read(auth(post("/api/chat"), manager).content("{\"message\":\"Doanh thu hôm nay?\"}"), 200);
            assertThat(chat.path("reply").asText()).contains("chỉ chủ quán");

            // Bỏ quyền Trợ lý AI của giao hàng -> gọi /api/chat bị chặn 403 (không chỉ ẩn màn hình trên app)
            String delivery = delivery();
            read(auth(get("/api/chat/status"), delivery), 200);
            read(auth(put("/api/permissions/DELIVERY"), owner).content("{\"perms\":[\"ORDER\",\"ATTENDANCE\"]}"), 200);
            read(auth(post("/api/chat"), delivery).content("{\"message\":\"Còn bàn trống không?\"}"), 403);

            // Chủ quán không sửa được quyền của chính vai trò chủ quán; quyền không tồn tại -> 400
            read(auth(put("/api/permissions/ADMIN"), owner).content("{\"perms\":[]}"), 400);
            read(auth(put("/api/permissions/WAITER"), owner).content("{\"perms\":[\"BAY_LUNG_TUNG\"]}"), 400);
            read(auth(put("/api/permissions/WAITER"), manager).content("{\"perms\":[]}"), 403);
        } finally {
            // Khôi phục mặc định để các bài test khác không bị ảnh hưởng
            JsonNode reset = read(auth(post("/api/permissions/reset"), owner), 200);
            assertThat(reset.path("roles").size()).isEqualTo(6);
        }
        read(auth(get("/api/stats/dashboard"), manager), 200);
        assertThat(read(auth(get("/api/users/me"), waiter), 200).path("permissions").toString()).doesNotContain("KITCHEN");
    }

    @Test
    void managerOnlyManagesStaffRoles() throws Exception {
        String manager = manager();
        // Quản lý tạo được 4 vai trò nhân viên, không tạo được quản lý / chủ quán
        read(auth(post("/api/users"), manager).content("""
                {"username":"ship2","password":"ship123","fullName":"Shipper 2","role":"DELIVERY"}
                """), 201);
        read(auth(post("/api/users"), manager).content("""
                {"username":"admin2","password":"admin123","fullName":"Chủ 2","role":"ADMIN"}
                """), 403);
        // Vai trò cũ (trước V4) không còn hợp lệ -> 400
        read(auth(post("/api/users"), owner()).content("""
                {"username":"cu1","password":"cu1234","fullName":"Vai trò cũ","role":"STAFF"}
                """), 400);
    }
}
