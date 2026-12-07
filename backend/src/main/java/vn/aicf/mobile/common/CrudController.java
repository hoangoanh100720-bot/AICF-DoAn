package vn.aicf.mobile.common;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;
import java.util.Map;

public abstract class CrudController<REQ, RES> {

    protected abstract CrudService<?, REQ, RES> service();

    // @Parameter(hidden = true): ẩn tham số dạng Map (Swagger không vẽ được); lớp con nào có bộ lọc
    // thì tự khai báo từng tham số (xem ProductController).
    @GetMapping
    @Operation(summary = "Lấy danh sách")
    public List<RES> list(@Parameter(hidden = true) @RequestParam Map<String, String> filters) {
        return filters.isEmpty() ? service().findAll() : service().findAll(filters);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem 1")
    public RES get(@PathVariable Long id) {
        return service().findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Thêm (cần quyền quản lý)")
    public RES create(@Valid @RequestBody REQ request) {
        return service().create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa (cần quyền quản lý)")
    public RES update(@PathVariable Long id, @Valid @RequestBody REQ request) {
        return service().update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa (cần quyền quản lý)")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service().delete(id);
        return ResponseEntity.noContent().build();
    }
}
