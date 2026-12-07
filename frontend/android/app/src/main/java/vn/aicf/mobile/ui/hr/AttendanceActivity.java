package vn.aicf.mobile.ui.hr;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Hr;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Ui;

// Chấm công: Vào ca / Nghỉ giữa ca / Ra ca (so với lịch ca: trễ, về sớm), bảng công + lương tháng.
public class AttendanceActivity extends BaseActivity {

    private String month = Fmt.today().substring(0, 7);
    private LinearLayout todayBox;
    private LinearLayout monthBox;
    private TextView clock;
    private Button monthButton;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            clock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            ticker.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useScroll("Chấm công");
        clock = Ui.big(this, "", 36);
        todayBox = Ui.column(this);
        monthBox = Ui.column(this);
        if (can("ATTENDANCE")) {
            content.addView(Ui.card(this, Ui.note(this, LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd/MM", new Locale("vi")))),
                    clock, todayBox));
        }
        monthButton = Ui.outline(this, "", v -> Ui.pickDate(this, month + "-01", d -> {
            month = d.substring(0, 7);
            loadMonth();
        }));
        content.addView(Ui.row(this, monthButton, can("HR_MANAGE") ? Ui.outline(this, "💰 Lương giờ", v -> ratesDialog()) : null));
        content.addView(monthBox);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ticker.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ticker.removeCallbacks(tick);
    }

    @Override
    protected void load() {
        if (can("ATTENDANCE")) {
            call(ApiClient.hr().today(), this::drawToday);
        }
        loadMonth();
    }

    private static String[] inLabel(Hr.Attendance a) {
        return a.lateMinutes > 0 ? new String[]{"Vào trễ " + a.lateMinutes + " phút", "bad"}
                : a.shiftStart != null ? new String[]{"Vào đúng giờ", "ok"} : new String[]{"Không có lịch ca", ""};
    }

    private static String[] outLabel(Hr.Attendance a) {
        if (a.checkOut == null) {
            return null;
        }
        return a.earlyMinutes > 0 ? new String[]{"Về sớm " + a.earlyMinutes + " phút", "warn"} : a.shiftEnd != null ? new String[]{"Ra đúng giờ", "ok"} : null;
    }

    private View pills(Hr.Attendance a) {
        String[] in = inLabel(a);
        String[] out = outLabel(a);
        LinearLayout row = new LinearLayout(this);
        row.addView(Ui.pill(this, in[0], in[1]));
        if (out != null) {
            row.addView(Ui.pill(this, " " + out[0], out[1]));
        }
        if (a.reopenCount > 0) {
            row.addView(Ui.pill(this, " Vào lại " + a.reopenCount + " lần", "info"));
        }
        return row;
    }

    private void drawToday(Hr.Today t) {
        Hr.Attendance r = t.record;
        Hr.Schedule sch = t.schedule;
        todayBox.removeAllViews();
        todayBox.addView(Ui.note(this, sch != null ? "Ca hôm nay: " + Fmt.hm(sch.startTime) + " – " + Fmt.hm(sch.endTime) + (sch.note != null ? " (" + sch.note + ")" : "")
                : "Hôm nay bạn không có ca trong lịch (vẫn chấm công được)."));
        String status = "NOT_IN".equals(t.state) ? "Chưa vào ca" : "WORKING".equals(t.state) ? "Đang làm việc"
                : "ON_BREAK".equals(t.state) ? "Đang nghỉ giữa ca" : "Đã ra ca";
        if (r != null) {
            status += " · vào " + Fmt.hm(r.checkIn) + (r.checkOut != null ? ", ra " + Fmt.hm(r.checkOut) : "");
            if (r.workedMinutes != null) {
                status += " · làm " + Fmt.duration(r.workedMinutes);
            }
        }
        TextView st = Ui.title(this, status);
        if ("WORKING".equals(t.state)) {
            st.setTextColor(Ui.color(this, "ok"));
        }
        todayBox.addView(st);
        if (r != null) {
            todayBox.addView(pills(r));
        }
        switch (t.state) {
            case "NOT_IN":
                todayBox.addView(Ui.button(this, "Vào ca", v -> act(ApiClient.hr().checkIn(), a -> "Vào ca " + Fmt.hm(a.checkIn) + " · " + inLabel(a)[0])));
                break;
            case "WORKING":
                todayBox.addView(Ui.row(this, Ui.outline(this, "Nghỉ giữa ca", v -> act(ApiClient.hr().toggleBreak(), null)),
                        Ui.button(this, "Ra ca", v -> confirmCheckOut(sch))));
                break;
            case "ON_BREAK":
                todayBox.addView(Ui.button(this, "Tiếp tục làm", v -> act(ApiClient.hr().toggleBreak(), null)));
                break;
            default:
                if (t.canResume) {
                    todayBox.addView(Ui.note(this, "Bấm nhầm Ra ca? Còn trong giờ ca (tới " + Fmt.hm(sch.endTime)
                            + ") nên vào lại được; khoảng thời gian đã ra không tính công."));
                    todayBox.addView(Ui.button(this, "Vào ca lại", v -> act(ApiClient.hr().checkIn(), a -> "Đã vào ca lại lúc " + Fmt.hm(LocalTime.now().toString()))));
                } else if (t.resumeNote != null) {
                    todayBox.addView(Ui.note(this, t.resumeNote));
                }
        }
    }

    private void act(Call<Hr.Today> call, java.util.function.Function<Hr.Attendance, String> doneText) {
        call(call, t -> {
            drawToday(t);
            if (doneText != null && t.record != null) {
                toast(doneText.apply(t.record));
            }
            loadMonth();
        }, (message, status) -> {
            toast(message);
            load();
        });
    }

    // Hỏi lại trước khi Ra ca để tránh bấm nhầm; về sớm so với lịch thì nói rõ sớm bao nhiêu phút
    private void confirmCheckOut(Hr.Schedule sch) {
        LocalTime now = LocalTime.now();
        int left = sch == null ? 0 : (int) java.time.Duration.between(now, LocalTime.parse(Fmt.hm(sch.endTime))).toMinutes();
        Ui.confirm(this, "Ra ca lúc " + Fmt.hm(now.toString()) + "?",
                left > 5 ? "Ca của bạn tới " + Fmt.hm(sch.endTime) + ": ra bây giờ là về sớm " + left + " phút."
                        : "Sau khi ra ca, giờ làm hôm nay được chốt lại.", "Ra ca",
                () -> act(ApiClient.hr().checkOut(), a -> "Ra ca " + Fmt.hm(a.checkOut)
                        + (outLabel(a) != null ? " · " + outLabel(a)[0] : "") + " · làm " + Fmt.duration(a.workedMinutes == null ? 0 : a.workedMinutes)));
    }

    private void loadMonth() {
        boolean hr = can("HR_MANAGE");
        monthButton.setText("📅 Tháng " + month.substring(5) + "/" + month.substring(0, 4) + " · đổi tháng");
        call(ApiClient.hr().month(month, null), rep -> {
            monthBox.removeAllViews();
            long total = 0;
            for (Hr.MonthRow r : rep.rows) {
                total += r.netPay;
            }
            monthBox.addView(Ui.big(this, hr ? "Bảng công cả quán" : "Bảng công của tôi", 18));
            if (hr) {
                monthBox.addView(Ui.note(this, rep.rows.size() + " người · tổng thực lĩnh " + Fmt.money(total) + ". Chạm 1 người để xem từng ngày."));
            }
            for (Hr.MonthRow r : rep.rows) {
                View card = rowCard(r);
                if (hr) {
                    card.setOnClickListener(v -> detail(r));
                }
                monthBox.addView(card);
            }
            if (rep.rows.isEmpty()) {
                monthBox.addView(Ui.note(this, "Chưa có dữ liệu."));
            }
            if (!hr) {
                monthBox.addView(days(rep, "Tháng này chưa có ngày công nào."));
            }
        });
    }

    private View rowCard(Hr.MonthRow r) {
        return Ui.card(this, Ui.row(this, Ui.title(this, r.fullName), Ui.pill(this, r.roleLabel, "")),
                Ui.note(this, r.days + " ngày · " + Fmt.qty(Math.round(r.workedMinutes / 6.0) / 10.0) + " giờ"
                        + (r.lateCount > 0 ? " · trễ " + r.lateCount + " lần (" + r.lateMinutes + " phút)" : "")
                        + (r.earlyCount > 0 ? " · về sớm " + r.earlyCount + " lần" : "")),
                Ui.row(this, Ui.note(this, "Lương " + Fmt.money(r.salary) + " (" + Fmt.money(r.hourlyRate) + "/giờ)"
                        + (r.advances > 0 ? " − tạm ứng " + Fmt.money(r.advances) : "")), Ui.title(this, Fmt.money(r.netPay))));
    }

    private View days(Hr.MonthReport rep, String empty) {
        LinearLayout box = Ui.column(this, Ui.title(this, "Từng ngày"));
        for (Hr.Attendance a : rep.days) {
            box.addView(Ui.title(this, Fmt.dm(a.workDate) + " · " + Fmt.hm(a.checkIn) + " – " + (a.checkOut != null ? Fmt.hm(a.checkOut) : "…")));
            box.addView(Ui.note(this, (a.workedMinutes != null ? "Làm " + Fmt.duration(a.workedMinutes) : "Chưa ra ca")
                    + (a.breakMinutes > 0 ? " · nghỉ " + a.breakMinutes + " phút" : "")));
            box.addView(pills(a));
        }
        if (rep.days.isEmpty()) {
            box.addView(Ui.note(this, empty));
        }
        return Ui.card(this, box);
    }

    private void detail(Hr.MonthRow r) {
        call(ApiClient.hr().month(month, r.userId), rep -> Ui.message(this, r.fullName + " · " + month.substring(5) + "/" + month.substring(0, 4),
                Ui.column(this, rowCard(r), days(rep, "Chưa có ngày công nào."))));
    }

    private void ratesDialog() {
        call(ApiClient.hr().rates(), rates -> {
            FormDialog form = new FormDialog(this, "Lương giờ theo vai trò");
            for (Map.Entry<String, String> role : Fmt.ROLES.entrySet()) {
                form.number(role.getKey(), role.getValue() + " (đồng / giờ)", rates.get(role.getKey())).required();
            }
            form.show("Lưu", f -> {
                Map<String, Object> body = new java.util.LinkedHashMap<>();
                for (String role : Fmt.ROLES.keySet()) {
                    body.put(role, f.num(role));
                }
                return ApiClient.hr().saveRates(ApiClient.body("rates", body));
            }, saved -> {
                toast("Đã lưu lương giờ");
                loadMonth();
            });
        });
    }
}
