package vn.aicf.mobile.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.common.CrudService;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.CustomerOrder;
import vn.aicf.mobile.domain.Ingredient;
import vn.aicf.mobile.domain.OrderItem;
import vn.aicf.mobile.domain.Product;
import vn.aicf.mobile.domain.ProductOption;
import vn.aicf.mobile.domain.RecipeItem;
import vn.aicf.mobile.domain.StockMovement;
import vn.aicf.mobile.domain.StockMovement.Reason;
import vn.aicf.mobile.repository.IngredientRepository;
import vn.aicf.mobile.repository.ProductOptionRepository;
import vn.aicf.mobile.repository.ProductRepository;
import vn.aicf.mobile.repository.RecipeItemRepository;
import vn.aicf.mobile.repository.StockMovementRepository;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.web.dto.InventoryDtos.Forecast;
import vn.aicf.mobile.web.dto.InventoryDtos.ForecastItem;
import vn.aicf.mobile.web.dto.InventoryDtos.IngredientRequest;
import vn.aicf.mobile.web.dto.InventoryDtos.IngredientResponse;
import vn.aicf.mobile.web.dto.InventoryDtos.MovementResponse;
import vn.aicf.mobile.web.dto.InventoryDtos.RecipeLine;
import vn.aicf.mobile.web.dto.InventoryDtos.RecipeLineRequest;
import vn.aicf.mobile.web.dto.InventoryDtos.RecipeResponse;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * KHO NGUYÊN LIỆU - tồn kho, công thức món, tự trừ kho khi pha xong, gợi ý nhập hàng.
 *
 * <p>Luồng:
 * <ol>
 *   <li>Chủ quán / quản lý khai báo nguyên liệu (CRUD - kế thừa {@link CrudService}) và công thức từng món
 *       ({@link #setRecipe}: 1 ly Cà phê sữa đá = 25 g cà phê + 30 ml sữa đặc).</li>
 *   <li>Quầy pha chế bấm "Xong" (đơn chuyển sang READY) -> {@link OrderService} gọi {@link #deductForReadyOrder}:
 *       trừ kho theo công thức x số lượng, cộng nguyên liệu của topping đã chọn (vd trân châu 30 g / phần),
 *       mỗi món chỉ trừ 1 lần (ghi order_item_id vào lịch sử).</li>
 *   <li>Tồn kho xuống dưới ngưỡng -> thông báo cho chủ quán / quản lý (trong app + thông báo đẩy).</li>
 *   <li>{@link #forecast}: lượng dùng 7 ngày qua -> còn dùng được mấy ngày, nên nhập bao nhiêu.
 *       Trợ lý AI dùng hàm này (công cụ get_inventory) để trả lời "nên nhập hàng gì?".</li>
 * </ol>
 * Không chặn bán khi thiếu nguyên liệu (số liệu kho có thể lệch thực tế): tồn kho được phép âm và app nhắc kiểm kho.
 */
@Service
public class InventoryService extends CrudService<Ingredient, IngredientRequest, IngredientResponse> {

    /** Số ngày lấy lượng dùng làm cơ sở dự báo, và số ngày muốn đủ dùng sau khi nhập. */
    public static final int FORECAST_DAYS = 7;

    private final IngredientRepository ingredients;
    private final RecipeItemRepository recipes;
    private final StockMovementRepository movements;
    private final ProductRepository products;
    private final UserRepository users;
    private final NotificationService notifications;
    private final ProductOptionRepository options;

    public InventoryService(IngredientRepository ingredients, RecipeItemRepository recipes, StockMovementRepository movements,
                            ProductRepository products, UserRepository users, NotificationService notifications,
                            ProductOptionRepository options) {
        super(ingredients);
        this.ingredients = ingredients;
        this.recipes = recipes;
        this.movements = movements;
        this.products = products;
        this.users = users;
        this.notifications = notifications;
        this.options = options;
    }

    // ============================== CRUD nguyên liệu ==============================

    @Override
    protected String resourceName() {
        return "nguyên liệu";
    }

    @Override
    protected Ingredient newEntity() {
        return new Ingredient();
    }

    @Override
    protected Sort defaultSort() {
        return Sort.by("name");
    }

    @Override
    protected void validate(IngredientRequest r, Ingredient existing) {
        String name = r.name().trim();
        boolean duplicated = existing == null
                ? ingredients.existsByNameIgnoreCase(name)
                : ingredients.existsByNameIgnoreCaseAndIdNot(name, existing.getId());
        if (duplicated) {
            throw ApiException.conflict("Đã có nguyên liệu tên \"" + name + "\"");
        }
    }

    @Override
    protected void apply(IngredientRequest r, Ingredient i) {
        i.setName(r.name().trim());
        i.setUnit(r.unit().trim());
        i.setMinStock(r.minStock());
        if (i.getId() == null) {   // chỉ khi thêm mới: tồn kho ban đầu
            i.setStock(r.stock() == null ? 0 : r.stock());
        }
    }

    /**
     * Không xóa nguyên liệu đang có trong công thức, và không xóa nguyên liệu ĐÃ CÓ LỊCH SỬ KHO:
     * xóa đi thì mất luôn các dòng nhập / xuất cũ (khóa ngoại CASCADE), dự báo nhập hàng và Trợ lý AI tính sai.
     */
    @Override
    protected void beforeDelete(Ingredient i) {
        long used = recipes.countByIngredientId(i.getId());
        if (used > 0) {
            throw ApiException.conflict("\"" + i.getName() + "\" đang có trong công thức của " + used + " món, hãy bỏ khỏi công thức trước");
        }
        long toppings = options.countByIngredientId(i.getId());
        if (toppings > 0) {
            throw ApiException.conflict("\"" + i.getName() + "\" đang được " + toppings + " tùy chọn (topping, size) trừ kho, "
                    + "hãy bỏ nguyên liệu khỏi tùy chọn trước");
        }
        long history = movements.countByIngredientId(i.getId());
        if (history > 0) {
            throw ApiException.conflict("\"" + i.getName() + "\" đã có " + history + " lần nhập / xuất trong lịch sử kho, "
                    + "không xóa được để giữ số liệu báo cáo và gợi ý nhập hàng. Không dùng nữa thì đặt mức tối thiểu = 0.");
        }
    }

    @Override
    protected IngredientResponse toResponse(Ingredient i) {
        return toResponse(i, recipes.countByIngredientId(i.getId()));
    }

    /** Danh sách: đếm số món dùng mỗi nguyên liệu bằng 1 câu truy vấn (không lặp từng dòng). */
    @Override
    @Transactional(readOnly = true)
    public List<IngredientResponse> findAll() {
        Map<Long, Long> usedIn = new HashMap<>();
        for (Object[] row : recipes.countByIngredient()) {
            usedIn.put((Long) row[0], (Long) row[1]);
        }
        return ingredients.findAll(defaultSort()).stream()
                .map(i -> toResponse(i, usedIn.getOrDefault(i.getId(), 0L))).toList();
    }

    private static IngredientResponse toResponse(Ingredient i, long usedIn) {
        return new IngredientResponse(i.getId(), i.getName(), i.getUnit(), round(i.getStock()), round(i.getMinStock()), i.isLow(), usedIn);
    }

    // ============================== Nhập hàng / kiểm kho / lịch sử ==============================

    /** Nhập thêm hàng: tồn kho + quantity. */
    @Transactional
    public IngredientResponse importStock(AuthUser me, Long id, double quantity, String note) {
        Ingredient i = getEntity(id);
        change(i, quantity, Reason.IMPORT, null, null, note, me);
        return toResponse(i);
    }

    /** Kiểm kho: đặt tồn kho = số đếm thực tế, ghi lại chênh lệch (hao hụt, đổ vỡ, nhập sai...). */
    @Transactional
    public IngredientResponse adjustStock(AuthUser me, Long id, double actual, String note) {
        Ingredient i = getEntity(id);
        double diff = actual - i.getStock();
        if (Math.abs(diff) < 1e-9) {
            throw ApiException.badRequest("Số thực tế bằng tồn kho hiện tại, không có gì thay đổi");
        }
        change(i, diff, Reason.ADJUST, null, null, note == null || note.isBlank() ? "Kiểm kho" : note, me);
        return toResponse(i);
    }

    /** Lịch sử kho mới nhất trước (ingredientId null = mọi nguyên liệu). */
    @Transactional(readOnly = true)
    public List<MovementResponse> movements(Long ingredientId, int limit) {
        return movements.latest(ingredientId, PageRequest.of(0, Math.clamp(limit, 1, 200))).stream().map(m -> new MovementResponse(
                m.getId(), m.getIngredient().getId(), m.getIngredient().getName(), m.getIngredient().getUnit(), round(m.getChangeQty()),
                m.getReason().name(), m.getReason().label(), round(m.getStockAfter()), m.getOrderCode(), m.getNote(),
                m.getCreatedBy() == null ? null : m.getCreatedBy().getFullName(), m.getCreatedAt())).toList();
    }

    // ============================== Công thức món ==============================

    @Transactional(readOnly = true)
    public RecipeResponse recipe(Long productId) {
        Product p = products.findById(productId).orElseThrow(() -> ApiException.notFound("Không tìm thấy món #" + productId));
        List<RecipeLine> lines = recipes.findWithIngredient(List.of(productId)).stream()
                .sorted(Comparator.comparing(r -> r.getIngredient().getName()))
                .map(r -> new RecipeLine(r.getIngredient().getId(), r.getIngredient().getName(), r.getIngredient().getUnit(), round(r.getQuantity())))
                .toList();
        return new RecipeResponse(p.getId(), p.getName(), lines);
    }

    /** Thay toàn bộ công thức của 1 món. Mỗi nguyên liệu chỉ được có 1 dòng. */
    @Transactional
    public RecipeResponse setRecipe(Long productId, List<RecipeLineRequest> lines) {
        Product p = products.findById(productId).orElseThrow(() -> ApiException.notFound("Không tìm thấy món #" + productId));
        Set<Long> seen = new HashSet<>();
        for (RecipeLineRequest l : lines) {
            if (!seen.add(l.ingredientId())) {
                throw ApiException.badRequest("Mỗi nguyên liệu chỉ nhập 1 dòng trong công thức");
            }
        }
        recipes.deleteByProduct(productId);
        recipes.flush();
        for (RecipeLineRequest l : lines) {
            RecipeItem r = new RecipeItem();
            r.setProduct(p);
            r.setIngredient(getEntity(l.ingredientId()));
            r.setQuantity(l.quantity());
            recipes.save(r);
        }
        return recipe(productId);
    }

    // ============================== Trừ kho khi pha xong ==============================

    /**
     * Đơn vừa chuyển sang READY (quầy pha xong): trừ kho cho các món CHƯA bị trừ (món gọi thêm sau cũng được trừ
     * khi pha xong lần sau). Chạy trong giao dịch của {@link OrderService#updateStatus}.
     * Nguyên liệu nào vừa xuống dưới ngưỡng -> báo cho chủ quán / quản lý.
     */
    @Transactional
    public void deductForReadyOrder(CustomerOrder o, AuthUser by) {
        List<OrderItem> items = o.getItems().stream().filter(i -> i.getId() != null && i.getProduct() != null).toList();
        if (items.isEmpty()) {
            return;
        }
        Set<Long> done = new HashSet<>(movements.deductedItemIds(items.stream().map(OrderItem::getId).toList()));
        List<OrderItem> todo = items.stream().filter(i -> !done.contains(i.getId())).toList();
        if (todo.isEmpty()) {
            return;
        }
        Map<Long, List<RecipeItem>> recipeOf = new HashMap<>();
        for (RecipeItem r : recipes.findWithIngredient(todo.stream().map(i -> i.getProduct().getId()).distinct().toList())) {
            recipeOf.computeIfAbsent(r.getProduct().getId(), k -> new ArrayList<>()).add(r);
        }
        // Tùy chọn có trừ kho (topping trân châu 30 g / phần...) của các món này - đọc 1 lần
        Set<Long> optionIds = new HashSet<>();
        todo.forEach(i -> optionIds.addAll(i.getOptionIds()));
        Map<Long, ProductOption> optionById = new HashMap<>();
        if (!optionIds.isEmpty()) {
            options.findWithRefs(optionIds).forEach(op -> optionById.put(op.getId(), op));
        }
        Map<Long, Ingredient> becameLow = new LinkedHashMap<>();
        for (OrderItem item : todo) {
            for (RecipeItem r : recipeOf.getOrDefault(item.getProduct().getId(), List.of())) {
                deduct(r.getIngredient(), r.getQuantity() * item.getQuantity(), item, o, item.describe(), by, becameLow);
            }
            for (Long optionId : item.getOptionIds()) {
                ProductOption op = optionById.get(optionId);
                if (op != null && op.getIngredient() != null && op.getIngredientQty() != null) {
                    deduct(op.getIngredient(), op.getIngredientQty() * item.getQuantity(), item, o,
                            item.getQuantity() + " " + item.getProductName() + " · " + op.getName(), by, becameLow);
                }
            }
        }
        if (!becameLow.isEmpty()) {
            String list = String.join(", ", becameLow.values().stream()
                    .map(i -> i.getName() + " còn " + fmt(i.getStock()) + " " + i.getUnit()).toList());
            notifications.notifyManagers(null, "Nguyên liệu sắp hết", list + ". Vào Kho nguyên liệu để nhập thêm.", null);
        }
    }

    /** Trừ kho khi pha xong (lý do SALE, gắn món); nguyên liệu vừa xuống dưới ngưỡng thì ghi vào becameLow để báo. */
    private void deduct(Ingredient ing, double qty, OrderItem item, CustomerOrder o, String note, AuthUser by,
                        Map<Long, Ingredient> becameLow) {
        boolean wasLow = ing.isLow();
        change(ing, -qty, Reason.SALE, item.getId(), o.getCode(), note, by);
        if (!wasLow && ing.isLow()) {
            becameLow.put(ing.getId(), ing);
        }
    }

    /** Đổi tồn kho + ghi 1 dòng lịch sử. */
    private void change(Ingredient i, double delta, Reason reason, Long orderItemId, String orderCode, String note, AuthUser by) {
        i.setStock(round(i.getStock() + delta));
        ingredients.save(i);
        StockMovement m = new StockMovement();
        m.setIngredient(i);
        m.setChangeQty(round(delta));
        m.setReason(reason);
        m.setOrderItemId(orderItemId);
        m.setOrderCode(orderCode);
        m.setNote(note == null || note.isBlank() ? null : note.trim());
        m.setCreatedBy(by == null ? null : users.getReferenceById(by.id()));
        m.setStockAfter(i.getStock());
        movements.save(m);
    }

    // ============================== Dự báo & gợi ý nhập hàng ==============================

    /**
     * Mỗi nguyên liệu: dùng bao nhiêu trong 7 ngày qua -> trung bình / ngày -> còn đủ mấy ngày ->
     * nên nhập bao nhiêu để đủ dùng 7 ngày tới mà vẫn giữ trên ngưỡng tối thiểu.
     * Chưa có dữ liệu bán: chỉ gợi ý nhập khi đã dưới ngưỡng (nhập lên gấp đôi ngưỡng).
     */
    @Transactional(readOnly = true)
    public Forecast forecast() {
        Map<Long, Double> used = new HashMap<>();
        for (Object[] row : movements.usageSince(LocalDateTime.now().minusDays(FORECAST_DAYS))) {
            used.put((Long) row[0], ((Number) row[1]).doubleValue());
        }
        List<ForecastItem> items = new ArrayList<>();
        for (Ingredient i : ingredients.findAll(defaultSort())) {
            double u = used.getOrDefault(i.getId(), 0.0);
            double avg = u / FORECAST_DAYS;
            Double daysLeft = avg > 0 ? round(Math.max(0, i.getStock()) / avg) : null;
            double need = avg > 0
                    ? avg * FORECAST_DAYS + i.getMinStock() - i.getStock()
                    : (i.isLow() ? i.getMinStock() * 2 - i.getStock() : 0);
            String status = i.getStock() <= 0 ? "OUT" : i.isLow() || (daysLeft != null && daysLeft < 2) ? "LOW" : "OK";
            items.add(new ForecastItem(i.getId(), i.getName(), i.getUnit(), round(i.getStock()), round(i.getMinStock()),
                    round(u), round(avg), daysLeft, niceRound(Math.max(0, need)), status,
                    switch (status) { case "OUT" -> "Hết"; case "LOW" -> "Sắp hết"; default -> "Còn đủ"; }));
        }
        Map<String, Integer> order = Map.of("OUT", 0, "LOW", 1, "OK", 2);
        items.sort(Comparator.comparing((ForecastItem f) -> order.get(f.status()))
                .thenComparing(f -> f.daysLeft() == null ? Double.MAX_VALUE : f.daysLeft()));
        int out = (int) items.stream().filter(f -> f.status().equals("OUT")).count();
        int low = (int) items.stream().filter(f -> f.status().equals("LOW")).count();
        return new Forecast(LocalDateTime.now(), FORECAST_DAYS, out, low, items);
    }

    // ============================== Hàm phụ ==============================

    static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** Làm tròn số gợi ý nhập cho dễ mua: < 10 -> lên số nguyên; < 100 -> bội 5; < 1000 -> bội 50; còn lại -> bội 100. */
    static double niceRound(double v) {
        if (v <= 0) {
            return 0;
        }
        double step = v < 10 ? 1 : v < 100 ? 5 : v < 1000 ? 50 : 100;
        return Math.ceil(v / step) * step;
    }

    /** 12.0 -> "12", 0.5 -> "0.5" */
    static String fmt(double v) {
        double r = round(v);
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }
}
