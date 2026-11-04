package vn.aicf.mobile;

import static androidx.test.espresso.web.assertion.WebViewAssertions.webMatches;
import static androidx.test.espresso.web.sugar.Web.onWebView;
import static androidx.test.espresso.web.webdriver.DriverAtoms.clearElement;
import static androidx.test.espresso.web.webdriver.DriverAtoms.findElement;
import static androidx.test.espresso.web.webdriver.DriverAtoms.getText;
import static androidx.test.espresso.web.webdriver.DriverAtoms.webClick;
import static androidx.test.espresso.web.webdriver.DriverAtoms.webKeys;
import static org.hamcrest.Matchers.containsString;

import androidx.test.espresso.web.webdriver.Locator;
import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * KIỂM THỬ GIAO DIỆN (Espresso Web) - chạy trên máy ảo / điện thoại thật từ Android Studio:
 * chuột phải file này -> Run 'LoginScreenTest'  (hoặc: cd frontend/android -> gradlew :app:connectedDebugAndroidTest).
 *
 * <pre>
 *   Yêu cầu của đề                                                    Bài kiểm thử
 *   4. Ứng dụng có màn hình chính hiển thị màn hình đăng nhập          mainScreenIsLoginScreen
 *   5. Nhập thông tin để đăng nhập                                     loginWithAccount
 *      ... có thể chọn vào quên mật khẩu                               forgotPasswordOpensEmailForm
 *      ... hoặc đăng ký tài khoản mới                                  registerLinkOpensRegisterScreen, registerValidatesInput
 * </pre>
 * Mỗi bài chạy trên app SẠCH (AndroidX Test Orchestrator xóa dữ liệu app trước mỗi bài, xem app/build.gradle),
 * nên luôn bắt đầu từ trạng thái chưa đăng nhập.
 *
 * <p>Riêng {@link #loginWithAccount} cần backend đang chạy (cd backend -> run.cmd) để máy ảo gọi được
 * http://10.0.2.2:8090. Các bài còn lại chỉ kiểm tra giao diện, không cần backend.
 *
 * <p>Giao diện app là trang web chạy trong WebView (Capacitor), nên dùng Espresso WEB: tìm phần tử theo id / CSS
 * trong trang (vd. #username) thay vì theo id của View Android.
 */
@RunWith(AndroidJUnit4.class)
public class LoginScreenTest {

    /** Mở MainActivity (màn hình chính của app) trước mỗi bài kiểm thử. */
    @Rule
    public ActivityScenarioRule<MainActivity> activity = new ActivityScenarioRule<>(MainActivity.class);

    private static final long TIMEOUT_MS = 20_000;

    // ---------------------------------------------------------------- 4. Màn hình chính

    @Test
    public void mainScreenIsLoginScreen() {
        waitFor("#login-screen");
        // Có đủ: ô email / tên đăng nhập, ô mật khẩu, nút Đăng nhập, liên kết Quên mật khẩu và Đăng ký
        waitFor("#username");
        waitFor("#password");
        waitForText("#btn-login", "Đăng nhập");
        waitForText("#forgot-link", "Quên mật khẩu");
        waitForText("#register-link", "Đăng ký");
    }

    // ---------------------------------------------------------------- 5. Nhập thông tin để đăng nhập

    @Test
    public void loginWithAccount() {
        waitFor("#username");
        type("#username", "nhanvien");
        type("#password", "nhanvien123");
        click("#btn-login");
        // Đăng nhập thành công -> rời màn đăng nhập, hiện thanh điều hướng dưới với mục "Bàn"
        waitForText("a[data-tab='tables']", "Bàn");
    }

    @Test
    public void loginWithWrongInputShowsError() {
        waitFor("#btn-login");
        click("#btn-login");   // bỏ trống cả 2 ô
        waitForText("#login-error", "Vui lòng nhập");
    }

    // ---------------------------------------------------------------- 5. ... chọn Quên mật khẩu

    @Test
    public void forgotPasswordOpensEmailForm() {
        waitFor("#forgot-link");
        type("#username", "ban@gmail.com");
        click("#forgot-link");
        // Hộp thoại "Quên mật khẩu" có ô email (điền sẵn email vừa nhập) và nút gửi email
        waitForText(".st-sheet h2", "Quên mật khẩu");
        waitFor(".st-sheet input[name='email']");
        waitForText(".st-sheet-foot button", "Gửi email đặt lại mật khẩu");
    }

    // ---------------------------------------------------------------- 5. ... chọn Đăng ký tài khoản mới

    @Test
    public void registerLinkOpensRegisterScreen() {
        waitFor("#register-link");
        click("#register-link");
        waitFor("#register-screen");
        waitFor("#reg-name");
        waitFor("#reg-email");
        waitFor("#reg-password");
        waitFor("#reg-confirm");
        waitForText("#btn-register", "Đăng ký");
        // Quay lại màn đăng nhập
        click("#login-link");
        waitFor("#login-screen");
    }

    @Test
    public void registerValidatesInput() {
        waitFor("#register-link");
        click("#register-link");
        waitFor("#reg-name");
        type("#reg-name", "Nguyễn Văn An");
        type("#reg-email", "an@gmail.com");
        type("#reg-password", "123456");
        type("#reg-confirm", "654321");
        click("#btn-register");
        waitForText("#register-error", "không khớp");
    }

    // ---------------------------------------------------------------- Hàm phụ

    /** Chờ tới khi phần tử (CSS selector) xuất hiện trong trang - trang web nạp không tức thì. */
    private static void waitFor(String css) {
        retry(() -> onWebView().withElement(findElement(Locator.CSS_SELECTOR, css)));
    }

    /** Chờ tới khi phần tử xuất hiện VÀ chứa đoạn chữ cho trước. */
    private static void waitForText(String css, String text) {
        retry(() -> onWebView().withElement(findElement(Locator.CSS_SELECTOR, css))
                .check(webMatches(getText(), containsString(text))));
    }

    private static void type(String css, String text) {
        onWebView().withElement(findElement(Locator.CSS_SELECTOR, css)).perform(clearElement()).perform(webKeys(text));
    }

    private static void click(String css) {
        onWebView().withElement(findElement(Locator.CSS_SELECTOR, css)).perform(webClick());
    }

    private static void retry(Runnable step) {
        long end = System.currentTimeMillis() + TIMEOUT_MS;
        while (true) {
            try {
                step.run();
                return;
            } catch (RuntimeException | AssertionError e) {
                if (System.currentTimeMillis() > end) {
                    throw e;
                }
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }
}
