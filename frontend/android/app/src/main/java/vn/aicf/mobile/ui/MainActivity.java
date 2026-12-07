package vn.aicf.mobile.ui;

import android.content.Intent;
import android.os.Bundle;

import androidx.recyclerview.widget.GridLayoutManager;

import java.util.ArrayList;
import java.util.List;

import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.model.Account;
import vn.aicf.mobile.ui.auth.AccountActivity;
import vn.aicf.mobile.ui.auth.LoginActivity;
import vn.aicf.mobile.ui.auth.PermissionsActivity;
import vn.aicf.mobile.ui.auth.StaffActivity;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;
import vn.aicf.mobile.ui.hr.AttendanceActivity;
import vn.aicf.mobile.ui.hr.HrActivity;
import vn.aicf.mobile.ui.inventory.InventoryActivity;
import vn.aicf.mobile.ui.menu.ManageActivity;
import vn.aicf.mobile.ui.order.HistoryActivity;
import vn.aicf.mobile.ui.order.KitchenActivity;
import vn.aicf.mobile.ui.order.TablesActivity;
import vn.aicf.mobile.ui.report.ChatActivity;
import vn.aicf.mobile.ui.report.DashboardActivity;
import vn.aicf.mobile.ui.shift.ShiftActivity;
import vn.aicf.mobile.ui.system.NotificationsActivity;
import vn.aicf.mobile.ui.system.PushService;
import vn.aicf.mobile.ui.system.SettingsActivity;

// Màn hình chính: mỗi ô là 1 chức năng, chỉ hiện chức năng mà vai trò của người đăng nhập được phép dùng.
public class MainActivity extends BaseActivity {

    private static class Feature {
        final String icon;
        final String title;
        final Class<?> screen;
        final String[] perms;

        Feature(String icon, String title, Class<?> screen, String... perms) {
            this.icon = icon;
            this.title = title;
            this.screen = screen;
            this.perms = perms;
        }

        boolean allowed() {
            return perms.length == 0 || Session.can(perms);
        }
    }

    private static final Feature[] FEATURES = {
            new Feature("📊", "Tổng quan", DashboardActivity.class, "STATS_VIEW"),
            new Feature("🪑", "Bàn & gọi món", TablesActivity.class, "ORDER"),
            new Feature("☕", "Pha chế", KitchenActivity.class, "KITCHEN"),
            new Feature("🧾", "Đơn hàng", HistoryActivity.class, "ORDER", "STATS_VIEW"),
            new Feature("💵", "Ca & két", ShiftActivity.class, "SHIFT_OPEN", "SHIFT_MANAGE"),
            new Feature("⏰", "Chấm công", AttendanceActivity.class, "ATTENDANCE", "HR_MANAGE"),
            new Feature("📅", "Lịch ca & đơn", HrActivity.class, "ATTENDANCE", "HR_MANAGE"),
            new Feature("🤖", "Trợ lý AI", ChatActivity.class, "AI_CHAT"),
            new Feature("📖", "Thực đơn & bàn", ManageActivity.class, "MENU_MANAGE"),
            new Feature("📦", "Kho nguyên liệu", InventoryActivity.class, "INVENTORY_MANAGE"),
            new Feature("👥", "Nhân viên", StaffActivity.class, "USER_MANAGE"),
            new Feature("🛡️", "Phân quyền", PermissionsActivity.class, "ADMIN"),
            new Feature("⚙️", "Cài đặt quán", SettingsActivity.class, "SETTINGS"),
            new Feature("🔔", "Thông báo", NotificationsActivity.class),
            new Feature("👤", "Tài khoản", AccountActivity.class),
    };

    private RowAdapter<Feature> adapter;
    private long unread;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Session.loggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        useList("AICF Coffee");
        getSupportActionBar().setDisplayHomeAsUpEnabled(false);
        list.setLayoutManager(new GridLayoutManager(this, 3));
        adapter = new RowAdapter<>(R.layout.item_tile, (row, f) -> row
                .icon(f.icon)
                .title(f.title)
                .pill(f.screen == NotificationsActivity.class && unread > 0 ? unread + " mới" : null, "bad")
                .click(() -> startActivity(new Intent(this, f.screen))));
        list.setAdapter(adapter);
        addHeader(Ui.title(this, ""), Ui.note(this, ""));
        PushService.register(this);
    }

    @Override
    protected void load() {
        showUser(me());
        call(ApiClient.auth().me(), u -> {
            Session.setUser(u);
            showUser(u);
        }, (m, s) -> { });
        call(ApiClient.shop().unread(), r -> {
            unread = r.unread;
            showUser(me());
        }, (m, s) -> { });
        call(ApiClient.shop().shop(), shop -> {
            setTitle(shop.name);
            if (shop.openNow != null) {
                getSupportActionBar().setSubtitle(shop.openNow ? "● Đang mở cửa" : "○ Ngoài giờ mở cửa");
            }
        }, (m, s) -> { });
    }

    private void showUser(Account.User u) {
        ((android.widget.TextView) header.getChildAt(0)).setText("Xin chào, " + u.fullName);
        ((android.widget.TextView) header.getChildAt(1)).setText("@" + u.username + " · " + u.roleLabel);
        List<Feature> allowed = new ArrayList<>();
        for (Feature f : FEATURES) {
            if (f.allowed()) {
                allowed.add(f);
            }
        }
        adapter.show(allowed);
    }
}
