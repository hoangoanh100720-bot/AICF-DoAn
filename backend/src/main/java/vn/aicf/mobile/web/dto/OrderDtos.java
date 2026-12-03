package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.aicf.mobile.domain.CustomerOrder;
import vn.aicf.mobile.domain.ItemStage;
import vn.aicf.mobile.domain.OrderItem;
import vn.aicf.mobile.domain.OrderStatus;
import vn.aicf.mobile.domain.OrderType;
import vn.aicf.mobile.domain.PaymentMethod;

import java.time.LocalDateTime;
import java.util.List;

/** DTO cho nhóm API đơn hàng /api/orders. */
public final class OrderDtos {

    private OrderDtos() {
    }

    /**
     * POST /api/orders - nhân viên mở bill cho 1 bàn (hoặc đơn mang đi). Ví dụ JSON:
     * <pre>
     * {
     *   "orderType": "DINE_IN", "tableId": 2, "note": "Khách quen",
     *   "items": [ { "productId": 1, "quantity": 2, "note": "ít đá" }, { "productId": 5, "quantity": 1 } ]
     * }
     * </pre>
     * Chỉ gửi id món và số lượng; GIÁ do backend tự lấy từ CSDL (không tin giá app gửi lên).
     * requestId: mã ngẫu nhiên app tạo cho phiếu gọi món; gửi lại cùng mã (mạng chậm, bấm lại) thì
     * máy chủ trả bill đã mở lần trước thay vì mở bill thứ 2.
     */
    public record CreateOrderRequest(
            @Schema(example = "DINE_IN") @NotNull(message = "chọn tại bàn hoặc mang đi") OrderType orderType,
            @Schema(example = "2", description = "Bắt buộc khi DINE_IN") Long tableId,
            @Size(max = 500) String note,
            @NotEmpty(message = "chưa chọn món nào") @Size(max = 50) List<@Valid ItemRequest> items,
            @Schema(example = "6f1c2e0a-5b7d-4c1e-9a43-2d8f0b6e7a11", description = "Mã chống gửi trùng (nên gửi)")
            @Size(max = 64, message = "tối đa 64 ký tự") String requestId) {
    }

    /** POST /api/orders/{id}/items - khách gọi thêm món vào bill đang mở. requestId: như khi mở bill. */
    public record AddItemsRequest(
            @NotEmpty(message = "chưa chọn món nào") @Size(max = 50) List<@Valid ItemRequest> items,
            @Schema(example = "0b9d7c3e-1f2a-4e5b-8c6d-7e8f9a0b1c2d", description = "Mã chống gửi trùng (nên gửi)")
            @Size(max = 64, message = "tối đa 64 ký tự") String requestId) {
    }

    /** 1 món gọi. optionIds: tùy chọn đã chọn (size, topping - GET /api/product-options); giá do máy chủ tính. */
    public record ItemRequest(
            @Schema(example = "1") @NotNull(message = "thiếu id món") Long productId,
            @Schema(example = "2") @Min(value = 1, message = "ít nhất 1") @Max(value = 99, message = "tối đa 99") int quantity,
            @Schema(example = "ít đá") @Size(max = 200) String note,
            @Schema(example = "[4, 5]", description = "Mã tùy chọn (size, topping) đã chọn; bỏ trống = không có")
            @Size(max = 10, message = "tối đa 10 tùy chọn") List<@NotNull Long> optionIds) {
    }

    /** PATCH /api/orders/{id}/status - pha chế / phục vụ đổi trạng thái, hoặc hủy đơn (kèm lý do). */
    public record UpdateStatusRequest(
            @Schema(example = "PREPARING", description = "PREPARING | READY | SERVED | CANCELLED")
            @NotNull(message = "chọn trạng thái") OrderStatus status,
            @Schema(example = "Khách đổi ý", description = "Lý do hủy - BẮT BUỘC khi status = CANCELLED")
            @Size(max = 200, message = "tối đa 200 ký tự") String cancelReason) {
    }

    /**
     * POST /api/orders/{id}/pay - thu tiền.
     * expectedTotal: tổng tiền nhân viên đang thấy trên màn Thu tiền (cũng là số tiền trong mã VietQR).
     * Trong lúc đó người khác thêm / bớt món thì tổng trên máy chủ đã khác -> 409, không ghi "đã thu đủ" sai số tiền.
     */
    public record PayRequest(
            @Schema(example = "CASH") @NotNull(message = "chọn cách thanh toán") PaymentMethod paymentMethod,
            @Schema(example = "200000", description = "Tiền mặt khách đưa (để tính tiền thối); bỏ trống = đưa đủ")
            @Min(value = 0, message = "không được âm") Long amountReceived,
            @Schema(example = "103000", description = "Tổng tiền app đang hiện; khác tổng trên máy chủ thì trả 409 (nên gửi)")
            @Min(value = 0, message = "không được âm") Long expectedTotal) {
    }

    /**
     * GET /api/orders/{id}/vietqr - mã VietQR chuyển khoản đúng số tiền của bill.
     *
     * @param content nội dung chuyển khoản (mã đơn, không dấu) - đối chiếu khi tiền về
     * @param payload chuỗi dữ liệu trong mã QR (chuẩn EMVCo / NAPAS)
     * @param svg     ảnh mã QR dạng SVG, app hiện thẳng
     */
    public record VietQrResponse(Long orderId, String orderCode, long amount, String bankBin, String bankName,
                                 String accountNo, String accountName, String content, String payload, String svg) {
    }

    /**
     * Một dòng món trong bill.
     *
     * @param unitPrice    giá món lúc gọi (chưa gồm tùy chọn)
     * @param optionsText  tùy chọn đã chọn, vd "Size L, Trân châu đường đen" (null = không có)
     * @param optionsPrice giá tùy chọn của 1 phần
     * @param lineTotal    thành tiền = (unitPrice + optionsPrice) x quantity
     * @param stage        món đang ở đâu: PENDING (chờ pha) | READY (xong, chờ mang ra) | SERVED (đã mang ra)
     * @param stageLabel   chữ tiếng Việt của stage
     * @param madeAt       lúc quầy bấm Xong (null = chưa)
     * @param servedAt     lúc mang ra (null = chưa)
     */
    public record ItemResponse(Long id, Long productId, String productName, long unitPrice, int quantity,
                               String optionsText, long optionsPrice, List<Long> optionIds,
                               long lineTotal, String note, ItemStage stage, String stageLabel,
                               LocalDateTime madeAt, LocalDateTime servedAt) {

        static ItemResponse of(OrderItem i) {
            ItemStage stage = i.stage();
            return new ItemResponse(i.getId(), i.getProduct() == null ? null : i.getProduct().getId(),
                    i.getProductName(), i.getUnitPrice(), i.getQuantity(),
                    i.getOptionsText(), i.getOptionsPrice(), List.copyOf(i.getOptionIds()),
                    i.lineTotal(), i.getNote(), stage, stage.label(), i.getMadeAt(), i.getServedAt());
        }
    }

    /**
     * Một đơn (bill) trả về cho app.
     *
     * @param createdByName tên nhân viên mở bill
     * @param itemCount     tổng số ly / phần
     * @param changeAmount  tiền thối cho khách (khi trả tiền mặt và có nhập tiền khách đưa)
     */
    public record OrderResponse(Long id, String code, Long createdById, String createdByName,
                                Long tableId, String tableName, String tableArea,
                                OrderType orderType, OrderStatus status, String statusLabel,
                                long totalAmount, int itemCount,
                                PaymentMethod paymentMethod, boolean paid, LocalDateTime paidAt,
                                Long amountReceived, Long changeAmount,
                                String note, String cancelReason,
                                List<ItemResponse> items, LocalDateTime createdAt, LocalDateTime updatedAt) {

        /** Đổi Entity -> DTO. Phải gọi TRONG giao dịch vì đụng tới các quan hệ LAZY (createdBy, table, items). */
        public static OrderResponse of(CustomerOrder o) {
            Long change = o.getAmountReceived() == null ? null : o.getAmountReceived() - o.getTotalAmount();
            return new OrderResponse(o.getId(), o.getCode(), o.getCreatedBy().getId(), o.getCreatedBy().getFullName(),
                    o.getTable() == null ? null : o.getTable().getId(),
                    o.getTable() == null ? null : o.getTable().getName(),
                    o.getTable() == null ? null : o.getTable().getArea(),
                    o.getOrderType(), o.getStatus(), o.getStatus().label(), o.getTotalAmount(), o.itemCount(),
                    o.getPaymentMethod(), o.isPaid(), o.getPaidAt(), o.getAmountReceived(), change,
                    o.getNote(), o.getCancelReason(),
                    o.getItems().stream().map(ItemResponse::of).toList(), o.getCreatedAt(), o.getUpdatedAt());
        }
    }
}
