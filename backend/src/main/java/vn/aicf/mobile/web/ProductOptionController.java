package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.common.CrudController;
import vn.aicf.mobile.common.CrudService;
import vn.aicf.mobile.service.ProductOptionService;
import vn.aicf.mobile.web.dto.OptionDtos.OptionRequest;
import vn.aicf.mobile.web.dto.OptionDtos.OptionResponse;

import java.util.List;
import java.util.Map;

/**
 * API TÙY CHỌN MÓN (size, topping) - 5 API CRUD có sẵn từ {@link CrudController}:
 * <pre>
 *   GET    /api/product-options[?categoryId=2]   danh sách (kèm soldOut: đang hết)     mọi người đã đăng nhập
 *   GET    /api/product-options/{id}
 *   POST   /api/product-options                  thêm                                   OWNER, MANAGER
 *   PUT    /api/product-options/{id}             sửa                                    OWNER, MANAGER
 *   DELETE /api/product-options/{id}             xóa (đã có trong đơn -> 409)           OWNER, MANAGER
 * </pre>
 * Gọi món kèm tùy chọn: POST /api/orders với items[].optionIds.
 */
@Tag(name = "12. Tùy chọn món", description = "Size, topping... có giá cộng thêm, áp cho 1 danh mục hoặc mọi món, có thể trừ kho "
        + "1 nguyên liệu. Xem: mọi người đã đăng nhập; thêm / sửa / xóa: OWNER, MANAGER")
@RestController
@RequestMapping("/api/product-options")
public class ProductOptionController extends CrudController<OptionRequest, OptionResponse> {

    private final ProductOptionService service;

    public ProductOptionController(ProductOptionService service) {
        this.service = service;
    }

    @Override
    protected CrudService<?, OptionRequest, OptionResponse> service() {
        return service;
    }

    /** Ghi đè CHỈ để Swagger hiện tham số lọc categoryId (xử lý giữ nguyên như lớp cha). */
    @Override
    @GetMapping
    @Operation(summary = "Lấy danh sách", description = "Xếp theo nhóm rồi thứ tự trong nhóm. soldOut = true: ngừng bán hoặc kho "
            + "không đủ nguyên liệu cho 1 phần (app hiện \"Hết\").")
    @Parameter(name = "categoryId", in = ParameterIn.QUERY, description = "Chỉ tùy chọn áp được cho món thuộc danh mục này",
            schema = @Schema(type = "integer", example = "2"))
    public List<OptionResponse> list(@Parameter(hidden = true) @RequestParam Map<String, String> filters) {
        return super.list(filters);
    }
}
