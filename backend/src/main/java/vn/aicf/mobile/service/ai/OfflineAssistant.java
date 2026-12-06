package vn.aicf.mobile.service.ai;

import vn.aicf.mobile.service.InventoryService;
import org.springframework.stereotype.Component;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.service.OrderService;
import vn.aicf.mobile.service.ProductOptionService;
import vn.aicf.mobile.service.ProductService;
import vn.aicf.mobile.service.SettingsService;
import vn.aicf.mobile.service.StatsService;
import vn.aicf.mobile.service.TableService;
import vn.aicf.mobile.web.dto.CatalogDtos.ProductResponse;
import vn.aicf.mobile.web.dto.OptionDtos.OptionResponse;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;
import vn.aicf.mobile.web.dto.ShiftDtos.ShiftResponse;
import vn.aicf.mobile.web.dto.StatsDtos.Operations;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "CHẾ ĐỘ CƠ BẢN" của Chat AI: trả lời theo từ khóa, KHÔNG cần mạng hay khóa API.
 * Dùng khi chủ quán chưa nhập khóa AI, hoặc dịch vụ AI thật đang lỗi (app vẫn luôn có câu trả lời).
 * Ý tưởng lấy từ "AssistantBrain" của dự án AICF, rút gọn cho đồ án.
 */
@Component
public class OfflineAssistant {

    private final ProductService products;
    private final OrderService orders;
    private final StatsService stats;
    private final SettingsService settings;
    private final TableService tables;
    private final InventoryService inventory;
    private final ProductOptionService options;

    public OfflineAssistant(ProductService products, OrderService orders, StatsService stats, SettingsService settings,
                            TableService tables, InventoryService inventory, ProductOptionService options) {
        this.tables = tables;
        this.inventory = inventory;
        this.options = options;
        this.products = products;
        this.orders = orders;
        this.stats = stats;
        this.settings = settings;
    }

    /** Trả lời 1 câu hỏi dựa trên từ khóa (đã bỏ dấu tiếng Việt để so khớp dễ hơn). */
    public String answer(AuthUser user, String message) {
        String q = normalize(message);
        // Hỏi topping kiểm tra ĐẦU TIÊN: "topping" chứa chữ "top" (món bán chạy), "topping nào còn bán" chứa "con ban" (bàn trống)
        // (không dùng "thêm gì" / "trân châu": "nên nhập thêm gì", "còn trân châu không" là hỏi KHO)
        if (containsAny(q, "topping", "size", "tuy chon")) {
            return toppings();
        }
        if (containsAny(q, "doanh thu", "ban duoc", "thu duoc", "ban chay", "nhieu nhat", "top") && !user.isManager()) {
            return "Số liệu doanh thu chỉ chủ quán và quản lý xem được.";
        }
        if (containsAny(q, "doanh thu", "ban duoc", "thu duoc")) {
            return revenue(containsAny(q, "hom qua") ? LocalDate.now().minusDays(1) : LocalDate.now());
        }
        if (containsAny(q, "ban chay", "nhieu nhat", "top")) {
            return bestSellers();
        }
        // Ca & két, chấm công, đơn từ (khối AI & báo cáo - TV5). Đặt TRƯỚC câu hỏi bill:
        // "đơn nào đang chờ duyệt" có chữ "dang cho" giống "bill đang chờ pha".
        if (containsAny(q, "ca ket", "tien ket", "mo ca", "dong ca", "lech", "cham cong", "di tre", "di lam", "ai dang lam",
                "xin nghi", "don nghi", "tam ung", "cho duyet") || q.matches(".*\\bket\\b.*")) {
            return user.isManager() ? operations()
                    : "Số liệu két, chấm công và đơn từ của quán chỉ chủ quán và quản lý xem được. Chấm công của bạn xem ở mục Chấm công.";
        }
        // "kho" phải là CẢ TỪ: "khong" (không) cũng chứa "kho" nên không so kiểu chứa chuỗi con
        if (containsAny(q, "nguyen lieu", "sap het", "nhap hang", "nhap them", "het sua", "het ca phe") || q.matches(".*\\bkho\\b.*")) {
            return inventory();
        }
        if (containsAny(q, "ban trong", "con ban", "ban nao")) {
            return tablesStatus();
        }
        if (containsAny(q, "dang cho", "dang pha", "dang xu ly", "chua thanh toan", "chua thu", "bill", "don dang")) {
            return openOrders();
        }
        if (containsAny(q, "goi y", "tu van", "nen uong", "uong gi", "mon nao ngon", "de xuat")) {
            return suggest();
        }
        if (containsAny(q, "dia chi", "o dau", "gio mo", "mo cua", "dong cua")) {
            return "📍 " + settings.get(SettingsService.SHOP_NAME, "AICF Coffee") + ": "
                    + settings.get(SettingsService.SHOP_ADDRESS, "(chưa cập nhật địa chỉ)")
                    + "\n🕒 Giờ mở cửa: " + settings.get(SettingsService.SHOP_HOURS, "(chưa cập nhật)");
        }
        if (containsAny(q, "menu", "thuc don", "co mon", "gia", "bao nhieu tien", "mon gi", "tam het")) {
            return menu();
        }
        return help(user);
    }

    /** Câu hỏi gợi ý hiện dưới khung chat (khác nhau theo vai trò). */
    public List<String> suggestions(AuthUser user) {
        if (user.isManager()) {
            return List.of("Doanh thu hôm nay?", "Két ca này đang có bao nhiêu?", "Hôm nay ai đi trễ?", "Nên nhập thêm nguyên liệu gì?");
        }
        return List.of("Còn bàn trống không?", "Có bill nào đang chờ pha?", "Nguyên liệu nào sắp hết?", "Tư vấn giúp mình 1 món cho khách");
    }

    // ------------------------------------------------------------------

    private String menu() {
        Map<String, List<String>> byCategory = new LinkedHashMap<>();
        for (ProductResponse p : products.findAll()) {
            if (p.available()) {
                byCategory.computeIfAbsent(p.categoryName(), k -> new ArrayList<>()).add("• " + p.name() + " - " + money(p.price()));
            }
        }
        if (byCategory.isEmpty()) {
            return "Thực đơn chưa có món nào đang bán.";
        }
        StringBuilder sb = new StringBuilder("Thực đơn hôm nay:\n");
        byCategory.forEach((cat, list) -> sb.append("\n").append(cat).append(":\n").append(String.join("\n", list)).append("\n"));
        return sb.toString().trim();
    }

    /** Size, topping theo nhóm: áp cho món nào, giá cộng thêm, đang hết không. */
    private String toppings() {
        Map<String, List<String>> byGroup = new LinkedHashMap<>();
        for (OptionResponse o : options.findAll(Map.of())) {
            if (o.available()) {
                byGroup.computeIfAbsent(o.groupName() + (o.categoryName() == null ? "" : " (" + o.categoryName() + ")"), k -> new ArrayList<>())
                        .add("• " + o.name() + (o.price() > 0 ? " +" + money(o.price()) : "") + (o.soldOut() ? " - đang hết" : ""));
            }
        }
        if (byGroup.isEmpty()) {
            return "Quán chưa có size / topping nào. Chủ quán thêm ở Thực đơn & bàn → Topping.";
        }
        StringBuilder sb = new StringBuilder("Size & topping (giá cộng thêm vào món):\n");
        byGroup.forEach((g, list) -> sb.append("\n").append(g).append(":\n").append(String.join("\n", list)).append("\n"));
        return sb.toString().trim();
    }

    private String suggest() {
        List<ProductResponse> available = new ArrayList<>(products.findAll().stream().filter(ProductResponse::available).toList());
        if (available.isEmpty()) {
            return "Hiện không có món nào đang bán.";
        }
        Collections.shuffle(available);
        StringBuilder sb = new StringBuilder("Có thể giới thiệu cho khách:\n");
        available.stream().limit(3).forEach(p -> sb.append("• ").append(p.name()).append(" (").append(money(p.price())).append(")")
                .append(p.description() == null ? "" : " - " + p.description()).append("\n"));
        return sb.toString().trim();
    }

    private String openOrders() {
        List<OrderResponse> open = orders.openOrders();
        if (open.isEmpty()) {
            return "Hiện không có bill nào đang mở.";
        }
        StringBuilder sb = new StringBuilder("Đang có " + open.size() + " bill mở:\n");
        open.stream().limit(8).forEach(x -> sb.append("• ").append(x.tableName() == null ? "Mang đi " + x.code() : x.tableName())
                .append(": ").append(x.statusLabel()).append(", ").append(money(x.totalAmount()))
                .append(x.paid() ? " (đã thu)" : " (chưa thu)").append("\n"));
        return sb.toString().trim();
    }

    /** Kho: nguyên liệu hết / sắp hết + gợi ý nhập (cùng số liệu với màn Kho nguyên liệu). */
    private String inventory() {
        var f = inventory.forecast();
        var need = f.items().stream().filter(i -> !i.status().equals("OK") || i.suggestImport() > 0).toList();
        if (need.isEmpty()) {
            return "Kho nguyên liệu đang đủ dùng, chưa cần nhập thêm.";
        }
        StringBuilder sb = new StringBuilder("Gợi ý nhập hàng (theo lượng dùng " + f.basedOnDays() + " ngày qua):\n");
        need.stream().limit(8).forEach(i -> {
            sb.append("• ").append(i.name()).append(": còn ").append(num(i.stock())).append(" ").append(i.unit())
                    .append(" (").append(i.statusLabel().toLowerCase());
            if (i.daysLeft() != null) {
                sb.append(", đủ khoảng ").append(num(i.daysLeft())).append(" ngày");
            }
            sb.append(")");
            if (i.suggestImport() > 0) {
                sb.append(" → nên nhập ").append(num(i.suggestImport())).append(" ").append(i.unit());
            }
            sb.append("\n");
        });
        return sb.toString().trim();
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 10) / 10.0);
    }

    private String tablesStatus() {
        java.util.Set<Long> busy = new java.util.HashSet<>();
        orders.openOrders().stream().filter(x -> x.tableId() != null).forEach(x -> busy.add(x.tableId()));
        List<String> free = tables.findAll().stream().filter(t -> t.active() && !busy.contains(t.id())).map(t -> t.name()).toList();
        return free.isEmpty() ? "Hiện không còn bàn trống (" + busy.size() + " bàn đang có khách)."
                : "Còn " + free.size() + " bàn trống: " + String.join(", ", free) + ". Đang có khách: " + busy.size() + " bàn.";
    }

    /** Vận hành hôm nay: ca & két, chấm công, đơn chờ duyệt (cùng số liệu với thẻ trên màn Tổng quan). */
    private String operations() {
        Operations o = stats.operations();
        StringBuilder sb = new StringBuilder();
        ShiftResponse s = o.currentShift();
        if (s == null) {
            sb.append("💵 Chưa mở ca: chưa thu được tiền mặt.");
        } else {
            sb.append("💵 Ca của ").append(s.openedByName()).append(" mở lúc ").append(s.openedAt().toLocalTime().withNano(0))
                    .append(": đầu ca ").append(money(s.openingCash())).append(" + bán tiền mặt ").append(money(s.cashSales()))
                    .append(" + thu ").append(money(s.cashIn())).append(" - chi ").append(money(s.cashOut()))
                    .append(" → két phải có ").append(money(s.expectedCash())).append(".");
        }
        if (o.closedShifts() > 0) {
            sb.append("\nHôm nay đã đóng ").append(o.closedShifts()).append(" ca, lệch két ")
                    .append(o.cashDifference() == 0 ? "0 đ (khớp)" : (o.cashDifference() < 0 ? "THIẾU " : "THỪA ") + money(Math.abs(o.cashDifference())))
                    .append(".");
        }
        sb.append("\n🕒 Chấm công: ").append(o.checkedIn()).append(" người đã vào ca (đang làm ").append(o.working())
                .append(", đang nghỉ ").append(o.onBreak()).append("), đi trễ ").append(o.late())
                .append("; có lịch hôm nay: ").append(o.scheduled()).append(" người.");
        sb.append("\n📝 Đơn xin nghỉ / tạm ứng chờ duyệt: ").append(o.pendingRequests()).append(".");
        return sb.toString();
    }

    private String revenue(LocalDate day) {
        StatsService.Summary s = stats.summary(day, day, 3);
        return "Ngày " + day + ": doanh thu " + money(s.revenue()) + " từ " + s.paidCount() + " bill đã thu tiền"
                + " (tổng " + s.orderCount() + " đơn, hủy " + s.cancelledCount() + ").";
    }

    private String bestSellers() {
        LocalDate today = LocalDate.now();
        StatsService.Summary s = stats.summary(today.minusDays(6), today, 5);
        if (s.topProducts().isEmpty()) {
            return "7 ngày qua chưa có bill nào thu tiền để thống kê.";
        }
        StringBuilder sb = new StringBuilder("Món bán chạy 7 ngày qua:\n");
        s.topProducts().forEach(t -> sb.append("• ").append(t.productName()).append(": ").append(t.quantity())
                .append(" ly, ").append(money(t.revenue())).append("\n"));
        return sb.toString().trim();
    }

    private String help(AuthUser user) {
        return "Mình đang chạy ở chế độ cơ bản nên chỉ hiểu một số câu hỏi. Bạn thử hỏi: "
                + String.join(" / ", suggestions(user)) + ".";
    }

    /** Bỏ dấu tiếng Việt, chữ thường: "Doanh thu HÔM NAY" -> "doanh thu hom nay". */
    static String normalize(String s) {
        String noMarks = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noMarks.replace('đ', 'd');
    }

    private static boolean containsAny(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private static String money(long v) {
        return String.format("%,d", v).replace(',', '.') + " đ";
    }
}
