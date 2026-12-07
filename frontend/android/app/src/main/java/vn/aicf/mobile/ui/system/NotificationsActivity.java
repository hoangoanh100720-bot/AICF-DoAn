package vn.aicf.mobile.ui.system;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Shop;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;
import vn.aicf.mobile.ui.order.BillActivity;

// Thông báo trong app (đơn mới, đồ đã xong, kho sắp hết, đơn nghỉ…); chạm để đánh dấu đã đọc và mở bill liên quan.
public class NotificationsActivity extends BaseActivity {

    private RowAdapter<Shop.Notice> adapter;
    private Button readAll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Thông báo");
        readAll = Ui.outline(this, "✓ Đã đọc hết", v -> call(ApiClient.shop().readAll(), r -> load()));
        addHeader(readAll);
        adapter = new RowAdapter<>((row, n) -> {
            row.icon(n.read ? "🔕" : "🔔").title(n.title).sub(n.body).sub2(Fmt.dateTime(n.createdAt)).click(() -> open(n));
            if (n.read) {
                row.dim();
            } else {
                row.color("info");
            }
        });
        list.setAdapter(adapter);
    }

    @Override
    protected void load() {
        call(ApiClient.shop().notifications(), rows -> {
            boolean unread = false;
            for (Shop.Notice n : rows) {
                unread |= !n.read;
            }
            readAll.setVisibility(unread ? View.VISIBLE : View.GONE);
            adapter.show(rows);
            showEmpty(rows.isEmpty(), "Chưa có thông báo nào");
        });
    }

    private void open(Shop.Notice n) {
        if (!n.read) {
            call(ApiClient.shop().markRead(n.id), r -> load());
        }
        if (n.orderId != null) {
            startActivity(BillActivity.open(this, n.orderId, null, "Đơn hàng"));
        }
    }
}
