package vn.aicf.mobile.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.model.Account;
import vn.aicf.mobile.ui.MainActivity;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;

public class LoginActivity extends BaseActivity {

    private EditText username;
    private EditText password;
    private TextView error;
    private Button login;
    private Button register;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        username = findViewById(R.id.username);
        password = findViewById(R.id.password);
        error = findViewById(R.id.error);
        login = findViewById(R.id.login);
        register = findViewById(R.id.register);

        showError(getIntent().getStringExtra("message"));
        login.setOnClickListener(v -> login());
        findViewById(R.id.forgot).setOnClickListener(v -> forgotPassword());
        register.setOnClickListener(v -> startActivity(new Intent(this, RegisterActivity.class)));
    }

    @Override
    protected void load() {
        call(ApiClient.shop().shop(), shop -> ((TextView) findViewById(R.id.shopName)).setText(shop.name), (m, s) -> { });
        call(ApiClient.auth().setup(), setup -> register.setVisibility(setup.needsOwner ? View.VISIBLE : View.GONE), (m, s) -> { });
    }

    private void login() {
        String id = username.getText().toString().trim();
        String pass = password.getText().toString();
        if (id.isEmpty() || pass.isEmpty()) {
            showError("Vui lòng nhập tên đăng nhập (hoặc email) và mật khẩu.");
            return;
        }
        showError(null);
        login.setEnabled(false);
        login.setText("Đang đăng nhập…");
        call(ApiClient.auth().login(ApiClient.body("username", id, "password", pass)), this::signedIn, (message, status) -> {
            showError(message);
            login.setEnabled(true);
            login.setText("Đăng nhập");
        });
    }

    private void signedIn(Account.AuthResponse auth) {
        Session.signIn(auth);
        toast("Xin chào, " + auth.user.fullName + "!");
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void forgotPassword() {
        new FormDialog(this, "Quên mật khẩu")
                .text("login", "Tên đăng nhập hoặc email", username.getText().toString().trim()).required()
                .hint("Mật khẩu mới được gửi về email chủ quán đã lưu cho tài khoản này. Mật khẩu cũ sẽ không dùng được nữa.")
                .show("Gửi mật khẩu mới", f -> ApiClient.auth().forgotPassword(ApiClient.body("login", f.text("login"))),
                        r -> toast("Đã gửi mật khẩu mới tới " + r.sentTo + ". Mở hộp thư (cả mục Spam) rồi đăng nhập lại."));
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }
}
