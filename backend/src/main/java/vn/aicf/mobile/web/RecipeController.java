package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.service.InventoryService;
import vn.aicf.mobile.web.dto.InventoryDtos.RecipeRequest;
import vn.aicf.mobile.web.dto.InventoryDtos.RecipeResponse;

/**
 * API CÔNG THỨC MÓN (cùng nhóm "11. Nguyên liệu" trên Swagger):
 * <pre>
 *   GET /api/products/{id}/recipe   1 phần món dùng bao nhiêu nguyên liệu            đã đăng nhập
 *   PUT /api/products/{id}/recipe   thay toàn bộ công thức (rỗng = bỏ công thức)      INVENTORY_MANAGE
 * </pre>
 * Quầy pha chế bấm "Xong" -> kho tự trừ theo công thức này (InventoryService.deductForReadyOrder).
 */
@Tag(name = "11. Nguyên liệu")
@RestController
@RequestMapping("/api/products/{id}/recipe")
public class RecipeController {

    private final InventoryService inventory;

    public RecipeController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @GetMapping
    @Operation(summary = "Công thức 1 món: 1 phần dùng bao nhiêu nguyên liệu")
    public RecipeResponse get(@PathVariable Long id) {
        return inventory.recipe(id);
    }

    @PutMapping
    @Operation(summary = "Sửa công thức món (thay toàn bộ; gửi danh sách rỗng = bỏ công thức) (INVENTORY_MANAGE)")
    public RecipeResponse set(@PathVariable Long id, @Valid @RequestBody RecipeRequest r) {
        return inventory.setRecipe(id, r.lines());
    }
}
