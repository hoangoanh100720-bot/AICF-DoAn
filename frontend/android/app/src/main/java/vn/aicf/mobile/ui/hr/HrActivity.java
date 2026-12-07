package vn.aicf.mobile.ui.hr;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Hr;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Row;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Lịch ca theo tuần (quản lý xếp / sửa / chép tuần), đơn xin nghỉ / tạm ứng của tôi, hộp duyệt đơn.
public class HrActivity extends BaseActivity {

    private static final String[] DOW = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
    private static final String[] STATUS = {"PENDING", "APPROVED", "REJECTED"};
    private static final String[] STATUS_LABEL = {"Chờ duyệt", "Đã duyệt", "Từ chối"};

    private final List<String> tabKeys = new ArrayList<>();
    private String tab;
    private LocalDate from = LocalDate.now().minusDays(LocalDate.now().getDayOfWeek().getValue() - 1);
    private String inboxStatus = "PENDING";
    private boolean hr;
    private List<Hr.Schedule> schedule = new ArrayList<>();
    private List<Hr.MonthRow> people;
    private TextView weekLabel;
    private View weekBar;
    private View hrBar;
    private View inboxBar;
    private RowAdapter<LocalDate> dayAdapter;
    private RowAdapter<Hr.Request> requestAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Lịch ca & đơn");
        hr = can("HR_MANAGE");
        List<String> labels = new ArrayList<>();
        tabKeys.add("schedule");
        labels.add("Lịch ca");
        if (can("ATTENDANCE")) {
            tabKeys.add("mine");
            labels.add("Đơn của tôi");
        }
        if (hr) {
            tabKeys.add("inbox");
            labels.add("Duyệt đơn");
        }
        tab = "schedule";
        setTabs(labels.toArray(new String[0]), i -> {
            tab = tabKeys.get(i);
            load();
        });

        weekLabel = Ui.title(this, "");
        weekLabel.setGravity(android.view.Gravity.CENTER);
        weekBar = Ui.row(this, Ui.outline(this, "‹ Tuần trước", v -> moveWeek(-7)), weekLabel, Ui.outline(this, "Tuần sau ›", v -> moveWeek(7)));
        hrBar = hr ? Ui.row(this, Ui.button(this, "+ Xếp ca", v -> editSchedule(null, from)),
                Ui.outline(this, "Chép sang tuần sau", v -> copyWeek())) : null;
        LinearLayout chips = new LinearLayout(this);
        for (int i = 0; i < STATUS.length; i++) {
            String s = STATUS[i];
            chips.addView(Ui.outline(this, STATUS_LABEL[i], v -> {
                inboxStatus = s;
                load();
            }), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        inboxBar = chips;
        addHeader(weekBar, hrBar, inboxBar);

        dayAdapter = new RowAdapter<>(this::bindDay);
        requestAdapter = new RowAdapter<>(this::bindRequest);
    }

    private void moveWeek(int days) {
        from = from.plusDays(days);
        load();
    }

    @Override
    protected void load() {
        weekBar.setVisibility(tab.equals("schedule") ? View.VISIBLE : View.GONE);
        if (hrBar != null) {
            hrBar.setVisibility(tab.equals("schedule") ? View.VISIBLE : View.GONE);
        }
        inboxBar.setVisibility(tab.equals("inbox") ? View.VISIBLE : View.GONE);
        fab.setVisibility(View.GONE);
        if (tab.equals("schedule")) {
            LocalDate to = from.plusDays(6);
            weekLabel.setText(Fmt.dm(from.toString()) + " – " + Fmt.dm(to.toString()));
            list.setAdapter(dayAdapter);
            call(ApiClient.hr().schedule(from.toString(), to.toString()), rows -> {
                schedule = rows;
                List<LocalDate> days = new ArrayList<>();
                for (int i = 0; i < 7; i++) {
                    days.add(from.plusDays(i));
                }
                dayAdapter.show(days);
                showEmpty(false, "");
            });
        } else if (tab.equals("mine")) {
            list.setAdapter(requestAdapter);
            showFab("Gửi đơn", this::createRequest);
            call(ApiClient.hr().myRequests(), rows -> {
                requestAdapter.show(rows);
                showEmpty(rows.isEmpty(), "Chưa gửi đơn nào. Bấm \"Gửi đơn\" để xin nghỉ hoặc tạm ứng lương.");
            });
        } else {
            list.setAdapter(requestAdapter);
            call(ApiClient.hr().inbox(inboxStatus), rows -> {
                requestAdapter.show(rows);
                showEmpty(rows.isEmpty(), "PENDING".equals(inboxStatus) ? "Không có đơn chờ duyệt" : "Không có đơn nào");
            });
        }
    }

    private List<Hr.Schedule> of(LocalDate d) {
        List<Hr.Schedule> out = new ArrayList<>();
        for (Hr.Schedule s : schedule) {
            if (s.workDate.equals(d.toString())) {
                out.add(s);
            }
        }
        return out;
    }

    private void bindDay(Row row, LocalDate d) {
        boolean today = d.equals(LocalDate.now());
        List<Hr.Schedule> items = of(d);
        StringBuilder text = new StringBuilder();
        for (Hr.Schedule s : items) {
            text.append(text.length() > 0 ? "\n" : "").append(Fmt.hm(s.startTime)).append(" – ").append(Fmt.hm(s.endTime)).append("  ")
                    .append(s.fullName).append(s.userId == me().id ? " (bạn)" : "").append(" · ").append(s.roleLabel)
                    .append(s.note != null ? " · " + s.note : "");
        }
        row.title(DOW[d.getDayOfWeek().getValue() - 1] + " " + Fmt.dm(d.toString()) + (today ? " · hôm nay" : ""))
                .sub(items.isEmpty() ? "Chưa xếp ca." : text.toString());
        if (today) {
            row.color("info");
        }
        if (hr) {
            row.click(() -> {
                String[] choices = new String[items.size() + 1];
                choices[0] = "+ Xếp ca mới ngày " + Fmt.dm(d.toString());
                for (int i = 0; i < items.size(); i++) {
                    choices[i + 1] = "Sửa / bỏ: " + items.get(i).fullName + " " + Fmt.hm(items.get(i).startTime) + " – " + Fmt.hm(items.get(i).endTime);
                }
                Ui.choose(this, "Ngày " + Fmt.dm(d.toString()), choices, which -> editSchedule(which == 0 ? null : items.get(which - 1), d));
            });
        }
    }

    // Danh sách nhân viên lấy từ bảng công tháng (quyền HR_MANAGE đã đủ, không cần quyền quản lý tài khoản)
    private void editSchedule(Hr.Schedule s, LocalDate day) {
        if (people == null) {
            call(ApiClient.hr().month(Fmt.today().substring(0, 7), null), rep -> {
                people = rep.rows;
                editSchedule(s, day);
            });
            return;
        }
        FormDialog form = new FormDialog(this, s != null ? s.fullName + " · " + Fmt.dm(s.workDate) : "Xếp ca");
        if (s == null) {
            String[] ids = new String[people.size()];
            String[] names = new String[people.size()];
            for (int i = 0; i < people.size(); i++) {
                ids[i] = String.valueOf(people.get(i).userId);
                names[i] = people.get(i).fullName + " · " + people.get(i).roleLabel;
            }
            form.select("userId", "Nhân viên", ids, names, null).date("workDate", "Ngày", day.toString()).required();
        }
        form.time("startTime", "Giờ bắt đầu", s != null ? s.startTime : "07:00").required()
                .time("endTime", "Giờ kết thúc", s != null ? s.endTime : "13:00").required()
                .text("note", "Ghi chú", s != null ? s.note : null).hint("Ca sáng");
        if (s != null) {
            form.extra(Ui.outline(this, "🗑 Bỏ ca này", v -> Ui.confirm(this, "Bỏ ca này?", s.fullName + " · " + Fmt.dm(s.workDate), "Bỏ ca",
                    () -> call(ApiClient.hr().deleteSchedule(s.id), r -> {
                        form.dismiss();
                        toast("Đã bỏ ca");
                        load();
                    }))));
        }
        form.show(s != null ? "Lưu ca" : "Xếp ca", f -> ApiClient.hr().saveSchedule(ApiClient.body(
                "userId", s != null ? s.userId : Long.parseLong(f.text("userId")),
                "workDate", s != null ? s.workDate : f.text("workDate"),
                "startTime", f.text("startTime"), "endTime", f.text("endTime"), "note", f.text("note"))), r -> {
            toast(s != null ? "Đã sửa ca" : "Đã xếp ca");
            load();
        });
    }

    private void copyWeek() {
        Ui.confirm(this, "Chép lịch sang tuần sau?", "Chép các ca của tuần " + Fmt.dm(from.toString()) + " – " + Fmt.dm(from.plusDays(6).toString())
                        + " sang tuần " + Fmt.dm(from.plusDays(7).toString()) + " – " + Fmt.dm(from.plusDays(13).toString()) + ". Ngày ai đã có ca thì giữ nguyên.",
                "Chép lịch", () -> call(ApiClient.hr().copyWeek(ApiClient.body("fromDate", from.toString())), r -> {
                    toast("Đã chép " + r.copied + " ca" + (r.skipped > 0 ? ", giữ nguyên " + r.skipped + " ca đã có" : ""));
                    moveWeek(7);
                }));
    }

    private static String what(Hr.Request r) {
        return "LEAVE".equals(r.type)
                ? "Nghỉ " + Fmt.dm(r.fromDate) + (!r.toDate.equals(r.fromDate) ? " – " + Fmt.dm(r.toDate) : "")
                : "Tạm ứng " + Fmt.money(r.amount == null ? 0 : r.amount);
    }

    private void bindRequest(Row row, Hr.Request r) {
        boolean inbox = tab.equals("inbox");
        String kind = "PENDING".equals(r.status) ? "warn" : "APPROVED".equals(r.status) ? "ok" : "REJECTED".equals(r.status) ? "bad" : "";
        row.title((inbox ? r.fullName + " · " : "") + what(r))
                .rightPill(r.statusLabel, kind)
                .sub(r.reason)
                .sub2("Gửi " + Fmt.dateTime(r.createdAt)
                        + (r.decidedByName != null ? " · " + r.decidedByName + ("APPROVED".equals(r.status) ? " duyệt " : " từ chối ") + Fmt.dateTime(r.decidedAt) : "")
                        + (r.decisionNote != null ? "\nGhi chú: " + r.decisionNote : ""));
        if (!"PENDING".equals(r.status)) {
            return;
        }
        if (!inbox) {
            row.button("Rút đơn", v -> Ui.confirm(this, "Rút đơn?", what(r) + " - " + r.reason, "Rút đơn",
                    () -> call(ApiClient.hr().cancelRequest(r.id), x -> {
                        toast("Đã rút đơn");
                        load();
                    })));
        } else if (r.userId == me().id && !"ADMIN".equals(me().role)) {
            row.pill("Đơn của bạn - người khác duyệt", "");
        } else {
            row.button("Từ chối", v -> Ui.askReason(this, "Từ chối đơn của " + r.fullName, what(r) + " - " + r.reason,
                    new String[]{"Thiếu người làm", "Trùng ngày đông khách", "Để tháng sau"}, "Từ chối",
                    note -> call(ApiClient.hr().decide(r.id, ApiClient.body("approve", false, "note", note)), x -> {
                        toast("Đã từ chối đơn");
                        load();
                    })));
            row.button("✓ Duyệt", v -> new FormDialog(this, "Duyệt đơn của " + r.fullName)
                    .note(what(r) + " - " + r.reason + ("LEAVE".equals(r.type) ? ". Các ca của người này trong những ngày nghỉ sẽ bị bỏ khỏi lịch."
                            : ". Số tiền sẽ trừ vào thực lĩnh tháng này."))
                    .text("note", "Ghi chú cho người gửi", null).hint("Ok em")
                    .show("Duyệt", f -> ApiClient.hr().decide(r.id, ApiClient.body("approve", true, "note", f.text("note"))), x -> {
                        toast("Đã duyệt - người gửi nhận thông báo");
                        load();
                    }));
        }
    }

    private void createRequest() {
        String tomorrow = LocalDate.now().plusDays(1).toString();
        new FormDialog(this, "Gửi đơn")
                .select("type", "Loại đơn", new String[]{"LEAVE", "ADVANCE"}, new String[]{"Xin nghỉ", "Tạm ứng lương"}, "LEAVE")
                .date("fromDate", "Nghỉ từ ngày", tomorrow).hint("Chỉ cho đơn xin nghỉ")
                .date("toDate", "Đến hết ngày", tomorrow)
                .number("amount", "Số tiền tạm ứng (đồng)", null).hint("Chỉ cho đơn tạm ứng")
                .multiline("reason", "Lý do", null).required()
                .show("Gửi đơn", f -> {
                    boolean leave = "LEAVE".equals(f.text("type"));
                    if (!leave && f.num("amount") == null) {
                        f.error("Nhập số tiền tạm ứng");
                        return null;
                    }
                    return ApiClient.hr().createRequest(ApiClient.body("type", f.text("type"), "reason", f.text("reason"),
                            "fromDate", leave ? f.text("fromDate") : null,
                            "toDate", leave ? (f.text("toDate") != null ? f.text("toDate") : f.text("fromDate")) : null,
                            "amount", leave ? null : f.num("amount")));
                }, r -> {
                    toast("Đã gửi đơn - quản lý sẽ nhận thông báo");
                    load();
                });
    }
}
