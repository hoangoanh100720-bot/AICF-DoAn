package vn.aicf.mobile.ui.order;

import android.os.Bundle;

import androidx.recyclerview.widget.GridLayoutManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Menu;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Row;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Sơ đồ bàn: trắng = trống, vàng = có khách, đỏ = đồ đã pha xong chờ mang ra. 5 giây tự cập nhật 1 lần.
public class TablesActivity extends BaseActivity {

    private static class Tile {
        Menu.Table table;
        Orders.Order order;
    }

    private RowAdapter<Tile> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Chọn bàn");
        list.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new RowAdapter<>(this::bind);
        list.setAdapter(adapter);
        addHeader(Ui.note(this, "Trắng: bàn trống · Vàng: có khách · Đỏ: đồ đã xong, chờ mang ra"));
        setBottom(Ui.button(this, "+ Đơn mang về", v -> startActivity(BillActivity.open(this, null, null, "Đơn mang về"))));
        every(5000);
    }

    @Override
    protected void load() {
        call(ApiClient.menu().tables(), tables -> call(ApiClient.order().active(), orders -> show(tables, orders)));
    }

    private void show(List<Menu.Table> tables, List<Orders.Order> orders) {
        Map<Long, Orders.Order> byTable = new HashMap<>();
        List<Tile> tiles = new ArrayList<>();
        for (Orders.Order o : orders) {
            if (o.tableId != null) {
                byTable.put(o.tableId, o);
            }
        }
        tables.sort((a, b) -> (a.area == null ? "" : a.area).compareTo(b.area == null ? "" : b.area));
        for (Menu.Table t : tables) {
            if (t.active) {
                Tile tile = new Tile();
                tile.table = t;
                tile.order = byTable.get(t.id);
                tiles.add(tile);
            }
        }
        for (Orders.Order o : orders) {
            if (o.tableId == null) {
                Tile tile = new Tile();
                tile.order = o;
                tiles.add(tile);
            }
        }
        adapter.show(tiles);
        showEmpty(tiles.isEmpty(), "Chưa có bàn nào. Chủ quán / quản lý thêm bàn ở mục Thực đơn & bàn.");
    }

    private void bind(Row row, Tile t) {
        Orders.Order o = t.order;
        if (t.table != null) {
            row.title(t.table.name).sub(t.table.seats + " chỗ" + (t.table.area == null ? "" : " · " + t.table.area));
        } else {
            row.title(o.place()).sub("Mang về");
        }
        if (o == null) {
            row.sub2("Trống");
        } else if ("READY".equals(o.status)) {
            row.color("bad").sub2("Đồ đã xong · mang ra\n" + o.itemCount + " món · " + Fmt.money(o.totalAmount));
        } else {
            row.color("warn")
                    .sub2(Fmt.money(o.totalAmount) + "\n" + o.itemCount + " món · " + Fmt.duration(Fmt.minutesSince(o.createdAt)))
                    .pill(o.statusLabel + (o.paid ? " · ✓ đã thu" : ""), Fmt.statusKind(o.status));
        }
        String title = t.table != null ? t.table.name : o.place();
        row.click(() -> startActivity(BillActivity.open(this, o == null ? null : o.id, t.table == null ? null : t.table.id, title)));
    }
}
