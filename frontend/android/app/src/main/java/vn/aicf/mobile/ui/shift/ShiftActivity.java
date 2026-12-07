package vn.aicf.mobile.ui.shift;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Cash;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Ui;

// Ca & két: mở ca (tiền đầu ca), thu thêm / chi ra, đóng ca đếm tiền so với số két phải có; quản lý xem lịch sử ca.
public class ShiftActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useScroll("Ca & két");
        every(30_000);
    }

    @Override
    protected void load() {
        call(ApiClient.shift().current(), cur -> {
            content.removeAllViews();
            if (cur == null) {
                closedView();
            } else {
                openView(cur);
            }
            if (can("SHIFT_MANAGE")) {
                call(ApiClient.shift().history(30), rows -> {
                    content.addView(Ui.big(this, "Lịch sử ca", 18));
                    for (Cash.Shift s : rows) {
                        TextView diff = diffPill(s);
                        View card = Ui.card(this, Ui.row(this, Ui.title(this, "Ca #" + s.id + " · " + Fmt.dateTime(s.openedAt)), diff),
                                Ui.note(this, "Mở: " + s.openedByName + (s.closedByName != null ? " · Đóng: " + s.closedByName + " " + Fmt.dateTime(s.closedAt) : "")),
                                Ui.note(this, "Két phải có " + Fmt.money(s.expectedCash) + (s.countedCash != null ? " · Đếm được " + Fmt.money(s.countedCash) : "")));
                        card.setOnClickListener(v -> detail(s.id));
                        content.addView(card);
                    }
                    if (rows.isEmpty()) {
                        content.addView(Ui.note(this, "Chưa có ca nào."));
                    }
                });
            }
        });
    }

    private TextView diffPill(Cash.Shift s) {
        if ("OPEN".equals(s.status) || s.difference == null) {
            return Ui.pill(this, "Đang mở", "info");
        }
        if (s.difference == 0) {
            return Ui.pill(this, "Khớp", "ok");
        }
        return s.difference < 0 ? Ui.pill(this, "Thiếu " + Fmt.money(-s.difference), "bad") : Ui.pill(this, "Thừa " + Fmt.money(s.difference), "warn");
    }

    private void closedView() {
        content.addView(Ui.card(this, Ui.big(this, "💵 Chưa mở ca", 20),
                Ui.note(this, "Chưa mở ca thì không thu được tiền mặt (chuyển khoản vẫn thu được). Đếm tiền lẻ có sẵn trong két rồi bấm Mở ca."),
                can("SHIFT_OPEN") ? Ui.button(this, "Mở ca", v -> openDialog()) : Ui.note(this, "Bạn không có quyền mở ca.")));
    }

    private void openDialog() {
        new FormDialog(this, "Mở ca")
                .number("openingCash", "Tiền đầu ca (đồng)", 0L).required().hint("Tiền lẻ để sẵn trong két để thối cho khách")
                .text("note", "Ghi chú", null).hint("Ca sáng")
                .show("Mở ca", f -> ApiClient.shift().open(ApiClient.body("openingCash", f.num("openingCash"), "note", f.text("note"))), s -> {
                    toast("Đã mở ca. Bắt đầu thu tiền mặt được rồi.");
                    load();
                });
    }

    private void openView(Cash.Shift s) {
        content.addView(Ui.card(this, Ui.row(this, Ui.title(this, "Ca đang mở"), Ui.pill(this, "Đang mở", "ok")),
                Ui.note(this, "Mở lúc " + Fmt.dateTime(s.openedAt) + " bởi " + s.openedByName + (s.note != null ? " · " + s.note : ""))));
        content.addView(Ui.card(this, Ui.note(this, "Két phải có"), Ui.big(this, Fmt.money(s.expectedCash), 28),
                Ui.note(this, "đầu ca + bán tiền mặt + thu thêm − chi ra"),
                Ui.line(this, "Tiền đầu ca", Fmt.money(s.openingCash)),
                Ui.line(this, "Bán tiền mặt", Fmt.money(s.cashSales)),
                Ui.line(this, "Thu thêm", Fmt.money(s.cashIn)),
                Ui.line(this, "Chi ra", Fmt.money(s.cashOut))));
        if (can("SHIFT_OPEN")) {
            content.addView(Ui.row(this, Ui.outline(this, "+ Thu thêm", v -> entryDialog("IN")),
                    Ui.outline(this, "− Chi ra", v -> entryDialog("OUT")),
                    Ui.button(this, "🔒 Đóng ca", v -> closeDialog(s))));
        }
        content.addView(entries(s, "Thu / chi trong ca", "Chưa có khoản thu / chi nào ngoài bán hàng."));
    }

    private View entries(Cash.Shift s, String title, String empty) {
        LinearLayout box = Ui.column(this, Ui.title(this, title));
        for (Cash.Entry e : s.entries) {
            box.addView(Ui.row(this, Ui.column(this, Ui.title(this, ("IN".equals(e.type) ? "+" : "−") + Fmt.money(e.amount) + " · " + e.reason),
                    Ui.note(this, e.createdByName + " · " + Fmt.dateTime(e.createdAt))), Ui.pill(this, e.typeLabel, "IN".equals(e.type) ? "ok" : "warn")));
        }
        if (s.entries.isEmpty()) {
            box.addView(Ui.note(this, empty));
        }
        return Ui.card(this, box);
    }

    private void entryDialog(String type) {
        boolean in = "IN".equals(type);
        new FormDialog(this, in ? "Thu thêm vào két" : "Chi tiền từ két")
                .number("amount", "Số tiền (đồng)", null).required()
                .text("reason", "Lý do", null).required().hint(in ? "Khách trả nợ" : "Mua đá viên")
                .show(in ? "Ghi khoản thu" : "Ghi khoản chi", f -> ApiClient.shift().addEntry(ApiClient.body("type", type,
                        "amount", f.num("amount"), "reason", f.text("reason"))), s -> {
                    toast("Đã ghi vào két");
                    load();
                });
    }

    private void closeDialog(Cash.Shift s) {
        TextView preview = Ui.title(this, "");
        FormDialog form = new FormDialog(this, "Đóng ca")
                .number("countedCash", "Tiền đếm được trong két (đồng)", null).required()
                .hint("Két phải có " + Fmt.money(s.expectedCash) + " (máy chủ tính lại lúc bấm Đóng ca)")
                .text("note", "Ghi chú", null).hint("Vd: thối nhầm cho khách")
                .extra(preview);
        form.watch("countedCash", text -> {
            if (text.trim().isEmpty()) {
                preview.setText("");
                return;
            }
            long diff;
            try {
                diff = Long.parseLong(text.trim()) - s.expectedCash;
            } catch (NumberFormatException e) {
                return;
            }
            preview.setText(diff == 0 ? "Khớp két" : (diff < 0 ? "Thiếu " : "Thừa ") + Fmt.money(Math.abs(diff)));
            preview.setTextColor(Ui.color(this, diff == 0 ? "ok" : "bad"));
        });
        form.show("Đóng ca", f -> ApiClient.shift().close(ApiClient.body("countedCash", f.num("countedCash"), "note", f.text("note"))), closed -> {
            long diff = closed.difference == null ? 0 : closed.difference;
            toast(diff == 0 ? "Đã đóng ca. Két khớp." : "Đã đóng ca. Két " + (diff < 0 ? "THIẾU " : "THỪA ") + Fmt.money(Math.abs(diff)) + " - đã báo quản lý.");
            load();
        });
    }

    private void detail(long id) {
        call(ApiClient.shift().get(id), s -> {
            LinearLayout box = Ui.column(this,
                    Ui.line(this, "Mở ca", Fmt.dateTime(s.openedAt) + " · " + s.openedByName),
                    s.closedAt == null ? null : Ui.line(this, "Đóng ca", Fmt.dateTime(s.closedAt) + " · " + s.closedByName),
                    Ui.line(this, "Tiền đầu ca", Fmt.money(s.openingCash)),
                    Ui.line(this, "Bán tiền mặt", Fmt.money(s.cashSales)),
                    Ui.line(this, "Thu thêm", Fmt.money(s.cashIn)),
                    Ui.line(this, "Chi ra", Fmt.money(s.cashOut)),
                    Ui.line(this, "Két phải có", Fmt.money(s.expectedCash)),
                    s.countedCash == null ? null : Ui.line(this, "Đếm được", Fmt.money(s.countedCash)),
                    diffPill(s),
                    s.note == null ? null : Ui.note(this, "Ghi chú: " + s.note),
                    entries(s, "Thu / chi trong ca", "Không có."));
            Ui.message(this, "Ca #" + id, box);
        });
    }
}
