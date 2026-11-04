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

/** DTO cho nhóm API kho nguyên liệu (/api/ingredients) và công thức món (/api/products/{id}/recipe). */
public final class InventoryDtos {

    private InventoryDtos() {
    }

    /**
     * POST / PUT /api/ingredients. {@code stock} chỉ dùng khi THÊM MỚI (tồn kho ban đầu);
     * khi sửa thì bỏ qua - tồn kho chỉ đổi qua Nhập hàng / Kiểm kho / pha món để luôn có lịch sử.
     */
    public record IngredientRequest(
            @Schema(example = "Sữa đặc") @NotBlank(message = "không được để trống") @Size(max = 80) String name,
            @Schema(example = "ml") @NotBlank(message = "không được để trống") @Size(max = 20) String unit,
            @Schema(example = "3000", description = "Tồn kho ban đầu (chỉ khi thêm mới)") @PositiveOrZero(message = "không được âm") Double stock,
            @Schema(example = "800", description = "Dưới mức này thì báo sắp hết") @NotNull(message = "không được để trống")
            @PositiveOrZero(message = "không được âm") Double minStock) {
    }

    /**
     * @param low    tồn kho <= ngưỡng (sắp hết / hết)
     * @param usedIn số món có nguyên liệu này trong công thức
     */
    public record IngredientResponse(Long id, String name, String unit, double stock, double minStock, boolean low, long usedIn) {
    }

    /** POST /api/ingredients/{id}/import - nhập thêm hàng. */
    public record ImportRequest(
            @Schema(example = "2000") @NotNull(message = "nhập số lượng") @Positive(message = "phải lớn hơn 0") Double quantity,
            @Schema(example = "Mua ở đại lý") @Size(max = 200) String note) {
    }

    /** POST /api/ingredients/{id}/adjust - kiểm kho: nhập số đếm được thực tế, hệ thống ghi chênh lệch. */
    public record AdjustRequest(
            @Schema(example = "2750") @NotNull(message = "nhập số lượng thực tế") @PositiveOrZero(message = "không được âm") Double actualStock,
            @Schema(example = "Đổ vỡ 1 hộp") @Size(max = 200) String note) {
    }

    /** 1 dòng lịch sử kho. */
    public record MovementResponse(Long id, Long ingredientId, String ingredientName, String unit, double change,
                                   String reason, String reasonLabel, double stockAfter, String orderCode, String note,
                                   String byName, LocalDateTime createdAt) {
    }

    /** 1 dòng công thức gửi lên: 1 phần món dùng bao nhiêu nguyên liệu. */
    public record RecipeLineRequest(
            @Schema(example = "1") @NotNull(message = "chọn nguyên liệu") Long ingredientId,
            @Schema(example = "25") @NotNull(message = "nhập lượng dùng") @Positive(message = "phải lớn hơn 0") Double quantity) {
    }

    /** PUT /api/products/{id}/recipe - thay TOÀN BỘ công thức của món (gửi danh sách rỗng = bỏ công thức). */
    public record RecipeRequest(@NotNull @Size(max = 30) List<@Valid RecipeLineRequest> lines) {
    }

    public record RecipeLine(Long ingredientId, String ingredientName, String unit, double quantity) {
    }

    public record RecipeResponse(Long productId, String productName, List<RecipeLine> lines) {
    }

    /**
     * Gợi ý nhập hàng cho 1 nguyên liệu.
     *
     * @param usedLast7Days  lượng đã dùng để pha món 7 ngày qua
     * @param avgPerDay      trung bình mỗi ngày
     * @param daysLeft       còn dùng được bao nhiêu ngày (null = chưa có dữ liệu bán)
     * @param suggestImport  nên nhập thêm bao nhiêu (đủ dùng 7 ngày tới + giữ mức tối thiểu); 0 = chưa cần
     * @param status         OUT (hết) | LOW (sắp hết) | OK
     */
    public record ForecastItem(Long ingredientId, String name, String unit, double stock, double minStock,
                               double usedLast7Days, double avgPerDay, Double daysLeft, double suggestImport,
                               String status, String statusLabel) {
    }

    /** GET /api/ingredients/forecast - dự báo & gợi ý nhập hàng (sắp xếp: hết -> sắp hết -> còn đủ). */
    public record Forecast(LocalDateTime generatedAt, int basedOnDays, int outCount, int lowCount, List<ForecastItem> items) {
    }
}
