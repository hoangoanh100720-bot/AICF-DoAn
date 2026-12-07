package vn.aicf.mobile.ui.order;

import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Row;
import vn.aicf.mobile.ui.common.RowAdapter;

// Màn pha chế: 3 cột Chờ pha / Đang pha / Đã xong, 5 giây tải lại; có bill mới thì rung máy.
public class KitchenActivity extends BaseActivity {

    private static final String[] STATUS = {"NEW", "PREPARING", "READY"};
    private static final String[] LABELS = {"Chờ pha", "Đang pha", "Đã xong"};
    private static final int LATE_MINUTES = 10;

    private List<Orders.Order> orders = new ArrayList<>();
    private Set<Long> knownNew;
    private int tab;
    private RowAdapter<Orders.Order> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Pha chế");
        setTabs(LABELS, i -> {
            tab = i;
            draw();
        });
        adapter = new RowAdapter<>(this::bind);
        list.setAdapter(adapter);
        every(5000);
    }

    @Override
    protected void load() {
        call(ApiClient.order().active(), rows -> {
            orders = rows;
            Set<Long> ids = new HashSet<>();
            for (Orders.Order o : rows) {
                if ("NEW".equals(o.status)) {
                    ids.add(o.id);
                }
            }
            if (knownNew != null && !knownNew.containsAll(ids)) {
                buzz();
                toast("Có bill mới cần pha");
            }
            knownNew = ids;
            draw();
        });
    }

    private void buzz() {
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null && v.hasVibrator()) {
            v.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }

    private List<Orders.Order> of(String status) {
        List<Orders.Order> out = new ArrayList<>();
        for (Orders.Order o : orders) {
            if (status.equals(o.status)) {
                out.add(o);
            }
        }
        return out;
    }

    private void draw() {
        for (int i = 0; i < STATUS.length; i++) {
            tabs.getTabAt(i).setText(LABELS[i] + " (" + of(STATUS[i]).size() + ")");
        }
        List<Orders.Order> shown = of(STATUS[tab]);
        adapter.show(shown);
        showEmpty(shown.isEmpty(), tab == 0 ? "Không có bill chờ pha" : tab == 1 ? "Không có bill đang pha" : "Chưa có đồ chờ mang ra");
    }

    private void bind(Row row, Orders.Order o) {
        String stage = "READY".equals(o.status) ? "READY" : "PENDING";
        int cups = 0;
        int served = 0;
        StringBuilder items = new StringBuilder();
        for (Orders.Item i : o.items) {
            if ("SERVED".equals(i.stage)) {
                served += i.quantity;
            }
            if (stage.equals(i.stage)) {
                cups += i.quantity;
                items.append(items.length() > 0 ? "\n" : "").append(i.quantity).append(" × ").append(i.productName)
                        .append(i.optionsText == null ? "" : " · " + i.optionsText)
                        .append(i.note == null ? "" : " — " + i.note);
            }
        }
        if (o.note != null) {
            items.append("\n📝 ").append(o.note);
        }
        int wait = Fmt.minutesSince(o.createdAt);
        boolean late = wait >= LATE_MINUTES && !"READY".equals(o.status);
        row.title(o.place() + " · " + cups + " ly")
                .sub(o.code + " · " + wait + " phút · " + o.createdByName)
                .sub2(items.toString())
                .pill(served > 0 ? "Gọi thêm · đã mang ra trước " + served + " ly" : null, "info")
                .click(() -> startActivity(BillActivity.open(this, o.id, o.tableId, o.place())));
        if (late) {
            row.color("bad").titleColor("bad");
        }
        if ("NEW".equals(o.status)) {
            row.button("Bắt đầu", v -> step(o, "PREPARING")).button("Xong", v -> step(o, "READY"));
        } else if ("PREPARING".equals(o.status)) {
            row.button("Xong", v -> step(o, "READY"));
        } else {
            row.button("Đã mang ra", v -> step(o, "SERVED"));
        }
    }

    private void step(Orders.Order o, String status) {
        call(ApiClient.order().setStatus(o.id, ApiClient.body("status", status)), done -> {
            if ("READY".equals(status)) {
                toast(o.place() + " đã xong - báo phục vụ mang ra");
            }
            load();
        });
    }
}
