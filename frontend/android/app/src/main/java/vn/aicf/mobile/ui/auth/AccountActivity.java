package vn.aicf.mobile.ui.auth;

import android.content.Intent;
import android.os.Bundle;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.model.Account;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Ui;
import vn.aicf.mobile.ui.system.PushService;

public class AccountActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useScroll("Tài khoản");
    }

    @Override
    protected void load() {
        stopRefreshing();
        Account.User u = me();
        content.removeAllViews();
        content.addView(Ui.card(this,
                Ui.big(this, u.fullName, 20),
                Ui.note(this, "@" + u.username + " · " + u.roleLabel),
                Ui.note(this, (u.email == null ? "Chưa có email" : u.email) + (u.phone == null ? "" : " · " + u.phone))));
        content.addView(Ui.button(this, "Sửa hồ sơ", v -> editProfile()));
        content.addView(Ui.button(this, u.hasPassword ? "Đổi mật khẩu" : "Đặt mật khẩu", v -> changePassword()));
        content.addView(Ui.outline(this, "Đăng xuất", v -> logout()));
    }

    private void editProfile() {
        Account.User u = me();
        new FormDialog(this, "Sửa hồ sơ")
                .text("fullName", "Họ tên", u.fullName).required()
                .phone("phone", "Số điện thoại", u.phone)
                .email("email", "Email", u.email).required().hint("Quên mật khẩu thì mật khẩu mới gửi về email này")
                .show("Lưu", f -> ApiClient.auth().updateMe(ApiClient.body(
                        "fullName", f.text("fullName"), "phone", f.text("phone"), "email", f.text("email"))), saved -> {
                    Session.setUser(saved);
                    toast("Đã lưu hồ sơ");
                    load();
                });
    }

    private void changePassword() {
        FormDialog form = new FormDialog(this, "Đổi mật khẩu");
        if (me().hasPassword) {
            form.password("currentPassword", "Mật khẩu hiện tại").required();
        }
        form.password("newPassword", "Mật khẩu mới (ít nhất 6 ký tự)").required()
                .show("Đổi mật khẩu", f -> ApiClient.auth().changePassword(ApiClient.body(
                        "currentPassword", me().hasPassword ? f.text("currentPassword") : null, "newPassword", f.text("newPassword"))),
                        ok -> toast("Đã đổi mật khẩu"));
    }

    private void logout() {
        Ui.confirm(this, "Đăng xuất", "Đăng xuất khỏi tài khoản này?", "Đăng xuất", () -> PushService.unregister(() -> {
            Session.signOut();
            startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        }));
    }
}
