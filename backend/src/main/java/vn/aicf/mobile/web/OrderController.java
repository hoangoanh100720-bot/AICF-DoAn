package vn.aicf.mobile.web;

import vn.aicf.mobile.web.dto.OrderDtos.VietQrResponse;
import vn.aicf.mobile.service.VietQrService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.service.OrderService;
import vn.aicf.mobile.web.dto.OrderDtos.AddItemsRequest;
import vn.aicf.mobile.web.dto.OrderDtos.CreateOrderRequest;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;
import vn.aicf.mobile.web.dto.OrderDtos.PayRequest;
import vn.aicf.mobile.web.dto.OrderDtos.UpdateStatusRequest;

import java.time.LocalDate;
import java.util.List;

/**
 * API ĐƠN HÀNG - bán hàng tại quán. Xem đơn: mọi người đã đăng nhập; gọi món / thêm / bớt: quyền ORDER;
 * thu tiền: quyền PAYMENT; Bắt đầu pha / Xong: quyền KITCHEN, hủy bill đã pha: ORDER_CANCEL (kiểm tra trong OrderService).
 * <pre>
 *   POST   /api/orders                      mở bill mới cho bàn / đơn mang đi          201
 *   GET    /api/orders/active               các bill đang mở (sơ đồ bàn, pha chế)
 *   GET    /api/orders?date=YYYY-MM-DD      mọi đơn trong 1 ngày (lịch sử)
 *   GET    /api/orders/{id}                 chi tiết 1 bill
 *   POST   /api/orders/{id}/items           khách gọi thêm món
 *   DELETE /api/orders/{id}/items/{itemId}  bớt món gọi nhầm (khi chưa pha)
 *   PATCH  /api/orders/{id}/status          Bắt đầu pha / Xong / Đã mang ra / Hủy
 *   POST   /api/orders/{id}/pay             thu tiền (tiền mặt tính tiền thối)
 *   GET    /api/orders/{id}/vietqr          mã VietQR chuyển khoản đúng số tiền của bill
 * </pre>
 * PATCH (sửa một phần) dùng cho thao tác chỉ đổi 1-2 trường của đơn, khác PUT (thay toàn bộ).
 */
@Tag(name = "06. Đơn hàng", description = "Gọi món tại bàn / mang đi, pha chế, phục vụ và thu tiền")
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    /** Gọi món / gọi thêm / bớt món cần quyền ORDER (tick ở màn Phân quyền). */
    private static final String ORDER = "hasAuthority('PERM_ORDER')";

    private final OrderService orders;
    private final VietQrService vietQr;

    public OrderController(OrderService orders, VietQrService vietQr) {
        this.orders = orders;
        this.vietQr = vietQr;
    }

    @PostMapping
    @PreAuthorize(ORDER)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Mở bill mới (giá do máy chủ tính)",
            description = "DINE_IN cần tableId; bàn đang có bill mở thì trả 409. Bill mới ở trạng thái NEW (chờ pha). "
                    + "Gửi lại cùng requestId thì trả bill đã mở lần trước (chống gửi trùng khi mạng chậm).")
    public OrderResponse create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateOrderRequest request) {
        return orders.create(me, request);
    }

    @GetMapping("/active")
    @Operation(summary = "Các bill đang mở (chưa hoàn tất / chưa hủy), gọi trước đứng trước")
    public List<OrderResponse> active() {
        return orders.openOrders();
    }

    @GetMapping
    @Operation(summary = "Mọi đơn trong 1 ngày, mặc định hôm nay (lịch sử)")
    public List<OrderResponse> ofDay(@Parameter(description = "Ngày dạng YYYY-MM-DD", example = "2026-10-25")
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return orders.ordersOfDay(date == null ? LocalDate.now() : date);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết 1 bill")
    public OrderResponse get(@PathVariable Long id) {
        return orders.get(id);
    }

    @PostMapping("/{id}/items")
    @PreAuthorize(ORDER)
    @Operation(summary = "Gọi thêm món vào bill đang mở",
            description = "Bill đã pha xong (READY / SERVED) sẽ quay về NEW để quầy pha chế thấy món mới; các món cũ giữ "
                    + "trạng thái riêng (items[].stage). Gửi lại cùng requestId thì không thêm lần 2.")
    public OrderResponse addItems(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                  @Valid @RequestBody AddItemsRequest request) {
        return orders.addItems(me, id, request);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @PreAuthorize(ORDER)
    @Operation(summary = "Bớt 1 món gọi nhầm (chỉ món chưa pha, bill còn NEW và chưa thu tiền)")
    public OrderResponse removeItem(@PathVariable Long id, @PathVariable Long itemId) {
        return orders.removeItem(id, itemId);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Đổi trạng thái: NEW → PREPARING → READY → SERVED, hoặc CANCELLED",
            description = "Hủy (CANCELLED) bắt buộc cancelReason. Nhân viên chỉ hủy được bill chưa có món nào pha; "
                    + "người có quyền ORDER_CANCEL hủy được mọi bill chưa thu tiền. PREPARING / READY cần quyền KITCHEN. "
                    + "Không chuyển tay sang COMPLETED: bill tự hoàn tất khi đã phục vụ và đã thu tiền.")
    public OrderResponse updateStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                      @Valid @RequestBody UpdateStatusRequest request) {
        return orders.updateStatus(me, id, request.status(), request.cancelReason());
    }

    @GetMapping("/{id}/vietqr")
    @Operation(summary = "Mã VietQR chuyển khoản đúng số tiền của bill (khách quét bằng app ngân hàng bất kỳ)",
            description = "Trả ảnh SVG + chuỗi dữ liệu. 409 nếu bill đã thu tiền / đã hủy, hoặc chủ quán chưa cài tài khoản nhận tiền.")
    public VietQrResponse vietQr(@PathVariable Long id) {
        return vietQr.forOrder(orders.get(id));
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAuthority('PERM_PAYMENT')")
    @Operation(summary = "Thu tiền bill (tiền mặt / chuyển khoản / ví điện tử) (quyền PAYMENT)",
            description = "Tiền mặt: gửi amountReceived để máy chủ tính changeAmount (tiền thối). Gửi expectedTotal = tổng đang "
                    + "hiện trên app: bill vừa bị thêm / bớt món thì trả 409. Thu tiền rồi thì không hủy được. "
                    + "Tiền mặt cần đang có ca mở (POST /api/shifts/open), chưa mở ca -> 409.")
    public OrderResponse pay(@PathVariable Long id, @Valid @RequestBody PayRequest request) {
        return orders.pay(id, request);
    }
}
