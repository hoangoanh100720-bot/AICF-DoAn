package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record IngredientRequest(
            @Schema(example = "Sữa đặc") @NotBlank(message = "không được để trống") @Size(max = 80) String name,
            @Schema(example = "ml") @NotBlank(message = "không được để trống") @Size(max = 20) String unit,
            @Schema(example = "3000", description = "Tồn kho ban đầu (chỉ khi thêm mới)") @PositiveOrZero(message = "không được âm") Double stock,
            @Schema(example = "800", description = "Dưới mức này thì báo sắp hết") @NotNull(message = "không được để trống")
            @PositiveOrZero(message = "không được âm") Double minStock) {
    }

    public record IngredientResponse(Long id, String name, String unit, double stock, double minStock, boolean low, long usedIn) {
    }

    public record ImportRequest(
            @Schema(example = "2000") @NotNull(message = "nhập số lượng") @Positive(message = "phải lớn hơn 0") Double quantity,
            @Schema(example = "Mua ở đại lý") @Size(max = 200) String note) {
    }

    public record AdjustRequest(
            @Schema(example = "2750") @NotNull(message = "nhập số lượng thực tế") @PositiveOrZero(message = "không được âm") Double actualStock,
            @Schema(example = "Hư hỏng / hết hạn", description = "Lý do chênh lệch (bắt buộc)")
            @NotBlank(message = "chọn lý do chênh lệch") @Size(max = 200) String note) {
    }

    public record MovementResponse(Long id, Long ingredientId, String ingredientName, String unit, double change,
                                   String reason, String reasonLabel, double stockAfter, String orderCode, String note,
                                   String byName, LocalDateTime createdAt) {
    }

    public record RecipeLineRequest(
            @Schema(example = "1") @NotNull(message = "chọn nguyên liệu") Long ingredientId,
            @Schema(example = "25") @NotNull(message = "nhập lượng dùng") @Positive(message = "phải lớn hơn 0") Double quantity) {
    }

    public record RecipeRequest(@NotNull @Size(max = 30) List<@Valid RecipeLineRequest> lines) {
    }

    public record RecipeLine(Long ingredientId, String ingredientName, String unit, double quantity) {
    }

    public record RecipeResponse(Long productId, String productName, List<RecipeLine> lines) {
    }

    public record ForecastItem(Long ingredientId, String name, String unit, double stock, double minStock,
                               double usedLast7Days, double avgPerDay, Double daysLeft, double suggestImport,
                               String status, String statusLabel) {
    }

    public record Forecast(LocalDateTime generatedAt, int basedOnDays, int outCount, int lowCount, List<ForecastItem> items) {
    }
}
