package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * KIỂM THỬ KHỐI 10 - CHẤM CÔNG & NHÂN SỰ (TV4): vào ca / nghỉ / ra ca, đi trễ so với lịch ca, xếp lịch, chép tuần,
 * đơn xin nghỉ / tạm ứng, duyệt đơn, bảng công + lương tháng trừ tạm ứng.
 */
class AttendanceHrApiTest extends ApiTestBase {

    /** Id người dùng của token. */
    private long idOf(String token) throws Exception {
        return read(auth(get("/api/users/me"), token), 200).path("id").asLong();
    }

    @Test
    void checkInBreakCheckOut() throws Exception {
        String barista = barista();
        assertThat(read(auth(get("/api/attendance/today"), barista), 200).path("state").asText()).isEqualTo("NOT_IN");
        read(auth(post("/api/attendance/check-out"), barista), 409);   // chưa vào ca
        read(auth(post("/api/attendance/break"), barista), 409);

        JsonNode in = read(auth(post("/api/attendance/check-in"), barista), 200);
        assertThat(in.path("state").asText()).isEqualTo("WORKING");
        assertThat(in.path("record").path("fullName").asText()).isEqualTo("Nhân viên pha chế");
        read(auth(post("/api/attendance/check-in"), barista), 409);    // 1 lần / ngày

        assertThat(read(auth(post("/api/attendance/break"), barista), 200).path("state").asText()).isEqualTo("ON_BREAK");
        assertThat(read(auth(post("/api/attendance/break"), barista), 200).path("state").asText()).isEqualTo("WORKING");
        JsonNode out = read(auth(post("/api/attendance/check-out"), barista), 200);
        assertThat(out.path("state").asText()).isEqualTo("DONE");
        assertThat(out.path("record").path("workedMinutes").asInt()).isGreaterThanOrEqualTo(0);
        read(auth(post("/api/attendance/check-out"), barista), 409);   // đã ra ca

        // Chủ quán / quản lý thấy trên báo cáo vận hành
        JsonNode ops = read(auth(get("/api/stats/operations"), manager()), 200);
        assertThat(ops.path("checkedIn").asInt()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void lateAgainstScheduleAndScheduleRules() throws Exception {
        String manager = manager();
        String waiter = waiter();
        long waiterId = idOf(waiter);
        String today = LocalDate.now().toString();

        // Chỉ quản lý xếp lịch; giờ bắt đầu phải trước giờ kết thúc
        read(auth(put("/api/hr/schedule"), waiter).content(
                "{\"userId\":" + waiterId + ",\"workDate\":\"" + today + "\",\"startTime\":\"00:00\",\"endTime\":\"23:59\"}"), 403);
        read(auth(put("/api/hr/schedule"), manager).content(
                "{\"userId\":" + waiterId + ",\"workDate\":\"" + today + "\",\"startTime\":\"13:00\",\"endTime\":\"07:00\"}"), 400);
        // Ca 00:00 - 23:59 hôm nay -> vào ca lúc này là trễ (trừ khi test chạy trong 5 phút đầu ngày)
        JsonNode s = read(auth(put("/api/hr/schedule"), manager).content(
                "{\"userId\":" + waiterId + ",\"workDate\":\"" + today + "\",\"startTime\":\"00:00\",\"endTime\":\"23:59\",\"note\":\"Ca test\"}"), 200);
        assertThat(s.path("roleLabel").asText()).isEqualTo("Phục vụ");
        // Xếp lại cùng người cùng ngày = sửa ca cũ, không thêm dòng mới
        long sid = read(auth(put("/api/hr/schedule"), manager).content(
                "{\"userId\":" + waiterId + ",\"workDate\":\"" + today + "\",\"startTime\":\"00:00\",\"endTime\":\"23:59\",\"note\":\"Ca cả ngày\"}"), 200)
                .path("id").asLong();
        assertThat(sid).isEqualTo(s.path("id").asLong());

        JsonNode in = read(auth(post("/api/attendance/check-in"), waiter), 200);
        assertThat(in.path("schedule").path("note").asText()).isEqualTo("Ca cả ngày");
        if (LocalTime.now().isAfter(LocalTime.of(0, 10)) && LocalTime.now().isBefore(LocalTime.of(23, 50))) {
            assertThat(in.path("record").path("lateMinutes").asInt()).isGreaterThan(5);
            JsonNode out = read(auth(post("/api/attendance/check-out"), waiter), 200);
            assertThat(out.path("record").path("earlyMinutes").asInt()).isGreaterThan(5);   // về trước 23:59
        }

        // Mọi người xem được lịch; chép tuần: lần 1 chép, lần 2 bỏ qua vì tuần sau đã có
        JsonNode week = read(auth(get("/api/hr/schedule"), staff()), 200);
        assertThat(week.toString()).contains("Ca cả ngày");
        JsonNode c1 = read(auth(post("/api/hr/schedule/copy-week"), manager).content("{\"fromDate\":\"" + today + "\"}"), 200);
        assertThat(c1.path("copied").asInt()).isGreaterThanOrEqualTo(1);
        JsonNode c2 = read(auth(post("/api/hr/schedule/copy-week"), manager).content("{\"fromDate\":\"" + today + "\"}"), 200);
        assertThat(c2.path("copied").asInt()).isZero();
        assertThat(c2.path("skipped").asInt()).isGreaterThanOrEqualTo(1);
        read(auth(get("/api/hr/schedule").param("from", today).param("to", LocalDate.now().plusDays(40).toString()), manager), 400);
        read(auth(delete("/api/hr/schedule/" + sid), manager), 204);
        read(auth(delete("/api/hr/schedule/" + sid), manager), 404);
    }

    @Test
    void leaveAndAdvanceRequestsAffectScheduleAndSalary() throws Exception {
        String barista = barista();
        String manager = manager();
        long baristaId = idOf(barista);
        String tomorrow = LocalDate.now().plusDays(1).toString();

        // Gửi đơn: thiếu ngày / ngày đã qua / tạm ứng không có tiền -> 400
        read(auth(post("/api/hr/requests"), barista).content("{\"type\":\"LEAVE\",\"reason\":\"Ốm\"}"), 400);
        read(auth(post("/api/hr/requests"), barista).content(
                "{\"type\":\"LEAVE\",\"fromDate\":\"2020-01-01\",\"toDate\":\"2020-01-02\",\"reason\":\"Ốm\"}"), 400);
        read(auth(post("/api/hr/requests"), barista).content("{\"type\":\"ADVANCE\",\"reason\":\"Đóng học\"}"), 400);

        // Đơn nghỉ ngày mai: quản lý nhận thông báo; tự rút được khi chưa duyệt, rút lần 2 -> 409
        long r1 = read(auth(post("/api/hr/requests"), barista).content(
                "{\"type\":\"LEAVE\",\"fromDate\":\"" + tomorrow + "\",\"toDate\":\"" + tomorrow + "\",\"reason\":\"Về quê\"}"), 201)
                .path("id").asLong();
        assertThat(hasNotification(manager, "Đơn mới cần duyệt", "Về quê")).isTrue();
        assertThat(read(auth(post("/api/hr/requests/" + r1 + "/cancel"), barista), 200).path("status").asText()).isEqualTo("CANCELLED");
        read(auth(post("/api/hr/requests/" + r1 + "/cancel"), barista), 409);

        // Đơn nghỉ được DUYỆT -> ca ngày mai của người đó bị bỏ khỏi lịch
        read(auth(put("/api/hr/schedule"), manager).content(
                "{\"userId\":" + baristaId + ",\"workDate\":\"" + tomorrow + "\",\"startTime\":\"07:00\",\"endTime\":\"12:00\"}"), 200);
        long r2 = read(auth(post("/api/hr/requests"), barista).content(
                "{\"type\":\"LEAVE\",\"fromDate\":\"" + tomorrow + "\",\"toDate\":\"" + tomorrow + "\",\"reason\":\"Đi khám\"}"), 201)
                .path("id").asLong();
        read(auth(get("/api/hr/requests"), barista), 403);                 // hộp duyệt chỉ cho HR_MANAGE
        assertThat(read(auth(get("/api/hr/requests"), manager), 200).toString()).contains("Đi khám");
        JsonNode ok = read(auth(post("/api/hr/requests/" + r2 + "/decide"), manager).content("{\"approve\":true,\"note\":\"Ok em\"}"), 200);
        assertThat(ok.path("status").asText()).isEqualTo("APPROVED");
        assertThat(ok.path("decidedByName").asText()).isEqualTo("Quản lý ca");
        read(auth(post("/api/hr/requests/" + r2 + "/decide"), manager).content("{\"approve\":false}"), 409);
        assertThat(read(auth(get("/api/hr/schedule").param("from", tomorrow).param("to", tomorrow), manager), 200).toString())
                .doesNotContain("Nhân viên pha chế");
        assertThat(hasNotification(barista, "Đơn xin nghỉ đã được duyệt", "Ok em")).isTrue();

        // Tạm ứng 200.000 được duyệt -> trừ vào thực lĩnh tháng này
        long r3 = read(auth(post("/api/hr/requests"), barista).content(
                "{\"type\":\"ADVANCE\",\"amount\":200000,\"reason\":\"Đóng học phí\"}"), 201).path("id").asLong();
        read(auth(post("/api/hr/requests/" + r3 + "/decide"), manager).content("{\"approve\":true}"), 200);
        assertThat(read(auth(get("/api/hr/requests/mine"), barista), 200).size()).isEqualTo(3);

        // Không tự duyệt đơn của chính mình
        long own = read(auth(post("/api/hr/requests"), manager).content(
                "{\"type\":\"ADVANCE\",\"amount\":100000,\"reason\":\"Tạm ứng\"}"), 201).path("id").asLong();
        read(auth(post("/api/hr/requests/" + own + "/decide"), manager).content("{\"approve\":true}"), 403);
        read(auth(post("/api/hr/requests/" + own + "/decide"), owner()).content("{\"approve\":false,\"note\":\"Tháng sau\"}"), 200);

        // Bảng công: nhân viên chỉ thấy dòng của mình; quản lý thấy cả quán + tạm ứng đã trừ
        JsonNode mine = read(auth(get("/api/attendance/month"), barista), 200);
        assertThat(mine.path("month").asText()).isEqualTo(YearMonth.now().toString());
        assertThat(mine.path("rows").size()).isEqualTo(1);
        JsonNode all = read(auth(get("/api/attendance/month").param("userId", String.valueOf(baristaId)), manager), 200);
        assertThat(all.path("rows").size()).isGreaterThanOrEqualTo(5);
        for (JsonNode row : all.path("rows")) {
            if (row.path("userId").asLong() == baristaId) {
                assertThat(row.path("advances").asLong()).isEqualTo(200000);
                assertThat(row.path("netPay").asLong()).isEqualTo(row.path("salary").asLong() - 200000);
            }
        }

        // Lương giờ: chỉ HR_MANAGE; âm -> 400
        read(auth(get("/api/attendance/rates"), barista), 403);
        assertThat(read(auth(put("/api/attendance/rates"), manager).content("{\"rates\":{\"BARISTA\":30000}}"), 200)
                .path("BARISTA").asLong()).isEqualTo(30000);
        read(auth(put("/api/attendance/rates"), manager).content("{\"rates\":{\"BARISTA\":-1}}"), 400);
    }
}
