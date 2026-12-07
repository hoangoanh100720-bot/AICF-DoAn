package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.aicf.mobile.common.CrudController;
import vn.aicf.mobile.common.CrudService;
import vn.aicf.mobile.service.ProductService;
import vn.aicf.mobile.web.dto.CatalogDtos.ProductRequest;
import vn.aicf.mobile.web.dto.CatalogDtos.ProductResponse;

import java.util.List;
import java.util.Map;

@Tag(name = "04. Món", description = "Món trên thực đơn. Xem: mọi người đã đăng nhập; thêm / sửa / xóa: MENU_MANAGE")
@RestController
@RequestMapping("/api/products")
public class ProductController extends CrudController<ProductRequest, ProductResponse> {

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @Override
    protected CrudService<?, ProductRequest, ProductResponse> service() {
        return service;
    }

    // Ghi đè chỉ để Swagger hiện 3 tham số lọc (lớp cha nhận chung 1 Map); xử lý vẫn là của lớp cha.
    @Override
    @GetMapping
    @Operation(summary = "Lấy danh sách", description = "Mỗi món có cờ bestSeller = top 3 bán chạy 30 ngày qua; "
            + "soldOut = kho hết nguyên liệu theo công thức (app hiện \"Đã hết\").")
    @Parameter(name = "categoryId", in = ParameterIn.QUERY, description = "Chỉ lấy món thuộc danh mục này",
            schema = @Schema(type = "integer", example = "1"))
    @Parameter(name = "q", in = ParameterIn.QUERY, description = "Tìm theo tên món (không phân biệt hoa thường)",
            schema = @Schema(type = "string", example = "sữa"))
    @Parameter(name = "available", in = ParameterIn.QUERY, description = "true = chỉ món đang bán",
            schema = @Schema(type = "boolean"))
    public List<ProductResponse> list(@Parameter(hidden = true) @RequestParam Map<String, String> filters) {
        return super.list(filters);
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Tải ảnh món chọn từ máy (MENU_MANAGE)",
            description = "Gửi multipart, trường file: ảnh JPG / PNG / WEBP tối đa 5 MB. Trả món với imageUrl mới (/uploads/mon/...).")
    public ProductResponse uploadImage(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return service.uploadImage(id, file);
    }
}
