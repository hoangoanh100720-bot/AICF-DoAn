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

@Service
public class OrderService {

    private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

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

    // Kiểm tra requestId TRƯỚC luật "bàn đang có bill" để lần gửi lại của bàn vừa mở nhận đúng bill, không bị báo lỗi.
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

    @Transactional(readOnly = true)
    public List<OrderResponse> openOrders() {
        return orders.findByStatusInOrderByIdAsc(OPEN).stream().map(OrderResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> ordersOfDay(LocalDate day) {
        return orders.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByIdDesc(day.atStartOfDay(), day.plusDays(1).atStartOfDay())
                .stream().map(OrderResponse::of).toList();
    }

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
        o.getItems().remove(item);
        o.recalculateTotal();
        if (o.itemsAt(ItemStage.PENDING).isEmpty()) {
            o.setStatus(o.itemsAt(ItemStage.READY).isEmpty() ? OrderStatus.SERVED : OrderStatus.READY);
        }
        return OrderResponse.of(o);
    }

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
            inventory.deductForReadyOrder(o, me);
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
            shifts.requireOpenForCash();
        }
        o.setPaymentMethod(r.paymentMethod());
        o.setAmountReceived(r.paymentMethod() == PaymentMethod.CASH ? received : null);
        o.setPaid(true);
        o.setPaidAt(LocalDateTime.now());
        completeIfDone(o);
        return OrderResponse.of(o);
    }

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
        List<String> missing = inventory.missingIngredients(List.of(p.getId())).get(p.getId());
        if (missing != null) {
            throw ApiException.conflict("Món \"" + p.getName() + "\" đã hết (kho hết " + String.join(", ", missing) + ")");
        }
        ProductOptionService.Applied applied = options.resolve(p, ir.optionIds());
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName(p.getName());
        item.setUnitPrice(p.getPrice());
        item.setQuantity(ir.quantity());
        item.setNote(blankToNull(ir.note()));
        item.setOptionsText(applied.text());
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
