package vn.aicf.mobile.ui.system;

import android.os.Bundle;
import android.view.View;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Shop;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Ui;

// Cài đặt quán: thông tin quán, tài khoản nhận tiền (VietQR), SePay, Gmail gửi thư, Trợ lý AI.
public class SettingsActivity extends BaseActivity {

    private static final String[][] BANKS = {
            {"970436", "Vietcombank"}, {"970415", "VietinBank"}, {"970418", "BIDV"}, {"970405", "Agribank"},
            {"970407", "Techcombank"}, {"970422", "MB Bank"}, {"970416", "ACB"}, {"970432", "VPBank"},
            {"970423", "TPBank"}, {"970403", "Sacombank"}, {"970441", "VIB"}, {"970443", "SHB"},
            {"970437", "HDBank"}, {"970448", "OCB"}, {"970426", "MSB"}, {"970440", "SeABank"},
            {"970431", "Eximbank"}, {"970449", "LPBank"}, {"970428", "Nam A Bank"}, {"970409", "Bac A Bank"},
            {"970412", "PVcomBank"}, {"970425", "ABBANK"}, {"970452", "KienlongBank"}, {"970419", "NCB"}};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useScroll("Cài đặt quán");
    }

    @Override
    protected void load() {
        call(ApiClient.shop().shop(), shop -> call(ApiClient.shop().bank(), bank -> call(ApiClient.shop().sepay(), sepay ->
                call(ApiClient.shop().mail(), mail -> call(ApiClient.shop().ai(), ai -> draw(shop, bank, sepay, mail, ai))))));
    }

    private void draw(Shop.Info shop, Shop.Bank bank, Shop.SePay sepay, Shop.Mail mail, Shop.Ai ai) {
        content.removeAllViews();
        content.addView(section("🏠 Thông tin quán",
                shop.name + "\n" + orDash(shop.address) + "\nGiờ mở cửa: " + orDash(shop.hours), null, "", () -> editShop(shop)));
        content.addView(section("🏦 Tài khoản nhận tiền (VietQR)",
                bank.configured ? bank.bankName + " · " + bank.accountNo + (bank.accountName == null ? "" : "\n" + bank.accountName) : "Chưa cài",
                bank.configured ? "Thu tiền bằng Chuyển khoản sẽ hiện mã VietQR." : "Chưa có tài khoản nhận tiền: màn Thanh toán chưa hiện mã VietQR.",
                bank.configured ? "ok" : "info", () -> editBank(bank),
                sepay.apiTokenSet ? Ui.outline(this, "Lấy tài khoản đã liên kết trên SePay", v -> call(ApiClient.shop().saveBank(ApiClient.body("fromSePay", true)), b -> {
                    toast("Đã lấy từ SePay: " + b.bankName + " · " + b.accountNo);
                    load();
                })) : null));
        content.addView(section("⚡ Tự xác nhận chuyển khoản (SePay)",
                sepay.apiTokenSet ? "✓ Đã có API Token" : "Chưa nối SePay",
                sepay.apiTokenSet ? "Lúc hiện mã QR, app hỏi SePay 4 giây 1 lần, tiền về đủ thì tự ghi đã thu."
                        : "Nhân viên tự kiểm tra tiền về rồi bấm xác nhận.",
                sepay.apiTokenSet ? "ok" : "info", () -> editSepay(sepay),
                sepay.apiTokenSet ? Ui.outline(this, "Tắt SePay", v -> call(ApiClient.shop().saveSepay(ApiClient.body("clear", true)), r -> {
                    toast("Đã tắt SePay");
                    load();
                })) : null));
        content.addView(section("✉️ Email gửi thư (Quên mật khẩu)",
                mail.gmail == null ? "Chưa cài" : mail.gmail,
                mail.ready ? "Nhân viên bấm \"Quên mật khẩu\" sẽ nhận mật khẩu mới qua email."
                        : "Nhân viên quên mật khẩu thì app báo cho bạn, bạn xem / cấp lại ở mục Nhân viên.",
                mail.ready ? "ok" : "warn", () -> editMail(mail),
                mail.ready ? Ui.outline(this, "Tắt gửi thư", v -> call(ApiClient.shop().saveMail(ApiClient.body("clear", true)), r -> {
                    toast("Đã tắt gửi thư");
                    load();
                })) : null));
        content.addView(section("🤖 Trợ lý AI",
                "Model: " + orDash(ai.geminiModel) + "\nKhóa API: " + (ai.geminiKeySet ? "✓ đã có" : "chưa có"),
                "LLM".equals(shop.aiMode) ? "Trợ lý đang dùng AI thật (Gemini)."
                        : "Trợ lý đang ở chế độ cơ bản (trả lời theo từ khóa). Nhập khóa API để dùng AI thật.",
                "LLM".equals(shop.aiMode) ? "ok" : "warn", () -> editAi(ai)));
        content.addView(Ui.pill(this, shop.firebaseEnabled ? "Firebase đã kết nối: thông báo đẩy đang bật."
                : "Máy chủ chưa cấu hình Firebase: thông báo chỉ có trong app.", shop.firebaseEnabled ? "ok" : "info"));
    }

    private View section(String title, String value, String alert, String kind, Runnable edit, View... extra) {
        View[] views = new View[4 + extra.length];
        views[0] = Ui.title(this, title);
        views[1] = Ui.note(this, value);
        views[2] = alert == null ? null : Ui.pill(this, alert, kind);
        views[3] = Ui.button(this, "Sửa", v -> edit.run());
        System.arraycopy(extra, 0, views, 4, extra.length);
        return Ui.card(this, views);
    }

    private static String orDash(String s) {
        return s == null || s.isEmpty() ? "—" : s;
    }

    private void editShop(Shop.Info shop) {
        new FormDialog(this, "Thông tin quán")
                .text("name", "Tên quán", shop.name).required()
                .text("address", "Địa chỉ", shop.address)
                .text("hours", "Giờ mở cửa", shop.hours).hint("Dạng \"7:00 - 22:00\" để app tự hiện \"Đang mở cửa\"")
                .show("Lưu", f -> ApiClient.shop().saveShop(ApiClient.body("name", f.text("name"), "address", f.text("address"),
                        "hours", f.text("hours"))), r -> {
                    toast("Đã lưu thông tin quán");
                    load();
                });
    }

    private void editBank(Shop.Bank bank) {
        String[] bins = new String[BANKS.length];
        String[] labels = new String[BANKS.length];
        for (int i = 0; i < BANKS.length; i++) {
            bins[i] = BANKS[i][0];
            labels[i] = BANKS[i][1] + " (" + BANKS[i][0] + ")";
        }
        new FormDialog(this, "Tài khoản nhận tiền")
                .select("bankBin", "Ngân hàng", bins, labels, bank.configured ? bank.bankBin : "970436")
                .text("accountNo", "Số tài khoản", bank.accountNo).required()
                .text("accountName", "Tên chủ tài khoản", bank.accountName).hint("Viết như trên thẻ; app tự đổi sang chữ HOA")
                .show("Lưu", f -> {
                    String bin = f.text("bankBin");
                    String name = "";
                    for (String[] b : BANKS) {
                        if (b[0].equals(bin)) {
                            name = b[1];
                        }
                    }
                    return ApiClient.shop().saveBank(ApiClient.body("bankBin", bin, "bankName", name,
                            "accountNo", f.text("accountNo"), "accountName", f.text("accountName")));
                }, r -> {
                    toast("Đã lưu tài khoản nhận tiền. Thu tiền bằng Chuyển khoản sẽ hiện mã VietQR.");
                    load();
                });
    }

    private void editSepay(Shop.SePay sepay) {
        new FormDialog(this, "SePay")
                .password("apiToken", "API Token SePay")
                .hint(sepay.apiTokenSet ? "✓ Đã có token - để trống để giữ nguyên" : "my.sepay.vn → Cấu hình công ty → API Access → + Thêm API")
                .show("Lưu", f -> ApiClient.shop().saveSepay(ApiClient.body("apiToken", f.text("apiToken"))), r -> {
                    toast("Đã lưu SePay. Thu Chuyển khoản sẽ tự báo khi tiền về.");
                    load();
                });
    }

    private void editMail(Shop.Mail mail) {
        new FormDialog(this, "Email gửi thư")
                .email("gmail", "Gmail của quán", mail.gmail).required()
                .password("appPassword", "Mật khẩu ứng dụng (16 ký tự)")
                .hint((mail.ready ? "✓ Đã có - để trống để giữ nguyên. " : "")
                        + "Tạo tại myaccount.google.com → Bảo mật → Xác minh 2 bước → Mật khẩu ứng dụng")
                .show("Lưu", f -> ApiClient.shop().saveMail(ApiClient.body("gmail", f.text("gmail"), "appPassword", f.text("appPassword"))), r -> {
                    toast("Đã lưu. Máy chủ vừa gửi thử 1 email tới " + r.gmail + ".");
                    load();
                });
    }

    private void editAi(Shop.Ai ai) {
        new FormDialog(this, "Trợ lý AI")
                .plain("geminiModel", "Model Gemini", ai.geminiModel)
                .password("geminiApiKey", "Khóa API Gemini")
                .hint(ai.geminiKeySet ? "✓ Đã có khóa - để trống để giữ nguyên" : "Chưa có khóa (lấy tại aistudio.google.com)")
                .show("Lưu", f -> ApiClient.shop().saveAi(ApiClient.body("geminiModel", f.text("geminiModel"), "geminiApiKey", f.text("geminiApiKey"))), r -> {
                    toast("Đã lưu cấu hình AI");
                    load();
                });
    }
}
