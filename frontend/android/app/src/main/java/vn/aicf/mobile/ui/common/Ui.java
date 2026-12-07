package vn.aicf.mobile.ui.common;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import vn.aicf.mobile.R;

public final class Ui {

    private Ui() {
    }

    public static int dp(Context c, int dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static int color(Context c, String kind) {
        switch (kind == null ? "" : kind) {
            case "ok":
                return ContextCompat.getColor(c, R.color.ok);
            case "warn":
                return ContextCompat.getColor(c, R.color.warn);
            case "bad":
                return ContextCompat.getColor(c, R.color.bad);
            case "info":
                return ContextCompat.getColor(c, R.color.info);
            default:
                return ContextCompat.getColor(c, R.color.muted);
        }
    }

    public static void pill(TextView v, String text, String kind) {
        if (text == null || text.isEmpty()) {
            v.setVisibility(View.GONE);
            return;
        }
        Context c = v.getContext();
        int color = color(c, kind);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 10));
        bg.setColor(Color.argb(30, Color.red(color), Color.green(color), Color.blue(color)));
        v.setBackground(bg);
        v.setTextColor(color);
        v.setTextSize(12);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(dp(c, 8), dp(c, 2), dp(c, 8), dp(c, 2));
        v.setText(text);
        v.setVisibility(View.VISIBLE);
    }

    public static TextView pill(Context c, String text, String kind) {
        TextView v = new TextView(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        pill(v, text, kind);
        return v;
    }

    public static TextView title(Context c, String text) {
        TextView v = new TextView(c);
        v.setTextAppearance(R.style.Title);
        v.setText(text);
        return v;
    }

    public static TextView note(Context c, String text) {
        TextView v = new TextView(c);
        v.setTextAppearance(R.style.Note);
        v.setText(text);
        return v;
    }

    public static TextView big(Context c, String text, int sp) {
        TextView v = title(c, text);
        v.setTextSize(sp);
        return v;
    }

    public static MaterialButton button(Context c, String text, View.OnClickListener onClick) {
        MaterialButton b = new MaterialButton(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        return b;
    }

    public static MaterialButton outline(Context c, String text, View.OnClickListener onClick) {
        MaterialButton b = new MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        return b;
    }

    public static MaterialCardView card(Context c, View... children) {
        MaterialCardView card = new MaterialCardView(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(c, 6), 0, dp(c, 6));
        card.setLayoutParams(lp);
        card.setRadius(dp(c, 12));
        card.setCardElevation(dp(c, 1));
        LinearLayout box = column(c, children);
        box.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        card.addView(box);
        return card;
    }

    public static LinearLayout column(Context c, View... children) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        for (View v : children) {
            if (v != null) {
                box.addView(v);
            }
        }
        return box;
    }

    public static LinearLayout row(Context c, View... children) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        for (View v : children) {
            if (v == null) {
                continue;
            }
            // Nhãn (pill) giữ đúng bề rộng chữ, các phần còn lại chia đều hàng
            boolean wrap = v.getLayoutParams() != null && v.getLayoutParams().width == LinearLayout.LayoutParams.WRAP_CONTENT;
            box.addView(v, wrap ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    : new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        return box;
    }

    public static TextView line(Context c, String label, String value) {
        TextView v = note(c, label + ": " + value);
        v.setPadding(0, dp(c, 2), 0, dp(c, 2));
        return v;
    }

    public static void toast(Context c, String message) {
        android.widget.Toast.makeText(c, message, android.widget.Toast.LENGTH_LONG).show();
    }

    // Lỗi từ máy chủ hiện trong hộp thoại: toast chỉ hiện 2 dòng nên câu dài bị cắt mất
    public static void alert(Context c, String message) {
        new AlertDialog.Builder(c).setTitle("Chưa thực hiện được").setMessage(message).setPositiveButton("Đã hiểu", null).show();
    }

    public static void confirm(Context c, String title, String message, String okText, Runnable onOk) {
        new AlertDialog.Builder(c)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(okText, (d, w) -> onOk.run())
                .setNegativeButton("Không", null)
                .show();
    }

    public static void choose(Context c, String title, String[] labels, IntConsumer onPick) {
        new AlertDialog.Builder(c).setTitle(title).setItems(labels, (d, which) -> onPick.accept(which)).show();
    }

    public static void message(Context c, String title, View content) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(c);
        content.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), dp(c, 8));
        scroll.addView(content);
        new AlertDialog.Builder(c).setTitle(title).setView(scroll).setPositiveButton("Đóng", null).show();
    }

    // Hộp hỏi lý do: chạm 1 lý do có sẵn hoặc gõ lý do khác; trống thì không cho bấm.
    public static void askReason(Context c, String title, String message, String[] reasons, String okText, Consumer<String> onOk) {
        EditText input = new EditText(c);
        input.setHint("Hoặc gõ lý do khác…");
        ChipGroup chips = new ChipGroup(c);
        for (String r : reasons) {
            Chip chip = new Chip(c);
            chip.setText(r);
            chip.setOnClickListener(v -> input.setText(r));
            chips.addView(chip);
        }
        LinearLayout box = column(c, message == null ? null : note(c, message), note(c, "Lý do (bắt buộc)"), chips, input);
        box.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), 0);
        AlertDialog dialog = new AlertDialog.Builder(c)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(okText, (d, w) -> onOk.accept(input.getText().toString().trim()))
                .setNegativeButton("Không", null)
                .create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            onChange(input, s -> ok.setEnabled(!s.trim().isEmpty()));
        });
        dialog.show();
    }

    public static void onChange(EditText input, Consumer<String> listener) {
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                listener.accept(s.toString());
            }
        });
    }

    public static void pickDate(Context c, String isoDate, Consumer<String> onPick) {
        LocalDate d = isoDate == null || isoDate.isEmpty() ? LocalDate.now() : LocalDate.parse(isoDate);
        new DatePickerDialog(c, (view, y, m, day) -> onPick.accept(LocalDate.of(y, m + 1, day).toString()),
                d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
    }

    public static void pickTime(Context c, String hhmm, Consumer<String> onPick) {
        LocalTime t = hhmm == null || hhmm.isEmpty() ? LocalTime.of(7, 0) : LocalTime.parse(Fmt.hm(hhmm));
        new TimePickerDialog(c, (view, h, m) -> onPick.accept(String.format(java.util.Locale.ROOT, "%02d:%02d", h, m)),
                t.getHour(), t.getMinute(), true).show();
    }
}
