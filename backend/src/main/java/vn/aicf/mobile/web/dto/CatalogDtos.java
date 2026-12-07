package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryRequest(
            @NotBlank(message = "không được để trống") @Size(max = 60) String name,
            @Size(max = 255) String description,
            @Size(max = 8) String icon,
            int sortOrder) {
    }

    public record CategoryResponse(Long id, String name, String description, String icon, int sortOrder) {
    }

    public record ProductRequest(
            @NotNull(message = "chọn danh mục") Long categoryId,
            @NotBlank(message = "không được để trống") @Size(max = 100) String name,
            @Size(max = 500) String description,
            @Min(value = 0, message = "không được âm") @Max(value = 10_000_000, message = "quá lớn") long price,
            @Schema(description = "Link ảnh; ảnh chọn từ máy thì gửi lên POST /api/products/{id}/image") @Size(max = 500) String imageUrl,
            boolean available) {
    }

    public record ProductResponse(Long id, Long categoryId, String categoryName, String categoryIcon, String name,
                                  String description, long price, String imageUrl, boolean available,
                                  @Schema(description = "Top bán chạy 30 ngày qua (nhãn \"Bán chạy\" trên app)") boolean bestSeller,
                                  @Schema(description = "Kho không đủ nguyên liệu cho 1 phần theo công thức: app hiện \"Đã hết\", không gọi được")
                                  boolean soldOut,
                                  @Schema(example = "Sữa đặc, Cà phê bột", description = "Nguyên liệu đang thiếu (khi soldOut)")
                                  String missingIngredients) {
    }

    public record TableRequest(
            @NotBlank(message = "không được để trống") @Size(max = 40) String name,
            @Size(max = 40) String area,
            @Min(value = 1, message = "ít nhất 1 ghế") @Max(value = 50) int seats,
            boolean active) {
    }

    public record TableResponse(Long id, String name, String area, int seats, boolean active) {
    }
}
