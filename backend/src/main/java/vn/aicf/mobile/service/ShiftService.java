package vn.aicf.mobile.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.PaymentMethod;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Shift;
import vn.aicf.mobile.domain.ShiftCashEntry;
import vn.aicf.mobile.repository.OrderRepository;
import vn.aicf.mobile.repository.ShiftCashEntryRepository;
import vn.aicf.mobile.repository.ShiftRepository;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.web.dto.ShiftDtos.CloseRequest;
import vn.aicf.mobile.web.dto.ShiftDtos.EntryRequest;
import vn.aicf.mobile.web.dto.ShiftDtos.EntryResponse;
import vn.aicf.mobile.web.dto.ShiftDtos.OpenRequest;
import vn.aicf.mobile.web.dto.ShiftDtos.ShiftResponse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
public class ShiftService {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final ShiftRepository shifts;
    private final ShiftCashEntryRepository entries;
    private final OrderRepository orders;
    private final UserRepository users;
    private final NotificationService notifications;

    public ShiftService(ShiftRepository shifts, ShiftCashEntryRepository entries, OrderRepository orders,
                        UserRepository users, NotificationService notifications) {
        this.shifts = shifts;
        this.entries = entries;
        this.orders = orders;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional
    public ShiftResponse open(AuthUser me, OpenRequest r) {
        shifts.findFirstByStatus(Shift.Status.OPEN).ifPresent(s -> {
            throw ApiException.conflict("Ca của " + s.getOpenedBy().getFullName() + " đang mở từ "
                    + s.getOpenedAt().format(HM) + ". Đóng ca đó trước khi mở ca mới.");
        });
        Shift s = new Shift();
        s.setOpenedBy(users.getReferenceById(me.id()));
        // Bỏ phần lẻ giây: CSDL lưu tới giây, so giờ thu tiền >= giờ mở ca phải dùng cùng độ chính xác
        s.setOpenedAt(LocalDateTime.now().withNano(0));
        s.setOpeningCash(r.openingCash());
        s.setNote(AuthService.blankToNull(r.note()));
        try {
            shifts.saveAndFlush(s);
        } catch (DataIntegrityViolationException e) {
            // 2 máy bấm Mở ca cùng lúc: chỉ mục UNIQUE ux_shifts_one_open chặn máy thứ hai
            throw ApiException.conflict("Vừa có người khác mở ca, tải lại để xem ca đang mở");
        }
        return view(s);
    }

    @Transactional
    public ShiftResponse addEntry(AuthUser me, EntryRequest r) {
        Shift s = requireOpen();
        ShiftCashEntry e = new ShiftCashEntry();
        e.setShift(s);
        e.setType(r.type());
        e.setAmount(r.amount());
        e.setReason(r.reason().trim());
        e.setCreatedBy(users.getReferenceById(me.id()));
        entries.save(e);
        return view(s);
    }

    @Transactional
    public ShiftResponse close(AuthUser me, CloseRequest r) {
        Shift s = requireOpen();
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Numbers n = numbers(s, now.plusSeconds(1));   // +1 giây: tính cả bill vừa thu trong giây đóng ca
        s.setCashSales(n.cashSales());
        s.setCashIn(n.cashIn());
        s.setCashOut(n.cashOut());
        s.setExpectedCash(n.expected());
        s.setCountedCash(r.countedCash());
        s.setDifference(r.countedCash() - n.expected());
        s.setClosedBy(users.getReferenceById(me.id()));
        s.setClosedAt(now);
        s.setStatus(Shift.Status.CLOSED);
        String note = AuthService.blankToNull(r.note());
        if (note != null) {
            s.setNote(s.getNote() == null ? note : s.getNote() + " | " + note);
        }
        if (s.getDifference() != 0) {
            notifications.notifyPerm(Perm.SHIFT_MANAGE, me.id(),
                    "Két " + (s.getDifference() < 0 ? "THIẾU " : "THỪA ") + OrderService.money(Math.abs(s.getDifference())),
                    "Ca " + s.getOpenedAt().format(HM) + "-" + now.format(HM) + " của " + me.fullName()
                            + ": phải có " + OrderService.money(n.expected()) + ", đếm được " + OrderService.money(r.countedCash())
                            + (note == null ? "" : " · " + note), null);
        }
        return view(s);
    }

    @Transactional(readOnly = true)
    public Optional<ShiftResponse> currentShift() {
        return shifts.findFirstByStatus(Shift.Status.OPEN).map(this::view);
    }

    @Transactional(readOnly = true)
    public List<ShiftResponse> history(int limit) {
        return shifts.findByOrderByIdDesc(PageRequest.of(0, Math.clamp(limit, 1, 100))).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public ShiftResponse get(Long id) {
        return view(shifts.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy ca #" + id)));
    }

    @Transactional(readOnly = true)
    public List<ShiftResponse> closedBetween(LocalDate day) {
        return shifts.findByClosedAtGreaterThanEqualAndClosedAtLessThan(day.atStartOfDay(), day.plusDays(1).atStartOfDay())
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public void requireOpenForCash() {
        if (shifts.findFirstByStatus(Shift.Status.OPEN).isEmpty()) {
            throw ApiException.conflict("Chưa mở ca: vào mục Ca & két, nhập tiền đầu ca rồi mới thu tiền mặt "
                    + "(chuyển khoản vẫn thu được)");
        }
    }

    private Shift requireOpen() {
        return shifts.findFirstByStatus(Shift.Status.OPEN)
                .orElseThrow(() -> ApiException.conflict("Chưa có ca nào đang mở"));
    }

    private Numbers numbers(Shift s, LocalDateTime until) {
        long sales = orders.revenueByMethod(PaymentMethod.CASH, s.getOpenedAt(), until);
        long in = entries.sumEntries(s.getId(), ShiftCashEntry.Type.IN);
        long out = entries.sumEntries(s.getId(), ShiftCashEntry.Type.OUT);
        return new Numbers(sales, in, out, s.getOpeningCash() + sales + in - out);
    }

    private record Numbers(long cashSales, long cashIn, long cashOut, long expected) {
    }

    private ShiftResponse view(Shift s) {
        Numbers n = s.getStatus() == Shift.Status.CLOSED
                ? new Numbers(s.getCashSales(), s.getCashIn(), s.getCashOut(), s.getExpectedCash())
                : numbers(s, LocalDateTime.now().plusSeconds(1));
        List<EntryResponse> list = s.getId() == null ? List.of()
                : entries.entriesOf(s.getId()).stream().map(EntryResponse::of).toList();
        return new ShiftResponse(s.getId(), s.getStatus(), s.getOpenedBy().getFullName(), s.getOpenedAt(), s.getOpeningCash(),
                n.cashSales(), n.cashIn(), n.cashOut(), n.expected(),
                s.getClosedBy() == null ? null : s.getClosedBy().getFullName(), s.getClosedAt(),
                s.getCountedCash(), s.getDifference(), s.getNote(), list);
    }
}
