package vn.aicf.mobile.service;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.Attendance;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.repository.AttendanceRepository;
import vn.aicf.mobile.repository.StaffRequestRepository;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.repository.WorkScheduleRepository;
import vn.aicf.mobile.web.dto.HrDtos.AttendanceResponse;
import vn.aicf.mobile.web.dto.HrDtos.MonthReport;
import vn.aicf.mobile.web.dto.HrDtos.MonthRow;
import vn.aicf.mobile.web.dto.HrDtos.ScheduleResponse;
import vn.aicf.mobile.web.dto.HrDtos.TodayBoard;
import vn.aicf.mobile.web.dto.HrDtos.TodayResponse;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * NGHIỆP VỤ CHẤM CÔNG + BẢNG CÔNG / LƯƠNG THÁNG.                                          [Khối 10 - TV4]
 *
 * <pre>
 *   Vào ca      checkIn()      1 lần / ngày. Có lịch ca mà vào trễ quá {@value #LATE_GRACE_MINUTES} phút -> ghi phút trễ.
 *   Nghỉ giữa   toggleBreak()  bấm lần 1 = bắt đầu nghỉ, lần 2 = làm tiếp (cộng phút nghỉ, không tính lương).
 *   Ra ca       checkOut()     phút làm = (ra - vào) - phút nghỉ; về sớm so với lịch quá 5 phút -> ghi phút về sớm.
 *   Bảng công   month()        giờ làm x lương giờ theo vai trò - tạm ứng đã duyệt trong tháng = thực lĩnh.
 * </pre>
 * Giả định: quán đóng cửa trước nửa đêm (1 ca không kéo qua ngày hôm sau).
 * Nối khối khác: đọc lịch ca (work_schedules) của khối Nhân sự, tạm ứng đã duyệt (staff_requests);
 * khối Báo cáo / AI đọc {@link #todayBoard()}.
 */
@Service
public class AttendanceService {

    /** Vào trễ / về sớm trong 5 phút thì bỏ qua (đồng hồ điện thoại lệch, đang cất xe...). */
    public static final int LATE_GRACE_MINUTES = 5;

    /** Khóa app_settings lưu lương giờ: HOURLY_RATE_CASHIER = 25000... */
    static final String RATE_KEY = "HOURLY_RATE_";

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final AttendanceRepository records;
    private final WorkScheduleRepository schedules;
    private final StaffRequestRepository requests;
    private final UserRepository users;
    private final SettingsService settings;

    public AttendanceService(AttendanceRepository records, WorkScheduleRepository schedules,
                             StaffRequestRepository requests, UserRepository users, SettingsService settings) {
        this.records = records;
        this.schedules = schedules;
        this.requests = requests;
        this.users = users;
        this.settings = settings;
    }

    // ============================== Chấm công của tôi ==============================

    @Transactional
    public TodayResponse checkIn(AuthUser me) {
        LocalDate today = LocalDate.now();
        records.findByUserIdAndWorkDate(me.id(), today).ifPresent(a -> {
            throw ApiException.conflict("Hôm nay bạn đã vào ca lúc " + a.getCheckIn().format(HM));
        });
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Attendance a = new Attendance();
        a.setUser(users.getReferenceById(me.id()));
        a.setWorkDate(today);
        a.setCheckIn(now);
        // Có lịch ca hôm nay -> so giờ vào với giờ bắt đầu ca
        schedules.findByUserIdAndWorkDate(me.id(), today)
                .ifPresent(s -> a.setLateMinutes(overGrace(minutes(s.getStartTime(), now.toLocalTime()))));
        records.save(a);
        return today(me);
    }

    /** Bắt đầu nghỉ giữa ca / làm tiếp. */
    @Transactional
    public TodayResponse toggleBreak(AuthUser me) {
        Attendance a = requireWorking(me);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        if (a.getBreakStart() == null) {
            a.setBreakStart(now);
        } else {
            endBreak(a, now);
        }
        return today(me);
    }

    @Transactional
    public TodayResponse checkOut(AuthUser me) {
        Attendance a = requireWorking(me);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        if (a.getBreakStart() != null) {
            endBreak(a, now);   // quên bấm "Làm tiếp" thì tính nghỉ tới lúc ra ca
        }
        a.setCheckOut(now);
        a.setWorkedMinutes(Math.max(0, (int) Duration.between(a.getCheckIn(), now).toMinutes() - a.getBreakMinutes()));
        schedules.findByUserIdAndWorkDate(me.id(), a.getWorkDate())
                .ifPresent(s -> a.setEarlyMinutes(overGrace(minutes(now.toLocalTime(), s.getEndTime()))));
        return today(me);
    }

    /** Trạng thái chấm công hôm nay của tôi + lịch ca hôm nay (nếu có). */
    @Transactional(readOnly = true)
    public TodayResponse today(AuthUser me) {
        LocalDate today = LocalDate.now();
        Attendance a = records.findByUserIdAndWorkDate(me.id(), today).orElse(null);
        ScheduleResponse s = schedules.findByUserIdAndWorkDate(me.id(), today).map(ScheduleResponse::of).orElse(null);
        String state = a == null ? "NOT_IN" : a.getCheckOut() != null ? "DONE" : a.getBreakStart() != null ? "ON_BREAK" : "WORKING";
        return new TodayResponse(state, a == null ? null : AttendanceResponse.of(a), s);
    }

    // ============================== Bảng công tháng ==============================

    /**
     * Bảng công 1 tháng. Người có quyền HR_MANAGE thấy cả quán và xem chi tiết được của người khác (userId);
     * người khác chỉ thấy dòng của chính mình.
     */
    @Transactional(readOnly = true)
    public MonthReport month(AuthUser me, YearMonth ym, Long userId) {
        boolean all = me.can(Perm.HR_MANAGE);
        Long detailOf = all && userId != null ? userId : me.id();
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        Map<Long, List<Attendance>> byUser = records.findByWorkDateBetweenOrderByWorkDateAscIdAsc(from, to).stream()
                .collect(Collectors.groupingBy(a -> a.getUser().getId()));
        Map<Role, Long> rates = rates();

        List<User> people = all
                ? users.findAll(Sort.by("fullName")).stream()
                        .filter(u -> byUser.containsKey(u.getId()) || (u.isActive() && u.getRole() != Role.ADMIN))
                        .sorted((a, b) -> a.getRole().compareTo(b.getRole())).toList()
                : List.of(users.getReferenceById(me.id()));
        List<MonthRow> rows = new ArrayList<>();
        for (User u : people) {
            List<Attendance> list = byUser.getOrDefault(u.getId(), List.of());
            int worked = list.stream().mapToInt(a -> a.getWorkedMinutes() == null ? 0 : a.getWorkedMinutes()).sum();
            long rate = rates.getOrDefault(u.getRole(), 0L);
            long salary = Math.round(worked * rate / 60.0);
            long advances = requests.approvedAdvances(u.getId(), from.atStartOfDay(), to.plusDays(1).atStartOfDay());
            rows.add(new MonthRow(u.getId(), u.getFullName(), u.getRole(), u.getRole().label(), list.size(), worked,
                    (int) list.stream().filter(a -> a.getLateMinutes() > 0).count(),
                    list.stream().mapToInt(Attendance::getLateMinutes).sum(),
                    (int) list.stream().filter(a -> a.getEarlyMinutes() > 0).count(),
                    rate, salary, advances, salary - advances));
        }
        List<AttendanceResponse> days = records.findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(detailOf, from, to)
                .stream().map(AttendanceResponse::of).toList();
        return new MonthReport(ym.toString(), rows, days);
    }

    // ============================== Lương giờ ==============================

    /** Lương giờ của 6 vai trò (đồng / giờ), lưu ở app_settings; chưa cài thì dùng mức mặc định. */
    public Map<Role, Long> rates() {
        Map<Role, Long> m = new EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            long def = r == Role.ADMIN ? 0 : r == Role.MANAGER ? 35_000 : 25_000;
            try {
                m.put(r, Long.parseLong(settings.get(RATE_KEY + r.name(), String.valueOf(def))));
            } catch (NumberFormatException e) {
                m.put(r, def);
            }
        }
        return m;
    }

    @Transactional
    public Map<Role, Long> updateRates(Map<Role, Long> rates) {
        rates.forEach((role, rate) -> {
            if (rate == null || rate < 0 || rate > 1_000_000) {
                throw ApiException.badRequest("Lương giờ của " + role.label() + " phải từ 0 tới 1.000.000 đ");
            }
            settings.set(RATE_KEY + role.name(), String.valueOf(rate));
        });
        return rates();
    }

    // ============================== Cho khối Báo cáo / AI ==============================

    /** Hôm nay: bao nhiêu người có lịch, đã vào ca, đang làm, đang nghỉ, đi trễ. */
    @Transactional(readOnly = true)
    public TodayBoard todayBoard() {
        LocalDate today = LocalDate.now();
        List<Attendance> list = records.findByWorkDateBetweenOrderByWorkDateAscIdAsc(today, today);
        int scheduled = schedules.findByWorkDateBetweenOrderByWorkDateAscStartTimeAsc(today, today).size();
        return new TodayBoard(scheduled, list.size(),
                (int) list.stream().filter(a -> a.getCheckOut() == null && a.getBreakStart() == null).count(),
                (int) list.stream().filter(a -> a.getCheckOut() == null && a.getBreakStart() != null).count(),
                (int) list.stream().filter(a -> a.getLateMinutes() > 0).count(),
                list.stream().map(AttendanceResponse::of).toList());
    }

    // ============================== Hàm phụ ==============================

    /** Bản chấm công hôm nay đang trong ca (đã vào, chưa ra). */
    private Attendance requireWorking(AuthUser me) {
        Attendance a = records.findByUserIdAndWorkDate(me.id(), LocalDate.now())
                .orElseThrow(() -> ApiException.conflict("Bạn chưa vào ca hôm nay"));
        if (a.getCheckOut() != null) {
            throw ApiException.conflict("Bạn đã ra ca lúc " + a.getCheckOut().format(HM));
        }
        return a;
    }

    private static void endBreak(Attendance a, LocalDateTime now) {
        a.setBreakMinutes(a.getBreakMinutes() + (int) Duration.between(a.getBreakStart(), now).toMinutes());
        a.setBreakStart(null);
    }

    /** Số phút từ a tới b (âm nếu b trước a). */
    private static int minutes(LocalTime a, LocalTime b) {
        return (int) Duration.between(a, b).toMinutes();
    }

    /** Quá ngưỡng 5 phút thì giữ nguyên số phút, không thì 0. */
    private static int overGrace(int minutes) {
        return minutes > LATE_GRACE_MINUTES ? minutes : 0;
    }
}
