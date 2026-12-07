package vn.aicf.mobile.ui.order;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Đơn hàng theo ngày, lọc Đang mở / Chưa thu tiền / Hoàn tất / Đã hủy; chạm 1 đơn để mở bill.
public class HistoryActivity extends BaseActivity {

    private static final String[] LABELS = {"Tất cả", "Đang mở", "Chưa thu tiền", "Hoàn tất", "Đã hủy"};
    private static final List<Predicate<Orders.Order>> FILTERS = List.of(
            o -> true,
            Orders.Order::isOpen,
            o -> !o.paid && !"CANCELLED".equals(o.status),
            o -> "COMPLETED".equals(o.status),
            o -> "CANCELLED".equals(o.status));

    private String date = Fmt.today();
    private int filter;
    private List<Orders.Order> orders = new ArrayList<>();
    private RowAdapter<Orders.Order> adapter;
    private TextView summary;
    private Button pick;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Đơn hàng");
        pick = Ui.outline(this, "", v -> Ui.pickDate(this, date, d -> {
            date = d;
            load();
        }));
        summary = Ui.note(this, "");
        addHeader(pick, summary);
        setTabs(LABELS, i -> {
            filter = i;
            draw();
        });
        adapter = new RowAdapter<>((row, o) -> row
                .title(o.tableName != null ? o.tableName : "Mang về")
                .rightPill(o.statusLabel, Fmt.statusKind(o.status))
                .sub(o.code + " · " + Fmt.hm(o.createdAt) + " · " + o.createdByName)
                .sub2(items(o) + "\n" + Fmt.money(o.totalAmount) + " · "
                        + (o.paid ? "✓ " + Fmt.payment(o.paymentMethod) : "CANCELLED".equals(o.status) ? "" : "Chưa thu tiền"))
                .click(() -> open(o.id, o.tableId, o.place())));
        list.setAdapter(adapter);
        long orderId = getIntent().getLongExtra("orderId", -1);
        if (orderId > 0 && savedInstanceState == null) {
            open(orderId, null, "Đơn hàng");
        }
    }

    private void open(long id, Long tableId, String title) {
        startActivity(BillActivity.open(this, id, tableId, title));
    }

    private static String items(Orders.Order o) {
        StringBuilder s = new StringBuilder();
        for (Orders.Item i : o.items) {
            s.append(s.length() > 0 ? ", " : "").append(i.quantity).append("× ").append(i.productName)
                    .append(i.optionsText == null ? "" : " (" + i.optionsText + ")");
        }
        return s.toString();
    }

    @Override
    protected void load() {
        pick.setText("📅 Ngày " + Fmt.dm(date) + (date.equals(Fmt.today()) ? " (hôm nay)" : "") + " · đổi ngày");
        call(ApiClient.order().ofDay(date), rows -> {
            orders = rows;
            draw();
        });
    }

    private void draw() {
        long paid = 0;
        for (Orders.Order o : orders) {
            if (o.paid && !"CANCELLED".equals(o.status)) {
                paid += o.totalAmount;
            }
        }
        summary.setText(orders.size() + " đơn · đã thu " + Fmt.money(paid));
        List<Orders.Order> shown = new ArrayList<>();
        for (int i = 0; i < LABELS.length; i++) {
            int n = 0;
            for (Orders.Order o : orders) {
                if (FILTERS.get(i).test(o)) {
                    n++;
                    if (i == filter) {
                        shown.add(o);
                    }
                }
            }
            tabs.getTabAt(i).setText(LABELS[i] + " (" + n + ")");
        }
        adapter.show(shown);
        showEmpty(shown.isEmpty(), "Không có đơn nào");
    }
}
