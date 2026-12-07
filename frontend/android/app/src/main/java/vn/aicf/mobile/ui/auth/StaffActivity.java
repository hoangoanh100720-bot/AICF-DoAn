package vn.aicf.mobile.ui.auth;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.model.Account;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

public class StaffActivity extends BaseActivity {

    private RowAdapter<Account.User> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Nhân viên");
        addHeader(Ui.note(this, Session.isAdmin()
                ? "Chủ quán quản lý mọi tài khoản và xem được mật khẩu của từng người (chạm vào 1 người)."
                : "Bạn tạo và khóa được tài khoản Thu ngân, Pha chế, Phục vụ, Giao hàng."));
        adapter = new RowAdapter<>((row, u) -> {
            boolean editable = Session.isAdmin() || Fmt.STAFF_ROLES.contains(u.role);
            row.title(u.fullName + (u.id == me().id ? " (bạn)" : ""))
                    .sub("@" + u.username + (u.email != null ? " · " + u.email : "") + (u.phone != null ? " · " + u.phone : ""))
                    .rightPill(u.roleLabel, "ADMIN".equals(u.role) ? "info" : "MANAGER".equals(u.role) ? "warn" : "")
                    .pill(!u.active ? "Đã khóa" : u.email == null ? "Thiếu email" : null, u.active ? "warn" : "bad");
            if (editable) {
                row.click(() -> edit(u));
            }
        });
        list.setAdapter(adapter);
        showFab("Tạo tài khoản", this::create);
    }

    @Override
    protected void load() {
        call(ApiClient.auth().users(), users -> {
            adapter.show(users);
            showEmpty(users.isEmpty(), "Chưa có tài khoản");
        });
    }

    private String[] roleValues() {
        List<String> roles = Session.isAdmin() ? new ArrayList<>(Fmt.ROLES.keySet()) : Fmt.STAFF_ROLES;
        return roles.toArray(new String[0]);
    }

    private String[] roleLabels(String[] values) {
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = Fmt.ROLES.get(values[i]);
        }
        return labels;
    }

    private void create() {
        String[] roles = roleValues();
        new FormDialog(this, "Tạo tài khoản")
                .text("fullName", "Họ tên", null).required()
                .plain("username", "Tên đăng nhập", null).required().hint("Chữ không dấu, số, dấu . _ -")
                .email("email", "Email (Gmail)", null).required()
                .hint("Quên mật khẩu thì mật khẩu mới gửi về email này; đăng nhập bằng email này cũng được")
                .password("password", "Mật khẩu ban đầu (ít nhất 6 ký tự)").required()
                .hint(Session.isAdmin() ? "Bạn xem lại được mật khẩu này bất cứ lúc nào." : "Chủ quán xem lại được mật khẩu này.")
                .select("role", "Vai trò", roles, roleLabels(roles), "CASHIER")
                .phone("phone", "Số điện thoại", null)
                .show("Tạo tài khoản", f -> ApiClient.auth().createUser(ApiClient.body(
                        "fullName", f.text("fullName"), "username", f.text("username"), "email", f.text("email"),
                        "password", f.text("password"), "role", f.text("role"), "phone", f.text("phone"))), u -> {
                    toast("Đã tạo tài khoản " + u.username);
                    load();
                });
    }

    private void edit(Account.User u) {
        String[] roles = roleValues();
        if (!java.util.Arrays.asList(roles).contains(u.role)) {
            roles = new String[]{u.role};
        }
        new FormDialog(this, u.fullName)
                .extra(Session.isAdmin() ? passwordReveal(u) : null)
                .text("fullName", "Họ tên", u.fullName).required()
                .email("email", "Email (Gmail)", u.email).required()
                .phone("phone", "Số điện thoại", u.phone)
                .select("role", "Vai trò", roles, roleLabels(roles), u.role)
                .toggle("active", "Cho phép đăng nhập", u.active).hint("Tắt khi nhân viên nghỉ việc (giữ lại lịch sử đơn)")
                .password("newPassword", "Cấp lại mật khẩu").hint("Để trống = giữ mật khẩu cũ")
                .show("Lưu", f -> ApiClient.auth().updateUser(u.id, ApiClient.body(
                        "fullName", f.text("fullName"), "email", f.text("email"), "phone", f.text("phone"),
                        "role", f.text("role"), "active", f.bool("active"), "newPassword", f.text("newPassword"))), saved -> {
                    toast("Đã cập nhật " + saved.fullName);
                    load();
                });
    }

    // Chủ quán xem được mật khẩu hiện tại, kể cả mật khẩu mới nhân viên vừa nhận qua email "Quên mật khẩu"
    private LinearLayout passwordReveal(Account.User u) {
        TextView shown = Ui.title(this, "Mật khẩu hiện tại: ••••••");
        LinearLayout box = Ui.column(this, shown);
        box.addView(Ui.outline(this, "Xem mật khẩu", v -> call(ApiClient.auth().password(u.id), p -> {
            shown.setText(p.password != null ? "Mật khẩu hiện tại: " + p.password
                    : "Chưa biết (tài khoản tạo trước khi có chức năng này): nhập \"Cấp lại mật khẩu\" bên dưới rồi lưu");
            v.setEnabled(false);
        })));
        return box;
    }
}
