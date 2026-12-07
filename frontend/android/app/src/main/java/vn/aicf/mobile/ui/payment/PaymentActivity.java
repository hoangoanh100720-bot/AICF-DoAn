package vn.aicf.mobile.ui.payment;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.Map;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Ui;

// Thu tiền 1 bill: Tiền mặt (tính tiền thối) hoặc Chuyển khoản (mã VietQR, SePay tự báo khi tiền về).
public class PaymentActivity extends BaseActivity {

    private static final long[] NOTES = {50_000, 100_000, 200_000, 500_000};

    private long orderId;
    private Orders.Order order;
    private boolean transfer;
    private boolean done;
    private boolean qrLoaded;
    private LinearLayout pane;
    private LinearLayout cashPane;
    private LinearLayout transferPane;
    private EditText received;
    private TextView change;
    private TextView sepayStatus;
    private Button payButton;
    private final Handler poller = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::checkSePay;

    public static Intent open(Context c, long orderId) {
        return new Intent(c, PaymentActivity.class).putExtra("orderId", orderId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        orderId = getIntent().getLongExtra("orderId", -1);
        useScroll("Thu tiền");
        refresh.setEnabled(false);
    }

    @Override
    protected void load() {
        if (order != null) {
            startPolling();
            return;
        }
        call(ApiClient.order().get(orderId), o -> {
            order = o;
            if (o.paid) {
                showDone(o);
            } else {
                draw();
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        poller.removeCallbacks(poll);
    }

    private void draw() {
        long total = order.totalAmount;
        content.removeAllViews();
        content.addView(Ui.note(this, "Đơn " + order.code + " · " + order.place() + " · " + order.itemCount + " món"));
        TextView big = Ui.big(this, Fmt.money(total), 34);
        big.setGravity(Gravity.CENTER);
        content.addView(big);

        ChipGroup methods = new ChipGroup(this);
        methods.setSingleSelection(true);
        methods.setSelectionRequired(true);
        Chip cash = chip("💵 Tiền mặt", true);
        Chip bank = chip("🏦 Chuyển khoản", false);
        methods.addView(cash);
        methods.addView(bank);
        cash.setOnClickListener(v -> select(false));
        bank.setOnClickListener(v -> select(true));
        content.addView(methods);

        pane = Ui.column(this);
        content.addView(pane);
        cashPane = cashPane(total);
        transferPane = Ui.column(this, Ui.note(this, "Đang tạo mã VietQR…"));
        payButton = Ui.button(this, "Xác nhận đã thu " + Fmt.money(total), v -> pay());
        setBottom(payButton);
        select(false);
    }

    private Chip chip(String text, boolean checked) {
        Chip c = new Chip(this);
        c.setText(text);
        c.setCheckable(true);
        c.setChecked(checked);
        return c;
    }

    private LinearLayout cashPane(long total) {
        received = new EditText(this);
        received.setHint("Tiền khách đưa (bỏ trống nếu đưa đủ)");
        received.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        change = Ui.title(this, "");
        Ui.onChange(received, s -> showChange(total));
        ChipGroup quick = new ChipGroup(this);
        quick.addView(quickChip("Đủ tiền", total));
        for (long note : NOTES) {
            if (note >= total) {
                quick.addView(quickChip(Fmt.shortMoney(note), note));
            }
        }
        return Ui.column(this, Ui.card(this, Ui.note(this, "Tiền khách đưa"), received, quick, change));
    }

    private Chip quickChip(String text, long value) {
        Chip c = new Chip(this);
        c.setText(text);
        c.setOnClickListener(v -> received.setText(String.valueOf(value)));
        return c;
    }

    private void showChange(long total) {
        long r = Fmt.parseMoney(received.getText().toString());
        if (r == 0) {
            change.setText("");
        } else if (r < 0) {
            change.setText("Số tiền chưa đúng (ví dụ: 200000 hoặc 200k)");
            change.setTextColor(Ui.color(this, "bad"));
        } else if (r >= total) {
            change.setText("Tiền thối: " + Fmt.money(r - total));
            change.setTextColor(Ui.color(this, "ok"));
        } else {
            change.setText("Còn thiếu: " + Fmt.money(total - r));
            change.setTextColor(Ui.color(this, "bad"));
        }
    }

    private void select(boolean toTransfer) {
        transfer = toTransfer;
        pane.removeAllViews();
        pane.addView(transfer ? transferPane : cashPane);
        poller.removeCallbacks(poll);
        if (transfer && !qrLoaded) {
            loadQr();
        } else {
            startPolling();
        }
    }

    private void loadQr() {
        qrLoaded = true;
        sepayStatus = Ui.note(this, "");
        call(ApiClient.order().vietQr(orderId), qr -> {
            transferPane.removeAllViews();
            if (qr.amount != order.totalAmount) {
                transferPane.addView(Ui.pill(this, "Bill vừa thay đổi (tổng mới " + Fmt.money(qr.amount) + "). Quay lại và mở lại Thu tiền.", "bad"));
            }
            ImageView image = new ImageView(this);
            image.setImageBitmap(qrBitmap(qr.payload, Ui.dp(this, 240)));
            image.setAdjustViewBounds(true);
            transferPane.addView(Ui.card(this, image,
                    Ui.title(this, (qr.bankName != null ? qr.bankName : "Ngân hàng " + qr.bankBin) + " · " + qr.accountNo),
                    qr.accountName == null ? null : Ui.note(this, qr.accountName),
                    Ui.title(this, "Số tiền " + Fmt.money(qr.amount) + " · Nội dung " + qr.content),
                    Ui.note(this, "Khách mở app ngân hàng / MoMo / ZaloPay → Quét QR → xác nhận. Quán đã nối SePay thì app tự báo khi tiền về; "
                            + "chưa nối thì thấy tiền về đúng số tiền và nội dung rồi mới bấm xác nhận bên dưới."),
                    sepayStatus));
            startPolling();
        }, (message, status) -> {
            qrLoaded = false;
            transferPane.removeAllViews();
            transferPane.addView(Ui.card(this, Ui.note(this, message),
                    Ui.note(this, "Vẫn thu được: khách chuyển khoản thủ công, kiểm tra tiền về rồi bấm xác nhận.")));
        });
    }

    private static Bitmap qrBitmap(String payload, int size) {
        try {
            BitMatrix m = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size,
                    Map.of(EncodeHintType.MARGIN, 1, EncodeHintType.CHARACTER_SET, "UTF-8"));
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565);
            for (int x = 0; x < size; x++) {
                for (int y = 0; y < size; y++) {
                    bmp.setPixel(x, y, m.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private void startPolling() {
        poller.removeCallbacks(poll);
        if (transfer && qrLoaded && !done && sepayStatus != null) {
            poller.post(poll);
        }
    }

    // Hỏi SePay 4 giây 1 lần, chỉ khi đang mở tab Chuyển khoản và màn hình đang hiện
    private void checkSePay() {
        ApiClient.send(ApiClient.order().sepayCheck(orderId), r -> {
            if (!alive() || done || !transfer) {
                return;
            }
            if (r.paid) {
                toast("Đã nhận tiền chuyển khoản " + Fmt.money(r.order.totalAmount));
                showDone(r.order);
                return;
            }
            if (!r.autoConfirm) {
                sepayStatus.setText("Chưa nối SePay – chủ quán vào Cài đặt quán → SePay để app tự báo khi tiền về.");
                return;
            }
            sepayStatus.setText("⏳ " + r.message);
            poller.postDelayed(poll, 4000);
        }, (message, status) -> {
            if (alive() && !done && transfer) {
                sepayStatus.setText("Chưa hỏi được SePay: " + message);
                poller.postDelayed(poll, 4000);
            }
        });
    }

    private void pay() {
        long total = order.totalAmount;
        Long amount = null;
        if (!transfer) {
            long r = Fmt.parseMoney(received.getText().toString());
            if (r < 0) {
                toast("Số tiền khách đưa chưa đúng (ví dụ: 200000, 200.000 hoặc 200k).");
                return;
            }
            if (r > 0 && r < total) {
                toast("Tiền khách đưa chưa đủ.");
                return;
            }
            amount = r > 0 ? r : null;
        }
        payButton.setEnabled(false);
        call(ApiClient.order().pay(orderId, ApiClient.body("paymentMethod", transfer ? "BANK_TRANSFER" : "CASH",
                "amountReceived", amount, "expectedTotal", total)), this::showDone, (message, status) -> {
            // 409 khác "Chưa mở ca" = bill vừa đổi / đã được thu ở máy khác: đóng màn này để bill tải lại
            if (status == 409 && !message.startsWith("Chưa mở ca")) {
                toast(message);
                setResult(RESULT_OK);
                finish();
                return;
            }
            Ui.alert(this, message);
            payButton.setEnabled(true);
        });
    }

    private void showDone(Orders.Order paid) {
        done = true;
        poller.removeCallbacks(poll);
        setResult(RESULT_OK);
        setTitle("Đã thu tiền");
        content.removeAllViews();
        TextView big = Ui.big(this, "✓ " + Fmt.money(paid.totalAmount), 34);
        big.setGravity(Gravity.CENTER);
        big.setTextColor(Ui.color(this, "ok"));
        content.addView(Ui.card(this, big,
                paid.changeAmount != null && paid.changeAmount > 0 ? Ui.big(this, "Tiền thối cho khách: " + Fmt.money(paid.changeAmount), 18) : null,
                Ui.note(this, "COMPLETED".equals(paid.status) ? "Bill đã hoàn tất, bàn trống trở lại."
                        : "Đã thu tiền trước. Bill còn mở tới khi mang đồ ra cho khách.")));
        setBottom(Ui.button(this, "Xong", v -> finish()));
    }
}
