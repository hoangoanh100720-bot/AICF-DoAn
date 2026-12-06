package vn.aicf.mobile.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.CustomerOrder;
import vn.aicf.mobile.domain.DiningTable;
import vn.aicf.mobile.domain.ItemStage;
import vn.aicf.mobile.domain.OrderItem;
import vn.aicf.mobile.domain.OrderStatus;
import vn.aicf.mobile.domain.OrderType;
import vn.aicf.mobile.domain.PaymentMethod;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Product;
import vn.aicf.mobile.repository.DiningTableRepository;
import vn.aicf.mobile.repository.OrderRepository;
import vn.aicf.mobile.repository.ProductRepository;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.web.dto.OrderDtos.AddItemsRequest;
import vn.aicf.mobile.web.dto.OrderDtos.CreateOrderRequest;
import vn.aicf.mobile.web.dto.OrderDtos.ItemRequest;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;
import vn.aicf.mobile.web.dto.OrderDtos.PayRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * NGHIỆP VỤ ĐƠN HÀNG (bán hàng tại quán) - phần "lõi" của đồ án.
 *
 * <p>Luồng làm việc trong quán:
 * <ol>
 *   <li>Nhân viên chạm vào bàn trống trên sơ đồ bàn -> chọn món -> {@link #create} (bill ở trạng thái NEW).</li>
 *   <li>Khách gọi thêm -> {@link #addItems}; gọi nhầm -> {@link #removeItem} (chỉ món chưa pha).</li>
 *   <li>Pha chế bấm Bắt đầu / Xong, phục vụ bấm Đã mang ra -> {@link #updateStatus}. Bấm Xong thì các món chờ pha
 *       được ghi "đã pha xong" và kho tự trừ nguyên liệu theo công thức ({@link InventoryService#deductForReadyOrder}).</li>
 *   <li>Thu tiền -> {@link #pay}. Đã phục vụ + đã thu tiền = HOÀN TẤT, bàn trống trở lại.</li>
 * </ol>
 *
 * <p>Nguyên tắc:
 * <ul>
 *   <li>Giá lấy từ CSDL tại thời điểm gọi món, tổng tiền do backend tính ({@link CustomerOrder#recalculateTotal()}).</li>
 *   <li>Chuyển trạng thái theo luật trong {@link OrderStatus#canMoveTo}; mỗi bàn chỉ có 1 bill đang mở.</li>
 *   <li>Mỗi MÓN có trạng thái riêng ({@link ItemStage}): khách gọi thêm thì cả bill về "Chờ pha" nhưng các ly đã
 *       mang ra vẫn là "Đã mang ra" - quầy chỉ thấy món mới, không ai bớt được món đã pha.</li>
 *   <li>Hủy đơn bắt buộc có lý do. Nhân viên chỉ hủy được bill chưa có món nào pha;
 *       người có quyền ORDER_CANCEL (mặc định quản lý, chủ quán) hủy được mọi bill chưa thu tiền.</li>
 *   <li>Bắt đầu pha / Xong cần quyền KITCHEN (thu ngân, pha chế...); phục vụ chỉ bấm Đã mang ra.</li>
 *   <li>Mở bill / gọi thêm gửi kèm mã chống gửi trùng (requestId): mạng chậm, bấm gửi lại cùng mã thì không thêm lần 2.</li>
 *   <li>Thu tiền kèm tổng tiền app đang hiện (expectedTotal): bill vừa đổi thì từ chối, không thu thiếu.</li>
 *   <li>Mỗi thay đổi quan trọng gửi thông báo (trong app + FCM) qua {@link NotificationService}.</li>
 * </ul>
 */
@Service
public class OrderService {

    private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** Các trạng thái "đang mở" (bill chưa đóng): hiện trên sơ đồ bàn và màn pha chế. */
    public static final EnumSet<OrderStatus> OPEN =
            EnumSet.of(OrderStatus.NEW, OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.SERVED);

    private final OrderRepository orders;
    private final ProductRepository products;
    private final DiningTableRepository tables;
    private final UserRepository users;
    private final NotificationService notifications;
    private final InventoryService inventory;
    private final ProductOptionService options;
    private final ShiftService shifts;

    public OrderService(OrderRepository orders, ProductRepository products, DiningTableRepository tables,
                        UserRepository users, NotificationService notifications, InventoryService inventory,
                        ProductOptionService options, ShiftService shifts) {
        this.orders = orders;
        this.products = products;
        this.tables = tables;
        this.users = users;
        this.notifications = notifications;
        this.inventory = inventory;
        this.options = options;
        this.shifts = shifts;
    }

    /**
     * Mở bill mới. Toàn bộ chạy trong 1 giao dịch: lỗi ở bất kỳ món nào thì không lưu gì cả (tính nguyên tử).
     * Cùng requestId đã mở bill rồi (app gửi lại vì mạng chậm) -> trả bill đó, không mở bill thứ 2.
     * Kiểm tra mã TRƯỚC luật "bàn đang có bill" để lần gửi lại của bàn vừa mở nhận đúng bill, không bị báo lỗi.
     */
    @Transactional
    public OrderResponse create(AuthUser me, CreateOrderRequest r) {
        String requestId = blankToNull(r.requestId());
        if (requestId != null) {
            Optional<CustomerOrder> sent = orders.findByRequestId(requestId);
            if (sent.isPresent()) {
                return OrderResponse.of(sent.get());
            }
        }
        CustomerOrder o = new CustomerOrder();
        o.setCreatedBy(users.getReferenceById(me.id()));
        o.setOrderType(r.orderType());
        o.setNote(blankToNull(r.note()));
        o.setRequestId(requestId);

        // Đơn tại bàn phải chọn bàn đang dùng và bàn đó chưa có bill mở
        if (r.orderType() == OrderType.DINE_IN) {
            if (r.tableId() == null) {
                throw ApiException.badRequest("Đơn tại bàn cần chọn bàn");
            }
            DiningTable t = tables.findById(r.tableId())
                    .filter(DiningTable::isActive)
                    .orElseThrow(() -> ApiException.badRequest("Bàn đã chọn không tồn tại hoặc đang tạm ngưng"));
            if (orders.existsByTableIdAndStatusIn(t.getId(), OPEN)) {
                throw ApiException.conflict(t.getName() + " đang có bill, hãy thêm món vào bill đó");
            }
            o.setTable(t);
        }
        for (ItemRequest ir : r.items()) {
            o.addItem(newItem(ir));
        }
        o.recalculateTotal();

        // Mã đơn dựa trên id (luôn duy nhất, không bị trùng khi 2 người tạo cùng lúc):
        // lưu trước với mã tạm để SQLite cấp id, sau đó đổi thành mã đẹp DH<ngày>-<id>.
        o.setCode("TMP-" + UUID.randomUUID());
        orders.saveAndFlush(o);
        o.setCode("DH" + LocalDate.now().format(CODE_DATE) + "-" + String.format("%04d", o.getId()));

        notifications.notifyTeam(me.id(), "Đơn mới · " + where(o),
                o.itemCount() + " món: " + itemsText(o.getItems()), o.getId());
        return OrderResponse.of(o);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        return OrderResponse.of(find(id));
    }

    /** Bill đang mở (chưa hoàn tất / chưa hủy), gọi trước đứng trước. */
    @Transactional(readOnly = true)
    public List<OrderResponse> openOrders() {
        return orders.findByStatusInOrderByIdAsc(OPEN).stream().map(OrderResponse::of).toList();
    }

    /** Mọi đơn tạo trong 1 ngày (lịch sử). */
    @Transactional(readOnly = true)
    public List<OrderResponse> ordersOfDay(LocalDate day) {
        return orders.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByIdDesc(day.atStartOfDay(), day.plusDays(1).atStartOfDay())
                .stream().map(OrderResponse::of).toList();
    }

    /**
     * Khách gọi thêm món vào bill đang mở. Nếu đồ của bill đã pha xong (READY / SERVED) thì bill quay về
     * "Chờ pha" để quầy pha chế thấy có món mới; các món cũ vẫn giữ trạng thái riêng ("Đã mang ra"...).
     * Cùng requestId đã thêm rồi (app gửi lại vì mạng chậm) -> trả bill hiện tại, không thêm món lần 2.
     */
    @Transactional
    public OrderResponse addItems(AuthUser me, Long id, AddItemsRequest r) {
        CustomerOrder o = find(id);
        String requestId = blankToNull(r.requestId());
        if (requestId != null && o.getItems().stream().anyMatch(i -> requestId.equals(i.getRequestId()))) {
            return OrderResponse.of(o);
        }
        requireOpen(o);
        if (o.isPaid()) {
            throw ApiException.conflict("Đơn đã thu tiền, hãy mở bill mới cho món gọi thêm");
        }
        List<OrderItem> added = new ArrayList<>();
        for (ItemRequest ir : r.items()) {
            OrderItem item = newItem(ir);
            item.setRequestId(requestId);
            o.addItem(item);
            added.add(item);
        }
        o.recalculateTotal();
        if (o.getStatus() == OrderStatus.READY || o.getStatus() == OrderStatus.SERVED) {
            o.setStatus(OrderStatus.NEW);
        }
        notifications.notifyTeam(me.id(), "Gọi thêm · " + where(o), itemsText(added), o.getId());
        return OrderResponse.of(o);
    }

    /**
     * Bớt 1 dòng món gọi nhầm: chỉ món CHƯA PHA, khi bill còn "Chờ pha" và chưa thu tiền; bill phải còn ít nhất 1 món.
     * Món đã pha xong / đã mang ra thì không bớt được (đồ đã làm, kho đã trừ) - quản lý hủy cả bill nếu thật sự cần.
     */
    @Transactional
    public OrderResponse removeItem(Long orderId, Long itemId) {
        CustomerOrder o = find(orderId);
        if (o.getStatus() != OrderStatus.NEW || o.isPaid()) {
            throw ApiException.conflict("Chỉ bớt được món khi đơn còn \"Chờ pha\" và chưa thu tiền");
        }
        OrderItem item = o.getItems().stream().filter(i -> i.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Đơn không có món #" + itemId));
        if (item.isMade()) {
            throw ApiException.conflict("\"" + item.getProductName() + "\" "
                    + (item.stage() == ItemStage.SERVED ? "đã mang ra cho khách" : "đã pha xong")
                    + ", không bớt được. Chỉ bớt được món chưa pha.");
        }
        if (o.getItems().size() == 1) {
            throw ApiException.conflict("Đơn chỉ còn 1 món - hãy hủy đơn thay vì bớt món");
        }
        o.getItems().remove(item);   // orphanRemoval: dòng món bị xóa khỏi CSDL
        o.recalculateTotal();
        // Vừa bớt món chờ pha cuối cùng (các món còn lại đều đã pha): bill về lại đúng chỗ của các món còn lại
        if (o.itemsAt(ItemStage.PENDING).isEmpty()) {
            o.setStatus(o.itemsAt(ItemStage.READY).isEmpty() ? OrderStatus.SERVED : OrderStatus.READY);
        }
        return OrderResponse.of(o);
    }

    /**
     * Đổi trạng thái theo đúng luật. Hủy đơn: bắt buộc lý do; nhân viên chỉ khi bill chưa có món nào pha,
     * quản lý thì mọi đơn chưa thu tiền.
     * Xong (READY): các món chờ pha được ghi made_at + trừ kho. Đã mang ra (SERVED): các món đã xong được ghi served_at.
     */
    @Transactional
    public OrderResponse updateStatus(AuthUser me, Long id, OrderStatus target, String cancelReason) {
        CustomerOrder o = find(id);
        OrderStatus current = o.getStatus();
        if (target == OrderStatus.COMPLETED) {
            throw ApiException.badRequest("Đơn tự hoàn tất khi đã phục vụ và đã thanh toán (POST /api/orders/{id}/pay)");
        }
        if (!current.canMoveTo(target)) {
            throw ApiException.conflict("Không thể chuyển đơn từ \"" + current.label() + "\" sang \"" + target.label() + "\"");
        }
        // Quầy pha chế: chỉ người có quyền KITCHEN bấm Bắt đầu / Xong (Xong là lúc trừ kho, không để ai cũng bấm)
        if ((target == OrderStatus.PREPARING || target == OrderStatus.READY) && !me.can(Perm.KITCHEN)) {
            throw ApiException.forbidden("Chỉ người có quyền Pha chế mới bấm Bắt đầu / Xong");
        }
        if (target == OrderStatus.CANCELLED) {
            if (o.isPaid()) {
                throw ApiException.conflict("Đơn đã thu tiền, không hủy được");
            }
            if (!me.can(Perm.ORDER_CANCEL) && (current != OrderStatus.NEW || o.hasMadeItems())) {
                throw ApiException.forbidden(current == OrderStatus.NEW
                        ? "Bill có món đã pha / đã mang ra, chỉ quản lý hoặc chủ quán được hủy. Món gọi thêm chưa pha thì bớt từng món."
                        : "Đồ đã pha, chỉ quản lý hoặc chủ quán được hủy đơn này");
            }
            String reason = blankToNull(cancelReason);
            if (reason == null) {
                throw ApiException.badRequest("Hủy đơn cần ghi lý do (vd. Khách đổi ý, Gọi nhầm món)");
            }
            o.setCancelReason(reason);
        }
        LocalDateTime now = LocalDateTime.now();
        List<OrderItem> justMade = target == OrderStatus.READY ? o.itemsAt(ItemStage.PENDING) : List.of();
        justMade.forEach(i -> i.setMadeAt(now));
        if (target == OrderStatus.SERVED) {
            o.itemsAt(ItemStage.READY).forEach(i -> i.setServedAt(now));
        }
        o.setStatus(target);
        completeIfDone(o);
        if (target == OrderStatus.READY) {
            inventory.deductForReadyOrder(o, me);   // pha xong -> trừ kho theo công thức (mỗi món 1 lần)
        }

        if (target == OrderStatus.READY && !justMade.isEmpty() && !o.getCreatedBy().getId().equals(me.id())) {
            notifications.notifyUsers(List.of(o.getCreatedBy().getId()), where(o) + " đã xong",
                    "Mang ra cho khách: " + itemsText(justMade), o.getId());
        } else if (target == OrderStatus.CANCELLED) {
            notifications.notifyManagers(me.id(), "Đơn " + o.getCode() + " đã hủy",
                    where(o) + " · " + o.getCancelReason() + " (" + me.fullName() + ")", o.getId());
        }
        return OrderResponse.of(o);
    }

    /**
     * Thu tiền. Tiền mặt có thể nhập tiền khách đưa để app hiện tiền thối (phải >= tổng bill).
     * Bill đã phục vụ thì hoàn tất luôn; chưa phục vụ (vd. đơn mang đi trả trước) thì vẫn mở tới khi giao đồ.
     * expectedTotal (tổng app đang hiện, cũng là số tiền trong mã VietQR) khác tổng hiện tại -> 409:
     * trong lúc mở màn Thu tiền có người thêm / bớt món, thu theo số cũ là thu thiếu / thừa.
     * Tiền mặt cần đang có ca mở ({@link ShiftService#requireOpenForCash()}), chưa mở ca -> 409.
     */
    @Transactional
    public OrderResponse pay(Long id, PayRequest r) {
        CustomerOrder o = find(id);
        requireOpen(o);
        if (o.isPaid()) {
            throw ApiException.conflict("Đơn " + o.getCode() + " đã thu tiền rồi");
        }
        if (r.expectedTotal() != null && r.expectedTotal() != o.getTotalAmount()) {
            throw ApiException.conflict("Bill vừa thay đổi: tổng bây giờ là " + money(o.getTotalAmount())
                    + " (màn hình đang là " + money(r.expectedTotal()) + "). Mở lại Thu tiền để thu đúng số tiền.");
        }
        Long received = r.amountReceived();
        if (received != null && r.paymentMethod() == PaymentMethod.CASH && received < o.getTotalAmount()) {
            throw ApiException.badRequest("Tiền khách đưa chưa đủ (thiếu " + money(o.getTotalAmount() - received) + ")");
        }
        if (r.paymentMethod() == PaymentMethod.CASH) {
            shifts.requireOpenForCash();   // nối khối Ca & két: tiền mặt phải vào két của 1 ca đang mở
        }
        o.setPaymentMethod(r.paymentMethod());
        o.setAmountReceived(r.paymentMethod() == PaymentMethod.CASH ? received : null);
        o.setPaid(true);
        o.setPaidAt(LocalDateTime.now());
        completeIfDone(o);
        return OrderResponse.of(o);
    }

    /**
     * Tiền chuyển khoản ĐÃ VỀ tài khoản quán (SePay báo, xem {@link SePayService}) -> tự ghi "đã thu" bằng Chuyển khoản,
     * nhân viên không phải bấm xác nhận. Bill đã thu / đã đóng thì bỏ qua (SePay gửi lại 1 giao dịch cũng chỉ ghi 1 lần).
     * Chuyển THIẾU tiền thì không ghi đã thu, báo chủ quán / quản lý để thu thêm.
     *
     * @param amount  số tiền khách chuyển
     * @param bankRef mã giao dịch ngân hàng (để đối chiếu sao kê)
     * @return true nếu lần này bill được ghi đã thu
     */
    @Transactional
    public boolean confirmTransfer(Long id, long amount, String bankRef) {
        CustomerOrder o = find(id);
        if (o.isPaid() || o.getStatus().isFinal()) {
            return false;
        }
        String ref = bankRef == null || bankRef.isBlank() ? "" : " · mã GD " + bankRef;
        if (amount < o.getTotalAmount()) {
            notifications.notifyManagers(null, "Chuyển khoản THIẾU · " + where(o),
                    "Nhận " + money(amount) + " / bill " + money(o.getTotalAmount()) + ref + ". Kiểm tra và thu thêm.", o.getId());
            return false;
        }
        o.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        o.setAmountReceived(null);
        o.setPaid(true);
        o.setPaidAt(LocalDateTime.now());
        completeIfDone(o);
        notifications.notifyTeam(null, "Đã nhận chuyển khoản · " + where(o), money(amount) + " · " + o.getCode() + ref, o.getId());
        return true;
    }

    // ============================== Hàm phụ ==============================

    /** Đã phục vụ + đã thu tiền -> hoàn tất (bàn trống trở lại). */
    private static void completeIfDone(CustomerOrder o) {
        if (o.isPaid() && o.getStatus() == OrderStatus.SERVED) {
            o.setStatus(OrderStatus.COMPLETED);
        }
    }

    private OrderItem newItem(ItemRequest ir) {
        Product p = products.findById(ir.productId())
                .orElseThrow(() -> ApiException.badRequest("Món #" + ir.productId() + " không còn trong thực đơn"));
        if (!p.isAvailable()) {
            throw ApiException.conflict("Món \"" + p.getName() + "\" đang tạm hết");
        }
        // Tùy chọn (size, topping): kiểm tra áp đúng danh mục, còn bán, nhóm "chọn 1" chỉ 1 lựa chọn; giá do máy chủ tính
        ProductOptionService.Applied applied = options.resolve(p, ir.optionIds());
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName(p.getName());   // chụp lại tên + giá tại thời điểm gọi món
        item.setUnitPrice(p.getPrice());
        item.setQuantity(ir.quantity());
        item.setNote(blankToNull(ir.note()));
        item.setOptionsText(applied.text());   // chụp lại tên + giá tùy chọn lúc gọi
        item.setOptionsPrice(applied.price());
        item.getOptionIds().addAll(applied.ids());
        return item;
    }

    private static void requireOpen(CustomerOrder o) {
        if (o.getStatus().isFinal()) {
            throw ApiException.conflict("Đơn " + o.getCode() + " đã " + o.getStatus().label().toLowerCase());
        }
    }

    private CustomerOrder find(Long id) {
        return orders.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn #" + id));
    }

    /** "Bàn 02" hoặc "Mang đi DH...-0007". */
    private static String where(CustomerOrder o) {
        return o.getTable() != null ? o.getTable().getName() : "Mang đi " + o.getCode();
    }

    private static String itemsText(List<OrderItem> items) {
        return String.join(", ", items.stream().map(OrderItem::describe).toList());
    }

    static String money(long amount) {
        return String.format("%,d", amount).replace(',', '.') + " đ";
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
