package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import vn.aicf.mobile.repository.OrderItemRepository.TopProduct;
import vn.aicf.mobile.web.dto.ShiftDtos.ShiftResponse;

import java.time.LocalDate;
import java.util.List;

/** DTO cho thống kê /api/stats (màn hình Tổng quan của chủ quán / quản lý). */
public final class StatsDtos {

    private StatsDtos() {
    }

    /** Doanh thu 1 ngày (vẽ biểu đồ cột 7 ngày). */
    public record DayRevenue(LocalDate date, long revenue) {
    }

    /**
     * GET /api/stats/dashboard?date=2026-10-15
     *
     * @param revenue         doanh thu ngày (đơn đã thu tiền trong ngày, không tính đơn hủy)
     * @param cashRevenue     phần thu bằng tiền mặt (đối chiếu tiền trong két)
     * @param transferRevenue phần thu bằng chuyển khoản + ví điện tử
     * @param paidCount       số bill đã thu tiền trong ngày
     * @param orderCount      tổng số đơn mở trong ngày
     * @param completedCount  số đơn hoàn tất
     * @param cancelledCount  số đơn bị hủy
     * @param activeCount     số bill đang mở (chưa xong / chưa hủy)
     * @param topProducts     5 món bán chạy nhất trong ngày
     * @param last7Days       doanh thu 7 ngày gần nhất (tính đến ngày được chọn)
     */
    public record Dashboard(LocalDate date, long revenue, long cashRevenue, long transferRevenue, long paidCount,
                            long orderCount, long completedCount, long cancelledCount, long activeCount,
                            List<TopProduct> topProducts, List<DayRevenue> last7Days) {
    }

    /**
     * GET /api/stats/operations - VẬN HÀNH HÔM NAY: gom số liệu của 3 khối Ca & két, Chấm công, Nhân sự   [Khối 8 - TV5]
     * cho các thẻ trên màn Tổng quan và cho Trợ lý AI.
     *
     * @param currentShift    ca đang mở (null = chưa mở ca)
     * @param closedShifts    số ca đã đóng hôm nay
     * @param cashDifference  tổng chênh lệch két của các ca đã đóng hôm nay (âm = thiếu)
     * @param scheduled       số người có lịch ca hôm nay
     * @param checkedIn       số người đã vào ca hôm nay
     * @param working         số người đang làm
     * @param onBreak         số người đang nghỉ giữa ca
     * @param late            số người vào ca trễ hôm nay
     * @param pendingRequests số đơn xin nghỉ / tạm ứng đang chờ duyệt
     */
    public record Operations(LocalDate date, ShiftResponse currentShift, int closedShifts,
                             @Schema(description = "Âm = thiếu") long cashDifference,
                             int scheduled, int checkedIn, int working, int onBreak, int late, long pendingRequests) {
    }
}
