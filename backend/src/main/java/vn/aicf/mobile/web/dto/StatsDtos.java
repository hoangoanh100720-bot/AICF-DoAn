package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import vn.aicf.mobile.repository.OrderItemRepository.TopProduct;
import vn.aicf.mobile.web.dto.ShiftDtos.ShiftResponse;

import java.time.LocalDate;
import java.util.List;

public final class StatsDtos {

    private StatsDtos() {
    }

    public record DayRevenue(LocalDate date, long revenue) {
    }

    public record Dashboard(LocalDate date, long revenue, long cashRevenue, long transferRevenue, long paidCount,
                            long orderCount, long completedCount, long cancelledCount, long activeCount,
                            List<TopProduct> topProducts, List<DayRevenue> last7Days) {
    }

    public record Operations(LocalDate date, ShiftResponse currentShift, int closedShifts,
                             @Schema(description = "Âm = thiếu") long cashDifference,
                             int scheduled, int checkedIn, int working, int onBreak, int late, long pendingRequests) {
    }
}
