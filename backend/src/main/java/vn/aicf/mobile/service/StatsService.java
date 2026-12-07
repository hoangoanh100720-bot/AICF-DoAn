package vn.aicf.mobile.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.domain.OrderStatus;
import vn.aicf.mobile.domain.PaymentMethod;
import vn.aicf.mobile.repository.OrderItemRepository;
import vn.aicf.mobile.repository.OrderItemRepository.TopProduct;
import vn.aicf.mobile.repository.OrderRepository;
import vn.aicf.mobile.web.dto.HrDtos.TodayBoard;
import vn.aicf.mobile.web.dto.ShiftDtos.ShiftResponse;
import vn.aicf.mobile.web.dto.StatsDtos.Dashboard;
import vn.aicf.mobile.web.dto.StatsDtos.DayRevenue;
import vn.aicf.mobile.web.dto.StatsDtos.Operations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class StatsService {

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final ShiftService shifts;
    private final AttendanceService attendance;
    private final HrService hr;

    public StatsService(OrderRepository orders, OrderItemRepository items, ShiftService shifts,
                        AttendanceService attendance, HrService hr) {
        this.orders = orders;
        this.items = items;
        this.shifts = shifts;
        this.attendance = attendance;
        this.hr = hr;
    }

    @Transactional(readOnly = true)
    public Operations operations() {
        LocalDate today = LocalDate.now();
        List<ShiftResponse> closed = shifts.closedBetween(today);
        TodayBoard board = attendance.todayBoard();
        return new Operations(today, shifts.currentShift().orElse(null), closed.size(),
                closed.stream().mapToLong(s -> s.difference() == null ? 0 : s.difference()).sum(),
                board.scheduled(), board.checkedIn(), board.working(), board.onBreak(), board.late(), hr.pendingCount());
    }

    public record Summary(LocalDate from, LocalDate to, long revenue, long paidCount, long orderCount,
                          long cancelledCount, List<TopProduct> topProducts) {
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(LocalDate day) {
        LocalDateTime start = day.atStartOfDay();
        LocalDateTime end = day.plusDays(1).atStartOfDay();
        long total = orders.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end);
        long completed = orders.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus.COMPLETED, start, end);
        long cancelled = orders.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus.CANCELLED, start, end);
        long revenue = orders.revenueBetween(start, end);
        long cash = orders.revenueByMethod(PaymentMethod.CASH, start, end);

        List<DayRevenue> last7 = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = day.minusDays(i);
            last7.add(new DayRevenue(d, orders.revenueBetween(d.atStartOfDay(), d.plusDays(1).atStartOfDay())));
        }
        return new Dashboard(day, revenue, cash, revenue - cash, orders.paidCountBetween(start, end),
                total, completed, cancelled, total - completed - cancelled,
                items.topProducts(start, end, PageRequest.of(0, 5)), last7);
    }

    @Transactional(readOnly = true)
    public Summary summary(LocalDate from, LocalDate to, int top) {
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        return new Summary(from, to,
                orders.revenueBetween(start, end),
                orders.paidCountBetween(start, end),
                orders.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end),
                orders.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus.CANCELLED, start, end),
                items.topProducts(start, end, PageRequest.of(0, Math.max(1, Math.min(top, 20)))));
    }
}
