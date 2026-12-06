package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import vn.aicf.mobile.domain.Shift;
import vn.aicf.mobile.domain.ShiftCashEntry;

import java.time.LocalDateTime;
import java.util.List;

/** DTO cho nhóm API ca làm & két /api/shifts.                                             [Khối 9 - TV2] */
public final class ShiftDtos {

    private ShiftDtos() {
    }

    /** POST /api/shifts/open - đếm tiền lẻ để sẵn trong két rồi mở ca. */
    public record OpenRequest(
            @Schema(example = "500000") @NotNull(message = "nhập tiền đầu ca") @PositiveOrZero(message = "không được âm") Long openingCash,
            @Size(max = 200) String note) {
    }

    /** POST /api/shifts/current/entries - thu thêm / chi ra ngoài bán hàng (bắt buộc lý do). */
    public record EntryRequest(
            @Schema(example = "OUT") @NotNull(message = "chọn thu hay chi") ShiftCashEntry.Type type,
            @Schema(example = "50000") @NotNull(message = "nhập số tiền") @Positive(message = "phải lớn hơn 0") Long amount,
            @Schema(example = "Mua đá viên") @NotBlank(message = "ghi lý do") @Size(max = 200) String reason) {
    }

    /** POST /api/shifts/current/close - tiền đếm được trong két lúc đóng ca. */
    public record CloseRequest(
            @Schema(example = "1730000") @NotNull(message = "nhập số tiền đếm được") @PositiveOrZero(message = "không được âm") Long countedCash,
            @Size(max = 200) String note) {
    }

    /** 1 lần thu / chi trong ca. */
    public record EntryResponse(Long id, ShiftCashEntry.Type type, @Schema(example = "Chi ra") String typeLabel,
                                long amount, String reason, String createdByName, LocalDateTime createdAt) {

        public static EntryResponse of(ShiftCashEntry e) {
            return new EntryResponse(e.getId(), e.getType(), e.getType().label(), e.getAmount(), e.getReason(),
                    e.getCreatedBy().getFullName(), e.getCreatedAt());
        }
    }

    /**
     * 1 ca (đang mở hoặc đã đóng). Ca đang mở: các số tính "sống" tới lúc gọi API;
     * countedCash / difference = null cho tới khi đóng ca.
     * expectedCash = openingCash + cashSales + cashIn - cashOut; difference = countedCash - expectedCash.
     */
    public record ShiftResponse(Long id, Shift.Status status,
                                String openedByName, LocalDateTime openedAt, long openingCash,
                                @Schema(description = "Tổng bill thu tiền mặt trong ca") long cashSales,
                                long cashIn, long cashOut,
                                @Schema(description = "Két phải có") long expectedCash,
                                String closedByName, LocalDateTime closedAt, Long countedCash,
                                @Schema(description = "Âm = thiếu, dương = thừa") Long difference,
                                String note, List<EntryResponse> entries) {
    }
}
