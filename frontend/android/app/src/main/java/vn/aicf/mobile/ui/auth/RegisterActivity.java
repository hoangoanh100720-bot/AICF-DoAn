package vn.aicf.mobile.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.ui.MainActivity;
import vn.aicf.mobile.ui.common.BaseActivity;

public class RegisterActivity extends BaseActivity {

    private EditText fullName;
    private EditText username;
    private EditText email;
    private EditText phone;
    private EditText password;
    private EditText confirm;
    private TextView error;
    private Button create;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        setTitle("Tạo tài khoản chủ quán");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        fullName = findViewById(R.id.fullName);
        username = findViewById(R.id.username);
        email = findViewById(R.id.email);
        phone = findViewById(R.id.phone);
        password = findViewById(R.id.password);
        confirm = findViewById(R.id.confirm);
        error = findViewById(R.id.error);
        create = findViewById(R.id.create);
        create.setOnClickListener(v -> register());
    }

    @Override
    protected void load() {
        call(ApiClient.auth().setup(), setup -> {
            if (!setup.needsOwner) {
                ((TextView) findViewById(R.id.intro)).setText("Quán đã có chủ quán. Tài khoản nhân viên do chủ quán tạo ở mục Nhân viên. "
                        + "Hãy hỏi chủ quán tên đăng nhập và mật khẩu.");
                findViewById(R.id.form).setVisibility(View.GONE);
            }
        });
    }

    private String problem() {
        if (value(fullName).isEmpty()) {
            return "Vui lòng nhập họ tên";
        }
        if (!value(username).matches("[a-zA-Z0-9._-]{3,40}")) {
            return "Tên đăng nhập dài 3-40 ký tự: chữ không dấu, số, dấu . _ -";
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(value(email)).matches()) {
            return "Email không hợp lệ";
        }
        if (password.getText().length() < 6) {
            return "Mật khẩu cần ít nhất 6 ký tự";
        }
        if (!password.getText().toString().equals(confirm.getText().toString())) {
            return "Mật khẩu nhập lại không khớp";
        }
        return null;
    }

    private void register() {
        String problem = problem();
        error.setText(problem);
        error.setVisibility(problem == null ? View.GONE : View.VISIBLE);
        if (problem != null) {
            return;
        }
        create.setEnabled(false);
        call(ApiClient.auth().register(ApiClient.body(
                "fullName", value(fullName), "username", value(username), "email", value(email),
                "phone", value(phone).isEmpty() ? null : value(phone), "password", password.getText().toString())), auth -> {
            Session.signIn(auth);
            toast("Đã tạo tài khoản chủ quán. Xin chào, " + auth.user.fullName + "!");
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        }, (message, status) -> {
            error.setText(message);
            error.setVisibility(View.VISIBLE);
            create.setEnabled(true);
        });
    }

    private static String value(EditText e) {
        return e.getText().toString().trim();
    }
}
