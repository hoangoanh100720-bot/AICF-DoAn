package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** DTO cho nhóm API tùy chọn món (size, topping) /api/product-options. */
public final class OptionDtos {

    private OptionDtos() {
    }

    /**
     * Thêm / sửa 1 tùy chọn. Ví dụ JSON:
     * <pre>
     * { "groupName": "Topping", "name": "Trân châu đường đen", "price": 8000, "singleChoice": false,
     *   "categoryId": 2, "ingredientId": 11, "ingredientQty": 30, "available": true, "sortOrder": 1 }
     * </pre>
     */
    public record OptionRequest(
            @Schema(example = "Topping") @NotBlank(message = "không được để trống") @Size(max = 40) String groupName,
            @Schema(example = "Trân châu đường đen") @NotBlank(message = "không được để trống") @Size(max = 60) String name,
            @Schema(example = "8000") @Min(value = 0, message = "không được âm") @Max(value = 1_000_000, message = "quá lớn") long price,
            @Schema(description = "true = trong nhóm chỉ chọn 1 (Size); false = chọn nhiều (Topping)") boolean singleChoice,
            @Schema(example = "2", description = "Áp cho món thuộc danh mục này; bỏ trống = mọi món") Long categoryId,
            @Schema(example = "11", description = "Nguyên liệu trừ kho khi pha xong; bỏ trống = không trừ kho") Long ingredientId,
            @Schema(example = "30", description = "Lượng nguyên liệu cho 1 phần (bắt buộc khi có ingredientId)")
            @Positive(message = "phải lớn hơn 0") Double ingredientQty,
            @Schema(description = "false = ngừng bán") boolean available,
            @Schema(example = "1", description = "Thứ tự trong nhóm, số nhỏ trước") int sortOrder) {
    }

    /**
     * @param soldOut đang hết: ngừng bán, hoặc kho không đủ nguyên liệu cho 1 phần -> app hiện "Hết", không chọn được
     */
    public record OptionResponse(Long id, String groupName, String name, long price, boolean singleChoice,
                                 Long categoryId, String categoryName,
                                 Long ingredientId, String ingredientName, String ingredientUnit, Double ingredientQty,
                                 boolean available, boolean soldOut, int sortOrder) {
    }
}
