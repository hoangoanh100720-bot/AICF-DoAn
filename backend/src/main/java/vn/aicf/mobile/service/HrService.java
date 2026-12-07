package vn.aicf.mobile.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.StaffRequest;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.domain.WorkSchedule;
import vn.aicf.mobile.repository.StaffRequestRepository;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.repository.WorkScheduleRepository;
import vn.aicf.mobile.web.dto.HrDtos.CopyWeekResult;
import vn.aicf.mobile.web.dto.HrDtos.CreateRequest;
import vn.aicf.mobile.web.dto.HrDtos.RequestResponse;
import vn.aicf.mobile.web.dto.HrDtos.ScheduleRequest;
import vn.aicf.mobile.web.dto.HrDtos.ScheduleResponse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class HrService {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM");

    private final WorkScheduleRepository schedules;
    private final StaffRequestRepository requests;
    private final UserRepository users;
    private final NotificationService notifications;

    public HrService(WorkScheduleRepository schedules, StaffRequestRepository requests, UserRepository users,
                     NotificationService notifications) {
        this.schedules = schedules;
        this.requests = requests;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<ScheduleResponse> schedule(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 31) {
            throw ApiException.badRequest("Khoảng ngày không hợp lệ (tối đa 31 ngày)");
        }
        return schedules.findByWorkDateBetweenOrderByWorkDateAscStartTimeAsc(from, to).stream()
                .map(ScheduleResponse::of).toList();
    }

    @Transactional
    public ScheduleResponse saveSchedule(ScheduleRequest r) {
        if (!r.startTime().isBefore(r.endTime())) {
            throw ApiException.badRequest("Giờ bắt đầu phải trước giờ kết thúc");
        }
        User u = users.findById(r.userId()).filter(User::isActive)
                .orElseThrow(() -> ApiException.badRequest("Nhân viên #" + r.userId() + " không tồn tại hoặc đã bị khóa"));
        WorkSchedule s = schedules.findByUserIdAndWorkDate(u.getId(), r.workDate()).orElseGet(WorkSchedule::new);
        s.setUser(u);
        s.setWorkDate(r.workDate());
        s.setStartTime(r.startTime());
        s.setEndTime(r.endTime());
        s.setNote(AuthService.blankToNull(r.note()));
        return ScheduleResponse.of(schedules.save(s));
    }

    @Transactional
    public void deleteSchedule(Long id) {
        if (!schedules.existsById(id)) {
            throw ApiException.notFound("Không tìm thấy ca #" + id);
        }
        schedules.deleteById(id);
    }

    @Transactional
    public CopyWeekResult copyWeek(LocalDate fromDate) {
        int copied = 0;
        int skipped = 0;
        for (WorkSchedule src : schedules.findByWorkDateBetweenOrderByWorkDateAscStartTimeAsc(fromDate, fromDate.plusDays(6))) {
            LocalDate target = src.getWorkDate().plusWeeks(1);
            if (!src.getUser().isActive() || schedules.findByUserIdAndWorkDate(src.getUser().getId(), target).isPresent()) {
                skipped++;
                continue;
            }
            WorkSchedule s = new WorkSchedule();
            s.setUser(src.getUser());
            s.setWorkDate(target);
            s.setStartTime(src.getStartTime());
            s.setEndTime(src.getEndTime());
            s.setNote(src.getNote());
            schedules.save(s);
            copied++;
        }
        return new CopyWeekResult(copied, skipped);
    }

    @Transactional(readOnly = true)
    public List<RequestResponse> mine(AuthUser me) {
        return requests.findByUserIdOrderByIdDesc(me.id()).stream().map(RequestResponse::of).toList();
    }

    @Transactional
    public RequestResponse create(AuthUser me, CreateRequest r) {
        StaffRequest q = new StaffRequest();
        q.setUser(users.getReferenceById(me.id()));
        q.setType(r.type());
        q.setReason(r.reason().trim());
        String what;
        if (r.type() == StaffRequest.Type.LEAVE) {
            if (r.fromDate() == null || r.toDate() == null || r.toDate().isBefore(r.fromDate())) {
                throw ApiException.badRequest("Xin nghỉ cần từ ngày - tới ngày (tới ngày không trước từ ngày)");
            }
            if (r.fromDate().isBefore(LocalDate.now())) {
                throw ApiException.badRequest("Không xin nghỉ cho ngày đã qua");
            }
            q.setFromDate(r.fromDate());
            q.setToDate(r.toDate());
            what = "xin nghỉ " + r.fromDate().format(DMY) + (r.toDate().equals(r.fromDate()) ? "" : " - " + r.toDate().format(DMY));
        } else {
            if (r.amount() == null || r.amount() <= 0) {
                throw ApiException.badRequest("Tạm ứng cần số tiền lớn hơn 0");
            }
            q.setAmount(r.amount());
            what = "tạm ứng " + OrderService.money(r.amount());
        }
        requests.save(q);
        notifications.notifyPerm(Perm.HR_MANAGE, me.id(), "Đơn mới cần duyệt",
                me.fullName() + " " + what + ": " + q.getReason(), null);
        return RequestResponse.of(q);
    }

    @Transactional
    public RequestResponse cancel(AuthUser me, Long id) {
        StaffRequest q = find(id);
        if (!q.getUser().getId().equals(me.id())) {
            throw ApiException.forbidden("Chỉ rút được đơn của chính mình");
        }
        requirePending(q);
        q.setStatus(StaffRequest.Status.CANCELLED);
        return RequestResponse.of(q);
    }

    @Transactional(readOnly = true)
    public List<RequestResponse> inbox(StaffRequest.Status status) {
        return requests.findByStatusOrderByIdAsc(status).stream().map(RequestResponse::of).toList();
    }

    @Transactional
    public RequestResponse decide(AuthUser me, Long id, boolean approve, String note) {
        StaffRequest q = find(id);
        requirePending(q);
        if (q.getUser().getId().equals(me.id()) && !me.isAdmin()) {
            throw ApiException.forbidden("Không tự duyệt đơn của chính mình");
        }
        q.setStatus(approve ? StaffRequest.Status.APPROVED : StaffRequest.Status.REJECTED);
        q.setDecidedBy(users.getReferenceById(me.id()));
        q.setDecidedAt(LocalDateTime.now());
        q.setDecisionNote(AuthService.blankToNull(note));
        int removed = 0;
        if (approve && q.getType() == StaffRequest.Type.LEAVE) {
            for (WorkSchedule s : schedules.findByWorkDateBetweenOrderByWorkDateAscStartTimeAsc(q.getFromDate(), q.getToDate())) {
                if (s.getUser().getId().equals(q.getUser().getId())) {
                    schedules.delete(s);
                    removed++;
                }
            }
        }
        notifications.notifyUsers(List.of(q.getUser().getId()),
                "Đơn " + q.getType().label().toLowerCase() + " " + (approve ? "đã được duyệt" : "bị từ chối"),
                me.fullName() + (q.getDecisionNote() == null ? "" : ": " + q.getDecisionNote())
                        + (removed > 0 ? " · đã bỏ " + removed + " ca trong lịch" : ""), null);
        return RequestResponse.of(q);
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return requests.countByStatus(StaffRequest.Status.PENDING);
    }

    private StaffRequest find(Long id) {
        return requests.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn #" + id));
    }

    private static void requirePending(StaffRequest q) {
        if (q.getStatus() != StaffRequest.Status.PENDING) {
            throw ApiException.conflict("Đơn đã " + q.getStatus().label().toLowerCase() + ", không đổi được nữa");
        }
    }
}
