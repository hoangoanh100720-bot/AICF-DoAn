package vn.aicf.mobile.service.ai;

import vn.aicf.mobile.domain.StaffRequest;
import vn.aicf.mobile.service.AttendanceService;
import vn.aicf.mobile.service.HrService;
import vn.aicf.mobile.service.InventoryService;
import vn.aicf.mobile.service.ShiftService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import vn.aicf.mobile.common.ApiException;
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

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DANH SÁCH CÔNG CỤ của Chat AI (xem {@link AiTool}). Mọi công cụ chỉ ĐỌC dữ liệu, không sửa gì.
 *
 * <pre>
 *   Tên công cụ          Ai dùng được         Trả về
 *   get_menu             mọi người            thực đơn: danh mục, tên món, giá, còn bán không
 *   get_options          mọi người            size, topping: giá cộng thêm, áp cho danh mục nào, đang hết không
 *   get_shop_info        mọi người            tên quán, địa chỉ, giờ mở cửa
 *   get_open_orders      mọi người            các bill đang mở (bàn nào, món gì, đang ở bước nào)
 *   get_table_status     mọi người            bàn nào trống, bàn nào đang có khách
 *   get_sales_summary    chủ quán, quản lý    doanh thu, số đơn, món bán chạy trong khoảng ngày
 *   get_inventory        mọi người            tồn kho nguyên liệu, còn đủ mấy ngày, nên nhập bao nhiêu
 *   get_shift_status     chủ quán, quản lý    ca đang mở: tiền đầu ca, bán tiền mặt, thu / chi, két phải có; ca đã đóng + lệch két
 *   get_attendance_today chủ quán, quản lý    hôm nay ai đã vào ca, đang làm / đang nghỉ / đã về, đi trễ bao nhiêu phút
 *   get_pending_requests chủ quán, quản lý    đơn xin nghỉ / tạm ứng đang chờ duyệt
 * </pre>
 * "Chủ quán, quản lý" = người có quyền STATS_VIEW (AuthUser.isManager(), tick ở màn Phân quyền).
 * 3 công cụ cuối thuộc khối AI & báo cáo (TV5): chỉ ĐỌC qua service của khối Ca & két (TV2) và Chấm công, Nhân sự (TV4).
 * Thêm công cụ mới = thêm 1 phần tử vào danh sách trong constructor. Các nhà cung cấp AI (Gemini, Claude)
 * và chế độ cơ bản đều dùng chung danh sách này.
 */
@Component
public class AiToolRegistry {

    private final Map<String, AiTool> tools = new LinkedHashMap<>();

    public AiToolRegistry(ProductService products, OrderService orders, StatsService stats, SettingsService settings,
                          TableService tables, InventoryService inventory, ProductOptionService options,
                          ShiftService shifts, AttendanceService attendance, HrService hr) {
        register(new AiTool("get_menu",
                "Lấy thực đơn của quán (tên món, danh mục, giá bằng đồng, mô tả, còn bán hay tạm hết). "
                        + "Dùng khi cần biết có món gì, giá bao nhiêu, món nào tạm hết, để tư vấn món cho khách.",
                "{}", false,
                (args, user) -> products.findAll().stream().map(AiToolRegistry::menuItem).toList()));

        register(new AiTool("get_options",
                "Lấy các tùy chọn có giá khi gọi món: size, topping (nhóm, tên, giá cộng thêm bằng đồng, áp cho danh mục nào "
                        + "- trống là mọi món, nhóm chỉ chọn 1 hay chọn nhiều, đang hết không). Dùng khi hỏi có topping gì, size L bao nhiêu.",
                "{}", false,
                (args, user) -> options.findAll(Map.of()).stream().filter(OptionResponse::available)
                        .map(AiToolRegistry::optionItem).toList()));

        register(new AiTool("get_shop_info",
                "Lấy tên quán, địa chỉ và giờ mở cửa.",
                "{}", false,
                (args, user) -> Map.of(
                        "name", settings.get(SettingsService.SHOP_NAME, "AICF Coffee"),
                        "address", settings.get(SettingsService.SHOP_ADDRESS, ""),
                        "hours", settings.get(SettingsService.SHOP_HOURS, ""))));


        register(new AiTool("get_sales_summary",
                "Thống kê bán hàng trong khoảng ngày: doanh thu (đơn đã thu tiền), số bill đã thu tiền, tổng số đơn, "
                        + "số đơn hủy và các món bán chạy. Ngày theo định dạng YYYY-MM-DD.",
                """
                {"type":"object","properties":{
                  "date_from":{"type":"string","description":"Ngày bắt đầu, YYYY-MM-DD"},
                  "date_to":{"type":"string","description":"Ngày kết thúc (tính cả ngày này), YYYY-MM-DD"}},
                 "required":["date_from","date_to"]}
                """, true,
                (args, user) -> {
                    LocalDate from = date(args, "date_from");
                    LocalDate to = date(args, "date_to");
                    if (to.isBefore(from)) {
                        throw ApiException.badRequest("date_to phải sau date_from");
                    }
                    return stats.summary(from, to, 5);
                }));

        register(new AiTool("get_inventory",
                "Lấy tồn kho nguyên liệu và gợi ý nhập hàng: mỗi nguyên liệu có tồn kho, đơn vị, mức tối thiểu, "
                        + "lượng đã dùng 7 ngày qua, trung bình mỗi ngày, còn đủ dùng mấy ngày (daysLeft), "
                        + "lượng nên nhập thêm (suggestImport, đủ dùng 7 ngày tới) và trạng thái Hết / Sắp hết / Còn đủ. "
                        + "Dùng khi hỏi về kho, nguyên liệu sắp hết, nên nhập hàng gì, còn đủ sữa / cà phê không.",
                "{}", false,
                (args, user) -> inventory.forecast().items().stream().map(f -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("name", f.name());
                    m.put("unit", f.unit());
                    m.put("stock", f.stock());
                    m.put("minStock", f.minStock());
                    m.put("usedLast7Days", f.usedLast7Days());
                    m.put("daysLeft", f.daysLeft());
                    m.put("suggestImport", f.suggestImport());
                    m.put("status", f.statusLabel());
                    return m;
                }).toList()));

        register(new AiTool("get_open_orders",
                "Lấy các bill đang mở: bàn / mang đi, các món, trạng thái (chờ pha, đang pha, xong chờ mang ra, đã phục vụ), "
                        + "đã thu tiền chưa. Dùng để biết quán đang bận cỡ nào, bàn nào chưa thanh toán.",
                "{}", false,
                (args, user) -> orders.openOrders().stream().map(AiToolRegistry::orderBrief).toList()));

        register(new AiTool("get_table_status",
                "Lấy danh sách bàn đang dùng và cho biết bàn nào trống, bàn nào đang có khách (kèm mã bill).",
                "{}", false,
                (args, user) -> {
                    Map<Long, OrderResponse> busy = new LinkedHashMap<>();
                    orders.openOrders().stream().filter(o -> o.tableId() != null).forEach(o -> busy.put(o.tableId(), o));
                    return tables.findAll().stream().filter(t -> t.active()).map(t -> {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("table", t.name());
                        m.put("area", t.area());
                        OrderResponse o = busy.get(t.id());
                        m.put("status", o == null ? "trống" : "có khách");
                        if (o != null) {
                            m.put("bill", o.code() + " · " + o.statusLabel() + " · " + o.totalAmount() + " đ" + (o.paid() ? " (đã thu)" : ""));
                        }
                        return m;
                    }).toList();
                }));

        // ---------------- Khối AI & báo cáo: đọc số liệu vận hành (TV5) ----------------

        register(new AiTool("get_shift_status",
                "Lấy tình hình két tiền: ca đang mở (ai mở, giờ mở, tiền đầu ca, bán tiền mặt, thu thêm, chi ra, két phải có, "
                        + "các lần thu chi kèm lý do) và các ca đã đóng hôm nay kèm chênh lệch két (âm = thiếu). Số tiền tính bằng đồng. "
                        + "Dùng khi hỏi két còn bao nhiêu, ca nào lệch tiền, hôm nay chi những gì.",
                "{}", true,
                (args, user) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("currentShift", shifts.currentShift().map(AiToolRegistry::shiftBrief).orElse(null));
                    m.put("closedToday", shifts.closedBetween(LocalDate.now()).stream().map(AiToolRegistry::shiftBrief).toList());
                    return m;
                }));

        register(new AiTool("get_attendance_today",
                "Lấy chấm công hôm nay: số người có lịch ca, đã vào ca, đang làm, đang nghỉ giữa ca, đi trễ; "
                        + "danh sách từng người với giờ vào, giờ ra, số phút trễ. Dùng khi hỏi hôm nay ai đi làm, ai đi trễ, ai còn trong ca.",
                "{}", true,
                (args, user) -> attendance.todayBoard()));

        register(new AiTool("get_pending_requests",
                "Lấy các đơn xin nghỉ (từ ngày - tới ngày) và tạm ứng lương (số tiền) đang chờ duyệt, kèm người gửi và lý do.",
                "{}", true,
                (args, user) -> hr.inbox(StaffRequest.Status.PENDING).stream().map(r -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("from", r.fullName());
                    m.put("type", r.typeLabel());
                    m.put("dates", r.fromDate() == null ? null : r.fromDate() + " - " + r.toDate());
                    m.put("amount", r.amount());
                    m.put("reason", r.reason());
                    return m;
                }).toList()));
    }

    private static Map<String, Object> shiftBrief(ShiftResponse s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("openedBy", s.openedByName());
        m.put("openedAt", s.openedAt().toString());
        m.put("openingCash", s.openingCash());
        m.put("cashSales", s.cashSales());
        m.put("cashIn", s.cashIn());
        m.put("cashOut", s.cashOut());
        m.put("expectedCash", s.expectedCash());
        m.put("closedAt", s.closedAt() == null ? null : s.closedAt().toString());
        m.put("countedCash", s.countedCash());
        m.put("difference", s.difference());
        m.put("entries", s.entries().stream().map(e -> e.typeLabel() + " " + e.amount() + " đ: " + e.reason()).toList());
        return m;
    }

    private void register(AiTool tool) {
        tools.put(tool.name(), tool);
    }

    /** Các công cụ người dùng này được phép dùng (không có quyền STATS_VIEW thì không thấy công cụ số liệu kinh doanh). */
    public List<AiTool> availableFor(AuthUser user) {
        return tools.values().stream().filter(t -> !t.managerOnly() || user.isManager()).toList();
    }

    /** Chạy 1 công cụ theo tên. Kiểm tra quyền LẦN NỮA ở đây phòng khi AI cố gọi công cụ không được cấp. */
    public Object call(String name, JsonNode args, AuthUser user) {
        AiTool tool = tools.get(name);
        if (tool == null) {
            throw ApiException.badRequest("Không có công cụ " + name);
        }
        if (tool.managerOnly() && !user.isManager()) {
            throw ApiException.forbidden("Bạn không có quyền xem dữ liệu này");
        }
        return tool.handler().apply(args, user);
    }

    // ---------- Rút gọn dữ liệu trước khi gửi cho AI (ít chữ hơn = nhanh hơn, rẻ hơn) ----------

    private static Map<String, Object> menuItem(ProductResponse p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("category", p.categoryName());
        m.put("name", p.name());
        m.put("price", p.price());
        m.put("description", p.description());
        m.put("available", p.available());
        return m;
    }

    private static Map<String, Object> optionItem(OptionResponse o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("group", o.groupName());
        m.put("name", o.name());
        m.put("extraPrice", o.price());
        m.put("forCategory", o.categoryName() == null ? "mọi món" : o.categoryName());
        m.put("chooseOne", o.singleChoice());
        m.put("soldOut", o.soldOut());
        return m;
    }

    private static Map<String, Object> orderBrief(OrderResponse o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", o.code());
        m.put("status", o.statusLabel());
        m.put("total", o.totalAmount());
        m.put("table", o.tableName() == null ? "mang đi" : o.tableName());
        m.put("paid", o.paid());
        m.put("createdAt", o.createdAt().toString());
        m.put("items", o.items().stream().map(i -> i.quantity() + " x " + i.productName()
                + (i.optionsText() == null ? "" : " (" + i.optionsText() + ")")).toList());
        return m;
    }

    private static LocalDate date(JsonNode args, String field) {
        String s = args == null ? "" : args.path(field).asText("");
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest(field + " phải có dạng YYYY-MM-DD");
        }
    }
}
