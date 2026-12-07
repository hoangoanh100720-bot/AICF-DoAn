package vn.aicf.mobile.ui.order;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.gson.Gson;

import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Row;
import vn.aicf.mobile.ui.common.Ui;
import vn.aicf.mobile.ui.payment.PaymentActivity;

// Bill của 1 bàn / 1 đơn mang về: xem món, thêm món, chuyển bước pha chế, hủy đơn, thu tiền.
public class BillActivity extends BaseActivity {

    private static final String[] CANCEL_REASONS = {"Khách đổi ý", "Gọi nhầm món", "Hết nguyên liệu", "Khách chờ lâu", "Khách bỏ về"};

    private long orderId;
    private long tableId;
    private String title;
    private Orders.Order order;
    private String shown;
    private boolean autoPick;

    private final ActivityResultLauncher<Intent> picker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    toast(orderId < 0 ? "Đã gửi pha chế" : "Đã thêm món vào bill");
                    orderId = result.getData().getLongExtra("orderId", -1);
                    shown = null;
                } else if (autoPick && orderId < 0) {
                    finish();
                }
                autoPick = false;
            });

    private final ActivityResultLauncher<Intent> payment = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> shown = null);

    public static Intent open(Context c, Long orderId, Long tableId, String title) {
        return new Intent(c, BillActivity.class)
                .putExtra("orderId", orderId == null ? -1 : orderId)
                .putExtra("tableId", tableId == null ? -1 : tableId)
                .putExtra("title", title);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        orderId = getIntent().getLongExtra("orderId", -1);
        tableId = getIntent().getLongExtra("tableId", -1);
        title = getIntent().getStringExtra("title");
        useScroll(title);
        every(5000);
        if (orderId < 0 && savedInstanceState == null) {
            autoPick = true;
            addItems();
        }
    }

    @Override
    protected void load() {
        if (orderId < 0) {
            stopRefreshing();
            content.removeAllViews();
            content.addView(Ui.card(this, Ui.title(this, tableId > 0 ? "Bàn đang trống" : "Đơn mang về mới"),
                    Ui.note(this, "Bấm \"Gọi món\" để chọn món cho khách.")));
            setBottom(Ui.button(this, "+ Gọi món", v -> addItems()));
            return;
        }
        call(ApiClient.order().get(orderId), o -> {
            String json = new Gson().toJson(o);
            if (!json.equals(shown)) {
                shown = json;
                order = o;
                draw();
            }
        });
    }

    private void draw() {
        Orders.Order o = order;
        setTitle(o.place() + " · " + o.code.substring(o.code.length() - 4));
        content.removeAllViews();
        content.addView(Ui.pill(this, o.statusLabel, Fmt.statusKind(o.status)));
        content.addView(Ui.note(this, "Mã " + o.code + " · mở lúc " + Fmt.hm(o.createdAt) + " · " + o.createdByName));
        if (o.note != null) {
            content.addView(Ui.note(this, "📝 " + o.note));
        }
        if ("CANCELLED".equals(o.status)) {
            content.addView(Ui.pill(this, "Đã hủy: " + o.cancelReason, "bad"));
        }
        boolean mixed = false;
        for (Orders.Item i : o.items) {
            mixed |= !i.stage.equals(o.items.get(0).stage);
        }
        for (Orders.Item i : o.items) {
            Row r = new Row(getLayoutInflater().inflate(R.layout.item_row, content, false));
            r.title(i.quantity + " × " + i.productName)
                    .sub(i.optionsText)
                    .sub2(i.note == null ? null : "“" + i.note + "”")
                    .right(Fmt.money(i.lineTotal));
            if (o.isOpen() && mixed) {
                r.pill(i.stageLabel, "PENDING".equals(i.stage) ? "bad" : "READY".equals(i.stage) ? "info" : "ok");
            }
            if (canRemove(i)) {
                r.button("Bớt món", v -> removeItem(i));
            }
            content.addView(r.itemView);
        }
        content.addView(Ui.card(this, Ui.row(this, Ui.title(this, "Tổng bill"), Ui.big(this, Fmt.money(o.totalAmount), 22))));
        if (o.paid) {
            content.addView(Ui.pill(this, "✓ Đã thu " + Fmt.payment(o.paymentMethod) + " lúc " + Fmt.hm(o.paidAt)
                    + (o.changeAmount != null && o.changeAmount > 0 ? " · thối " + Fmt.money(o.changeAmount) : ""), "ok"));
        }
        drawActions(o);
    }

    private boolean canRemove(Orders.Item i) {
        return order.isOpen() && "NEW".equals(order.status) && !order.paid && order.items.size() > 1 && "PENDING".equals(i.stage);
    }

    private void drawActions(Orders.Order o) {
        if (!o.isOpen()) {
            setBottom(Ui.note(this, "COMPLETED".equals(o.status) ? "Bill đã hoàn tất." : "Bill đã hủy."));
            return;
        }
        boolean madeSome = false;
        for (Orders.Item i : o.items) {
            madeSome |= !"PENDING".equals(i.stage);
        }
        Button add = o.paid || !can("ORDER") ? null : Ui.outline(this, "+ Thêm món", v -> addItems());
        Button next = null;
        if ("NEW".equals(o.status) && can("KITCHEN")) {
            next = Ui.button(this, "Bắt đầu pha", v -> setStatus("PREPARING", null));
        } else if ("PREPARING".equals(o.status) && can("KITCHEN")) {
            next = Ui.button(this, "Xong", v -> setStatus("READY", null));
        } else if ("READY".equals(o.status)) {
            next = Ui.button(this, "Đã mang ra", v -> setStatus("SERVED", null));
        }
        boolean canCancel = !o.paid && (can("ORDER_CANCEL") || ("NEW".equals(o.status) && !madeSome && can("ORDER")));
        String warn = madeSome ? " Có món đã pha / đã mang ra: nguyên liệu đã trừ không được trả lại kho." : "";
        Button cancel = !canCancel ? null : Ui.outline(this, "Hủy đơn", v -> Ui.askReason(this, "Hủy đơn",
                "Hủy cả đơn " + o.code + "?" + warn, CANCEL_REASONS, "Hủy đơn", reason -> setStatus("CANCELLED", reason)));
        Button pay = o.paid || !can("PAYMENT") ? null
                : Ui.button(this, "Thu tiền " + Fmt.money(o.totalAmount), v -> payment.launch(PaymentActivity.open(this, o.id)));
        setBottom(Ui.row(this, add, next, cancel), pay);
    }

    private void setStatus(String status, String cancelReason) {
        call(ApiClient.order().setStatus(orderId, ApiClient.body("status", status, "cancelReason", cancelReason)), o -> {
            if ("CANCELLED".equals(status)) {
                toast("Đã hủy đơn");
            }
            shown = null;
            load();
        });
    }

    private void removeItem(Orders.Item i) {
        String what = i.quantity + " × " + i.productName + (i.optionsText == null ? "" : " (" + i.optionsText + ")");
        Ui.confirm(this, "Bớt món", "Bớt \"" + what + "\" khỏi bill?", "Bớt món",
                () -> call(ApiClient.order().removeItem(orderId, i.id), o -> {
                    toast("Đã bớt món");
                    shown = null;
                    load();
                }));
    }

    private void addItems() {
        String target = orderId > 0 ? "order:" + orderId : tableId > 0 ? "table:" + tableId : "takeaway";
        picker.launch(new Intent(this, PickerActivity.class)
                .putExtra("target", target)
                .putExtra("orderId", orderId)
                .putExtra("tableId", tableId)
                .putExtra("title", title)
                .putExtra("okText", orderId > 0 ? "Thêm vào bill" : "Gửi pha chế"));
    }
}
