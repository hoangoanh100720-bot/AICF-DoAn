package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.service.ai.AiTool;
import vn.aicf.mobile.service.ai.AiToolRegistry;

import java.time.LocalDate;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * KIỂM THỬ KHỐI 8 - CHAT AI & BÁO CÁO (TV5): chế độ cơ bản trả lời bằng số liệu thật, ẩn số liệu với người không có quyền,
 * báo cáo vận hành (ca & két, chấm công, đơn chờ duyệt) và 3 công cụ AI mới.
 */
class AiReportApiTest extends ApiTestBase {

    @Autowired
    AiToolRegistry tools;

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
    void operationsReportForManagersOnly() throws Exception {
        // Báo cáo vận hành: cần quyền STATS_VIEW
        read(auth(get("/api/stats/operations"), staff()), 403);
        JsonNode ops = read(auth(get("/api/stats/operations"), manager()), 200);
        assertThat(ops.path("date").asText()).isEqualTo(LocalDate.now().toString());
        assertThat(ops.has("currentShift")).isTrue();
        assertThat(ops.has("pendingRequests")).isTrue();

        // Chế độ cơ bản: quản lý hỏi két / chấm công -> trả lời bằng số liệu; thu ngân hỏi -> từ chối bằng lời
        JsonNode r = read(auth(post("/api/chat"), manager()).content("{\"message\":\"Két ca này đang có bao nhiêu?\"}"), 200);
        assertThat(r.path("reply").asText()).contains("Chấm công").contains("chờ duyệt");
        JsonNode s = read(auth(post("/api/chat"), staff()).content("{\"message\":\"Hôm nay ai đi trễ?\"}"), 200);
        assertThat(s.path("reply").asText()).contains("chỉ chủ quán");
        // "Đơn nào đang chờ duyệt" không bị hiểu nhầm thành hỏi bill đang chờ pha
        JsonNode p = read(auth(post("/api/chat"), manager()).content("{\"message\":\"Đơn nào đang chờ duyệt?\"}"), 200);
        assertThat(p.path("reply").asText()).contains("chờ duyệt").doesNotContain("bill mở");
    }

    @Test
    void newAiToolsNeedStatsPermission() {
        AuthUser boss = new AuthUser(1L, "quanly", "Quản lý", Role.MANAGER, EnumSet.of(Perm.STATS_VIEW, Perm.AI_CHAT));
        AuthUser cashier = new AuthUser(2L, "nhanvien", "Thu ngân", Role.CASHIER, EnumSet.of(Perm.ORDER, Perm.AI_CHAT));
        assertThat(tools.availableFor(boss).stream().map(AiTool::name))
                .contains("get_shift_status", "get_attendance_today", "get_pending_requests");
        assertThat(tools.availableFor(cashier).stream().map(AiTool::name))
                .doesNotContain("get_shift_status", "get_attendance_today", "get_pending_requests", "get_sales_summary");
        assertThat(tools.call("get_attendance_today", null, boss)).isNotNull();
        assertThat(tools.call("get_shift_status", null, boss).toString()).contains("currentShift");
        // AI cố gọi công cụ không được cấp -> bị chặn lần nữa ở AiToolRegistry.call
        assertThatThrownBy(() -> tools.call("get_pending_requests", null, cashier)).isInstanceOf(ApiException.class);
    }
}
