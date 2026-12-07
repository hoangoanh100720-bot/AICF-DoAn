package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * KIỂM THỬ KHỐI 7 - HỆ THỐNG, CÀI ĐẶT, SWAGGER (TV4): đọc giờ mở cửa, trang tài liệu API liệt kê đủ API.
 */
class SystemApiTest extends ApiTestBase {

    @Test
    void shopOpeningHoursParser() {
        java.time.LocalTime noon = java.time.LocalTime.NOON;
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("7:00 - 22:00 hằng ngày", noon)).isTrue();
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("6h - 11h30", noon)).isFalse();
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("18:00 - 2:00", java.time.LocalTime.of(1, 0))).isTrue();
        assertThat(vn.aicf.mobile.service.SettingsService.openNow("Liên hệ", noon)).isNull();
    }

    @Test
    void swaggerListsAllApis() throws Exception {
        JsonNode doc = read(get("/v3/api-docs"), 200);
        int ops = 0;
        for (JsonNode path : doc.path("paths")) {
            ops += path.size();
        }
        assertThat(ops).isEqualTo(96);   // 70 (đã bỏ webhook SePay) + 3 phân quyền + 6 ca & két + 7 chấm công + 9 nhân sự + 1 báo cáo vận hành
        assertThat(doc.path("tags").size()).isEqualTo(17);   // + 14. Phân quyền, 15. Ca làm & két, 16. Chấm công, 17. Nhân sự
        JsonNode list = doc.path("paths").path("/api/products").path("get");
        assertThat(list.path("summary").asText()).isEqualTo("Lấy danh sách món");
        assertThat(list.path("parameters").size()).isEqualTo(3);
        assertThat(doc.path("paths").path("/api/tables/{id}").path("delete").path("summary").asText()).isEqualTo("Xóa bàn (cần quyền quản lý)");
    }
}
