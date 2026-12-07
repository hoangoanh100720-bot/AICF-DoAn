package vn.aicf.mobile.ui.report;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.model.Shop;
import vn.aicf.mobile.model.Stock;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Ui;
import vn.aicf.mobile.ui.hr.AttendanceActivity;
import vn.aicf.mobile.ui.hr.HrActivity;
import vn.aicf.mobile.ui.inventory.InventoryActivity;
import vn.aicf.mobile.ui.shift.ShiftActivity;

// Tổng quan cho chủ quán / quản lý: doanh thu, bill đang mở, 7 ngày, món bán chạy, vận hành, cần chú ý. 30 giây tải lại.
public class DashboardActivity extends BaseActivity {

    private static final String[] DOW = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};

    private String date = Fmt.today();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int hour = LocalTime.now().getHour();
        String part = hour < 11 ? "buổi sáng" : hour < 13 ? "buổi trưa" : hour < 18 ? "buổi chiều" : "buổi tối";
        useScroll("Chào " + part + ", " + me().fullName);
        every(30_000);
    }

    @Override
    protected void load() {
        call(ApiClient.report().dashboard(date), d -> call(ApiClient.order().active(), open -> ApiClient.send(ApiClient.report().operations(),
                ops -> withStock(d, open, ops), (m, s) -> withStock(d, open, null))));
    }

    // Kho chỉ người có quyền kho mới xem được; thiếu quyền thì bỏ qua phần cảnh báo kho
    private void withStock(Shop.Dashboard d, List<Orders.Order> open, Shop.Operations ops) {
        if (!can("INVENTORY_MANAGE")) {
            drawIfAlive(d, open, null, ops);
            return;
        }
        ApiClient.send(ApiClient.stock().forecast(), fc -> drawIfAlive(d, open, fc, ops), (m, s) -> drawIfAlive(d, open, null, ops));
    }

    private void drawIfAlive(Shop.Dashboard d, List<Orders.Order> open, Stock.Forecast fc, Shop.Operations ops) {
        if (alive()) {
            draw(d, open, fc, ops, date.equals(Fmt.today()));
        }
    }

    private void draw(Shop.Dashboard d, List<Orders.Order> open, Stock.Forecast stock, Shop.Operations ops, boolean today) {
        content.removeAllViews();
        content.addView(Ui.outline(this, "📅 Số liệu ngày " + Fmt.dm(date) + (today ? " (hôm nay)" : "") + " · đổi ngày",
                v -> Ui.pickDate(this, date, picked -> {
                    date = picked;
                    load();
                })));

        int busy = 0;
        int waiting = 0;
        List<Orders.Order> ready = new ArrayList<>();
        List<Orders.Order> unpaid = new ArrayList<>();
        for (Orders.Order o : open) {
            busy += o.tableId != null ? 1 : 0;
            waiting += "NEW".equals(o.status) || "PREPARING".equals(o.status) ? 1 : 0;
            if ("READY".equals(o.status)) {
                ready.add(o);
            }
            if (!o.paid) {
                unpaid.add(o);
            }
        }

        TextView revenue = Ui.big(this, Fmt.money(d.revenue), 30);
        content.addView(Ui.card(this, Ui.note(this, "Doanh thu " + (today ? "hôm nay" : Fmt.dm(d.date))), revenue,
                Ui.note(this, "Tiền mặt " + Fmt.shortMoney(d.cashRevenue) + " · Chuyển khoản " + Fmt.shortMoney(d.transferRevenue))));
        content.addView(Ui.row(this,
                kpi("Bill đã thu", String.valueOf(d.paidCount), d.orderCount + " đơn trong ngày"),
                kpi("Bàn có khách", String.valueOf(busy), open.size() + " bill đang mở")));
        content.addView(Ui.row(this,
                kpi("Đang chờ pha", String.valueOf(waiting), ready.size() + " bill chờ mang ra"),
                kpi("Đơn bị hủy", String.valueOf(d.cancelledCount), d.completedCount + " đơn hoàn tất")));

        long total7 = 0;
        long max = 1;
        for (Shop.DayRevenue x : d.last7Days) {
            total7 += x.revenue;
            max = Math.max(max, x.revenue);
        }
        LinearLayout bars = new LinearLayout(this);
        bars.setGravity(Gravity.BOTTOM);
        for (int i = 0; i < d.last7Days.size(); i++) {
            Shop.DayRevenue x = d.last7Days.get(i);
            View bar = new View(this);
            bar.setBackgroundColor(getColor(i == d.last7Days.size() - 1 ? R.color.accent : R.color.primary));
            int h = x.revenue > 0 ? Math.max(8, (int) (96 * x.revenue / max)) : 3;
            LinearLayout col = Ui.column(this, Ui.note(this, x.revenue > 0 ? Fmt.shortMoney(x.revenue) : ""));
            col.addView(bar, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, h)));
            col.addView(Ui.note(this, DOW[LocalDate.parse(x.date).getDayOfWeek().getValue() - 1]));
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            bars.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        content.addView(Ui.card(this, Ui.row(this, Ui.title(this, "Doanh thu 7 ngày"), Ui.note(this, Fmt.money(total7))), bars));

        LinearLayout top = Ui.column(this, Ui.title(this, "Món bán chạy trong ngày"));
        for (int i = 0; i < d.topProducts.size(); i++) {
            Shop.TopProduct p = d.topProducts.get(i);
            top.addView(Ui.row(this, Ui.note(this, (i + 1) + ". " + p.productName), Ui.note(this, p.quantity + " ly · " + Fmt.shortMoney(p.revenue))));
        }
        if (d.topProducts.isEmpty()) {
            top.addView(Ui.note(this, "Chưa có bill nào thu tiền trong ngày."));
        }
        content.addView(Ui.card(this, top));

        if (today && ops != null) {
            Shop.Operations o = ops;
            Cell shift = new Cell("💵 Ca & két", o.currentShift != null ? "Đang mở" : "Chưa mở ca",
                    o.currentShift != null ? "Két dự kiến " + Fmt.shortMoney(o.currentShift.expectedCash) + " · mở bởi " + o.currentShift.openedByName
                            : o.closedShifts + " ca đã đóng" + (o.cashDifference != null && o.cashDifference != 0 ? " · lệch " + Fmt.money(o.cashDifference) : ""),
                    ShiftActivity.class);
            Cell staff = new Cell("⏰ Đang làm", o.working + " người", o.checkedIn + "/" + o.scheduled + " đã vào ca theo lịch"
                    + (o.onBreak > 0 ? " · " + o.onBreak + " đang nghỉ" : "") + (o.late > 0 ? " · " + o.late + " trễ" : ""), AttendanceActivity.class);
            Cell requests = new Cell("📅 Đơn chờ duyệt", String.valueOf(o.pendingRequests), "xin nghỉ / tạm ứng", HrActivity.class);
            content.addView(Ui.card(this, Ui.title(this, "Vận hành hôm nay"), shift.view(), staff.view(), requests.view()));
        }

        LinearLayout alerts = Ui.column(this, Ui.title(this, "Cần chú ý"));
        if (today && !ready.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (Orders.Order o : ready) {
                names.append(names.length() > 0 ? ", " : "").append(o.tableName != null ? o.tableName : "mang về");
            }
            alert(alerts, "bad", ready.size() + " bill đã pha xong, chờ mang ra: " + names + ".", null);
        }
        if (today && waiting >= 5) {
            alert(alerts, "warn", "Quầy pha chế đang có " + waiting + " bill chờ - cân nhắc thêm người đứng quầy.", null);
        }
        if (today && !unpaid.isEmpty()) {
            long sum = 0;
            for (Orders.Order o : unpaid) {
                sum += o.totalAmount;
            }
            alert(alerts, "warn", unpaid.size() + " bill chưa thu tiền, tổng " + Fmt.money(sum) + ".", null);
        }
        if (stock != null && (stock.outCount > 0 || stock.lowCount > 0)) {
            StringBuilder names = new StringBuilder();
            int n = 0;
            for (Stock.ForecastItem f : stock.items) {
                if (!"OK".equals(f.status) && n++ < 4) {
                    names.append(names.length() > 0 ? ", " : "").append(f.name);
                }
            }
            alert(alerts, "bad", (stock.outCount > 0 ? stock.outCount + " nguyên liệu đã hết, " : "")
                    + (stock.lowCount > 0 ? stock.lowCount + " sắp hết" : "") + ": " + names + ". Chạm để xem gợi ý nhập hàng.", InventoryActivity.class);
        }
        if (today && ops != null) {
            if (ops.currentShift == null) {
                alert(alerts, "warn", "Chưa mở ca: thu ngân chưa thu được tiền mặt. Chạm để mở ca.", ShiftActivity.class);
            }
            if (ops.cashDifference != null && ops.cashDifference != 0) {
                alert(alerts, ops.cashDifference < 0 ? "bad" : "info", "Các ca đã đóng hôm nay " + (ops.cashDifference < 0 ? "THIẾU " : "THỪA ")
                        + Fmt.money(Math.abs(ops.cashDifference)) + " tiền két.", ShiftActivity.class);
            }
            if (ops.late > 0) {
                alert(alerts, "warn", ops.late + " người đi trễ hôm nay.", AttendanceActivity.class);
            }
            if (ops.pendingRequests > 0) {
                alert(alerts, "info", ops.pendingRequests + " đơn xin nghỉ / tạm ứng chờ duyệt.", HrActivity.class);
            }
        }
        if (d.cancelledCount > 0) {
            alert(alerts, "info", d.cancelledCount + " đơn bị hủy trong ngày - xem lý do ở mục Đơn hàng.", null);
        }
        if (alerts.getChildCount() == 1) {
            alert(alerts, "ok", "Mọi thứ đang ổn. Chưa có điều gì cần chú ý.", null);
        }
        content.addView(Ui.card(this, alerts));
    }

    private View kpi(String label, String value, String note) {
        return Ui.card(this, Ui.note(this, label), Ui.big(this, value, 22), Ui.note(this, note));
    }

    private void alert(LinearLayout box, String kind, String text, Class<?> open) {
        TextView pill = Ui.pill(this, text, kind);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        pill.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        if (open != null) {
            pill.setOnClickListener(v -> startActivity(new Intent(this, open)));
        }
        box.addView(pill, lp);
    }

    private class Cell {
        final String label;
        final String value;
        final String note;
        final Class<?> open;

        Cell(String label, String value, String note, Class<?> open) {
            this.label = label;
            this.value = value;
            this.note = note;
            this.open = open;
        }

        View view() {
            Button b = Ui.outline(DashboardActivity.this, label + ": " + value + "\n" + note, v -> startActivity(new Intent(DashboardActivity.this, open)));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            return b;
        }
    }
}
