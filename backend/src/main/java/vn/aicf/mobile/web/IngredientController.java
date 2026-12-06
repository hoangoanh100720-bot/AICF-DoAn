package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.common.CrudController;
import vn.aicf.mobile.common.CrudService;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.service.InventoryService;
import vn.aicf.mobile.web.dto.InventoryDtos.AdjustRequest;
import vn.aicf.mobile.web.dto.InventoryDtos.Forecast;
import vn.aicf.mobile.web.dto.InventoryDtos.ImportRequest;
import vn.aicf.mobile.web.dto.InventoryDtos.IngredientRequest;
import vn.aicf.mobile.web.dto.InventoryDtos.IngredientResponse;
import vn.aicf.mobile.web.dto.InventoryDtos.MovementResponse;

import java.util.List;

/**
 * API KHO NGUYÊN LIỆU: 5 API CRUD kế thừa từ {@link CrudController} + nghiệp vụ kho.
 * <pre>
 *   GET    /api/ingredients                    danh sách nguyên liệu, tồn kho, có sắp hết không
 *   GET / POST / PUT / DELETE /api/ingredients[/{id}]   (CRUD; sửa không đổi tồn kho)
 *   POST   /api/ingredients/{id}/import        nhập hàng (+ tồn kho)
 *   POST   /api/ingredients/{id}/adjust        kiểm kho (đặt = số đếm thực tế)
 *   GET    /api/ingredients/movements          lịch sử xuất / nhập
 *   GET    /api/ingredients/forecast           dự báo + gợi ý nhập hàng (Trợ lý AI cũng dùng)
 * Công thức món: xem RecipeController.
 * </pre>
 * Xem: mọi người đã đăng nhập (nhân viên biết món nào sắp hết); thêm / sửa / nhập / kiểm kho / công thức: INVENTORY_MANAGE
 * (cấu hình theo đường dẫn trong SecurityConfig).
 */
@Tag(name = "11. Nguyên liệu", description = "Kho nguyên liệu: tồn kho, nhập hàng, kiểm kho, công thức món (tự trừ kho khi pha xong), gợi ý nhập hàng")
@RestController
@RequestMapping("/api/ingredients")
public class IngredientController extends CrudController<IngredientRequest, IngredientResponse> {

    private final InventoryService inventory;

    public IngredientController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @Override
    protected CrudService<?, IngredientRequest, IngredientResponse> service() {
        return inventory;
    }

    @PostMapping("/{id}/import")
    @Operation(summary = "Nhập hàng: cộng thêm vào tồn kho (INVENTORY_MANAGE)")
    public IngredientResponse importStock(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody ImportRequest r) {
        return inventory.importStock(me, id, r.quantity(), r.note());
    }

    @PostMapping("/{id}/adjust")
    @Operation(summary = "Kiểm kho: đặt tồn kho = số đếm thực tế, ghi lại chênh lệch (INVENTORY_MANAGE)")
    public IngredientResponse adjust(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody AdjustRequest r) {
        return inventory.adjustStock(me, id, r.actualStock(), r.note());
    }

    @GetMapping("/movements")
    @Operation(summary = "Lịch sử xuất / nhập kho, mới nhất trước")
    public List<MovementResponse> movements(
            @Parameter(description = "Chỉ xem 1 nguyên liệu") @RequestParam(required = false) Long ingredientId,
            @RequestParam(defaultValue = "100") int limit) {
        return inventory.movements(ingredientId, limit);
    }

    @GetMapping("/forecast")
    @Operation(summary = "Dự báo & gợi ý nhập hàng theo lượng dùng 7 ngày qua",
            description = "Mỗi nguyên liệu: đã dùng bao nhiêu, còn đủ mấy ngày, nên nhập bao nhiêu (đủ 7 ngày tới + giữ mức tối thiểu).")
    public Forecast forecast() {
        return inventory.forecast();
    }
}
