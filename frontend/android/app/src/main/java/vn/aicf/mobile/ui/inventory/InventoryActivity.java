package vn.aicf.mobile.ui.inventory;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Menu;
import vn.aicf.mobile.model.Stock;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.Row;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Kho nguyên liệu: tồn kho + gợi ý nhập hàng, công thức từng món (kho tự trừ khi pha xong), lịch sử xuất / nhập.
public class InventoryActivity extends BaseActivity {

    private static final String[] SHORT_REASONS = {"Hao hụt khi pha (rơi, đổ, pha hỏng)", "Hư hỏng / hết hạn",
            "Dùng nhiều hơn công thức", "Lần kiểm trước đếm sai", "Mất, không rõ lý do"};
    private static final String[] OVER_REASONS = {"Nhập hàng chưa ghi vào app", "Dùng ít hơn công thức",
            "Lần kiểm trước đếm sai", "Nhà cung cấp tặng thêm"};
    private static final double BIG_GAP = 0.1;

    private int tab;
    private TextView forecast;
    private List<Stock.Ingredient> ingredients = new ArrayList<>();
    private final Map<Long, Stock.ForecastItem> forecastOf = new java.util.HashMap<>();
    private RowAdapter<Stock.Ingredient> stockAdapter;
    private RowAdapter<Menu.Product> recipeAdapter;
    private RowAdapter<Stock.Movement> historyAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Kho nguyên liệu");
        forecast = Ui.note(this, "");
        addHeader(forecast);
        stockAdapter = new RowAdapter<>(this::bindIngredient);
        recipeAdapter = new RowAdapter<>((row, p) -> row.image(p.imageUrl).title(p.name).sub(p.categoryName)
                .click(() -> recipeDialog(p)));
        historyAdapter = new RowAdapter<>(InventoryActivity::bindMovement);
        setTabs(new String[]{"Tồn kho", "Công thức", "Lịch sử"}, i -> {
            tab = i;
            load();
        });
        showFab("Thêm nguyên liệu", () -> editDialog(null));
    }

    @Override
    protected void load() {
        header.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        fab.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        if (tab == 0) {
            list.setAdapter(stockAdapter);
            call(ApiClient.stock().ingredients(), rows -> call(ApiClient.stock().forecast(), fc -> {
                ingredients = rows;
                showForecast(fc);
                stockAdapter.show(rows);
                showEmpty(rows.isEmpty(), "Chưa có nguyên liệu nào. Thêm nguyên liệu rồi khai báo công thức món để kho tự trừ khi pha.");
            }));
        } else if (tab == 1) {
            list.setAdapter(recipeAdapter);
            call(ApiClient.menu().products(), rows -> {
                recipeAdapter.show(rows);
                showEmpty(rows.isEmpty(), "Chưa có món nào");
            });
        } else {
            list.setAdapter(historyAdapter);
            call(ApiClient.stock().movements(null, 100), rows -> {
                historyAdapter.show(rows);
                showEmpty(rows.isEmpty(), "Chưa có lần xuất / nhập nào. Khi quầy bấm \"Xong\", kho tự trừ nguyên liệu theo công thức.");
            });
        }
    }

    private void showForecast(Stock.Forecast fc) {
        forecastOf.clear();
        StringBuilder s = new StringBuilder("🤖 Gợi ý nhập hàng (theo lượng dùng " + fc.basedOnDays + " ngày qua)");
        int shown = 0;
        for (Stock.ForecastItem f : fc.items) {
            forecastOf.put(f.ingredientId, f);
            if ((!"OK".equals(f.status) || f.suggestImport > 0) && shown < 5) {
                shown++;
                s.append("\n• ").append(f.name).append(": còn ").append(Fmt.qty(f.stock)).append(" ").append(f.unit)
                        .append(f.daysLeft != null ? ", đủ ~" + Fmt.qty(f.daysLeft) + " ngày" : "")
                        .append(f.suggestImport > 0 ? " → nhập thêm " + Fmt.qty(f.suggestImport) + " " + f.unit : "");
            }
        }
        if (shown == 0) {
            s.append("\nKho đang đủ dùng cho 7 ngày tới, chưa cần nhập thêm.");
        }
        forecast.setText(s);
    }

    private void bindIngredient(Row row, Stock.Ingredient i) {
        Stock.ForecastItem f = forecastOf.get(i.id);
        String status = f == null ? "OK" : f.status;
        row.title(i.name)
                .sub("Còn " + Fmt.qty(i.stock) + " " + i.unit + " · báo khi dưới " + Fmt.qty(i.minStock) + " · dùng trong " + i.usedIn + " món")
                .rightPill("OUT".equals(status) ? "Hết" : "LOW".equals(status) ? "Sắp hết" : null, "OUT".equals(status) ? "bad" : "warn")
                .click(() -> actions(i));
    }

    private static void bindMovement(Row row, Stock.Movement m) {
        boolean plus = m.change > 0;
        StringBuilder info = new StringBuilder(Fmt.dateTime(m.createdAt));
        for (String part : new String[]{m.byName, m.orderCode, m.note}) {
            if (part != null && !part.isEmpty()) {
                info.append(" · ").append(part);
            }
        }
        row.title(m.ingredientName + " · " + m.reasonLabel)
                .rightPill((plus ? "+" : "") + Fmt.qty(m.change) + " " + m.unit, plus ? "ok" : "bad")
                .sub(info + " · còn " + Fmt.qty(m.stockAfter));
    }

    private void actions(Stock.Ingredient i) {
        Ui.choose(this, i.name + " · còn " + Fmt.qty(i.stock) + " " + i.unit,
                new String[]{"Nhập hàng", "Kiểm kho (nhập số đếm thực tế)", "Sửa tên / đơn vị / mức báo", "Lịch sử xuất / nhập", "Xóa nguyên liệu"},
                which -> {
                    if (which == 0) {
                        importDialog(i);
                    } else if (which == 1) {
                        adjustDialog(i);
                    } else if (which == 2) {
                        editDialog(i);
                    } else if (which == 3) {
                        historyDialog(i);
                    } else {
                        Ui.confirm(this, "Xóa nguyên liệu", "Xóa \"" + i.name + "\"? Không thể hoàn tác.", "Xóa",
                                () -> call(ApiClient.stock().deleteIngredient(i.id), v -> {
                                    toast("Đã xóa " + i.name);
                                    load();
                                }));
                    }
                });
    }

    private void importDialog(Stock.Ingredient i) {
        new FormDialog(this, "Nhập hàng · " + i.name)
                .decimal("quantity", "Số lượng nhập (" + i.unit + ")", null).required()
                .text("note", "Ghi chú", null).hint("Mua ở đại lý…")
                .show("Nhập vào kho", f -> ApiClient.stock().importStock(i.id,
                        ApiClient.body("quantity", f.dec("quantity"), "note", f.text("note"))), r -> {
                    toast("Đã nhập hàng. Tồn kho: " + Fmt.qty(r.stock) + " " + i.unit);
                    load();
                });
    }

    private void editDialog(Stock.Ingredient i) {
        FormDialog form = new FormDialog(this, i == null ? "Thêm nguyên liệu" : "Sửa nguyên liệu")
                .text("name", "Tên nguyên liệu", i == null ? null : i.name).required()
                .text("unit", "Đơn vị", i == null ? null : i.unit).required().hint("g, ml, quả, cái…");
        if (i == null) {
            form.decimal("stock", "Tồn kho ban đầu", 0.0).required();
        }
        form.decimal("minStock", "Báo \"sắp hết\" khi còn dưới", i == null ? 0.0 : i.minStock).required()
                .hint("Xuống dưới mức này, chủ quán và quản lý nhận thông báo")
                .show(i == null ? "Thêm nguyên liệu" : "Lưu thay đổi", f -> {
                    Map<String, Object> body = ApiClient.body("name", f.text("name"), "unit", f.text("unit"), "minStock", f.dec("minStock"));
                    if (i == null) {
                        body.put("stock", f.dec("stock"));
                        return ApiClient.stock().createIngredient(body);
                    }
                    return ApiClient.stock().updateIngredient(i.id, body);
                }, r -> {
                    toast(i == null ? "Đã thêm nguyên liệu" : "Đã lưu thay đổi");
                    load();
                });
    }

    // Số đếm thực tế là đúng: tồn kho về số đếm, phần lệch ghi lịch sử kèm lý do (thiếu = hao hụt, dư = chưa ghi nhập…)
    private void adjustDialog(Stock.Ingredient i) {
        EditText count = new EditText(this);
        count.setHint("Số đếm được (" + i.unit + ") *");
        count.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        TextView gapLine = Ui.title(this, "Nhập số đếm được");
        ChipGroup chips = new ChipGroup(this);
        EditText reason = new EditText(this);
        reason.setHint("Hoặc gõ lý do khác…");
        TextView tip = Ui.note(this, "");
        TextView error = Ui.note(this, "");
        error.setTextColor(Ui.color(this, "bad"));
        LinearLayout box = Ui.column(this,
                Ui.note(this, "Trên máy đang ghi " + Fmt.qty(i.stock) + " " + i.unit
                        + ". Đếm thực tế rồi nhập số đếm được: tồn kho lấy theo số đếm, phần chênh lệch ghi vào lịch sử kèm lý do."),
                count, gapLine, Ui.note(this, "Lý do chênh lệch (bắt buộc)"), chips, reason, tip, error);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Kiểm kho · " + i.name)
                .setView(scroll)
                .setPositiveButton("Lưu số kiểm kho", null)
                .setNegativeButton("Hủy", null)
                .create();
        String[] shownFor = {null};
        Runnable update = () -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Double gap = gap(count, i);
            String kind = gap == null || gap == 0 ? "" : gap < 0 ? "short" : "over";
            if (gap == null) {
                gapLine.setText("Nhập số đếm được");
            } else if (gap == 0) {
                gapLine.setText("Khớp với số trên máy, không cần điều chỉnh");
            } else {
                gapLine.setText((gap < 0 ? "Thiếu " : "Dư ") + Fmt.qty(Math.abs(gap)) + " " + i.unit
                        + (i.stock > 0 ? " (" + (gap > 0 ? "+" : "") + Math.round(100 * gap / i.stock) + "%)" : ""));
            }
            gapLine.setTextColor(Ui.color(this, kind.equals("short") ? "bad" : kind.equals("over") ? "warn" : ""));
            if (!kind.equals(shownFor[0])) {
                shownFor[0] = kind;
                chips.removeAllViews();
                for (String r : kind.equals("short") ? SHORT_REASONS : kind.equals("over") ? OVER_REASONS : new String[0]) {
                    Chip chip = new Chip(this);
                    chip.setText(r);
                    chip.setOnClickListener(v -> reason.setText(r));
                    chips.addView(chip);
                }
            }
            String why = reason.getText().toString().trim();
            tip.setText(kind.equals("over") && why.equals(OVER_REASONS[0])
                    ? "Lần sau khi nhận hàng hãy bấm \"Nhập hàng\" để kho đúng ngay và gợi ý nhập hàng tính chuẩn hơn."
                    : !kind.isEmpty() ? "Nên kiểm lúc quầy không có món đang pha (đầu hoặc cuối ca): món đang pha chưa trừ kho sẽ làm lệch số." : "");
            if (save != null) {
                save.setEnabled(!kind.isEmpty() && !why.isEmpty());
            }
        };
        Ui.onChange(count, s -> update.run());
        Ui.onChange(reason, s -> update.run());
        dialog.setOnShowListener(d -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            update.run();
            save.setOnClickListener(v -> {
                Double gap = gap(count, i);
                Runnable send = () -> {
                    save.setEnabled(false);
                    ApiClient.send(ApiClient.stock().adjust(i.id, ApiClient.body("actualStock", gap + i.stock,
                            "note", reason.getText().toString().trim())), r -> {
                        dialog.dismiss();
                        toast("Đã kiểm kho " + i.name + ": còn " + Fmt.qty(r.stock) + " " + i.unit);
                        load();
                    }, (message, status) -> {
                        error.setText(message);
                        save.setEnabled(true);
                    });
                };
                if (i.stock <= 0 || Math.abs(gap) >= i.stock * BIG_GAP) {
                    Ui.confirm(this, "Chênh lệch lớn", gapLine.getText() + ". Hãy đếm lại 1 lần nữa cho chắc. Lưu xong, chủ quán sẽ nhận thông báo.",
                            "Đã đếm lại, lưu", send);
                } else {
                    send.run();
                }
            });
        });
        dialog.show();
    }

    private static Double gap(EditText count, Stock.Ingredient i) {
        String s = count.getText().toString().trim().replace(',', '.');
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Math.round((Double.parseDouble(s) - i.stock) * 100) / 100.0;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void historyDialog(Stock.Ingredient i) {
        call(ApiClient.stock().movements(i.id, 100), rows -> {
            LinearLayout box = Ui.column(this);
            for (Stock.Movement m : rows) {
                Row r = new Row(getLayoutInflater().inflate(vn.aicf.mobile.R.layout.item_row, box, false));
                bindMovement(r, m);
                box.addView(r.itemView);
            }
            if (rows.isEmpty()) {
                box.addView(Ui.note(this, "Chưa có lần xuất / nhập nào."));
            }
            Ui.message(this, "Lịch sử · " + i.name, box);
        });
    }

    private void recipeDialog(Menu.Product p) {
        call(ApiClient.stock().recipe(p.id), recipe -> call(ApiClient.stock().ingredients(), all -> {
            String[] names = new String[all.size() + 1];
            names[0] = "— Chọn nguyên liệu —";
            for (int k = 0; k < all.size(); k++) {
                names[k + 1] = all.get(k).name + " (" + all.get(k).unit + ")";
            }
            LinearLayout rows = Ui.column(this);
            TextView error = Ui.note(this, "");
            error.setTextColor(Ui.color(this, "bad"));
            java.util.function.Consumer<Stock.RecipeLine> add = line -> {
                Spinner spinner = new Spinner(this);
                spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
                EditText amount = new EditText(this);
                amount.setHint("Lượng");
                amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                if (line != null) {
                    for (int k = 0; k < all.size(); k++) {
                        if (all.get(k).id == line.ingredientId) {
                            spinner.setSelection(k + 1);
                        }
                    }
                    amount.setText(Fmt.qty(line.quantity).replace(".", ""));
                }
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.addView(spinner, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3));
                row.addView(amount, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f));
                Button remove = Ui.outline(this, "✕", v -> rows.removeView((View) v.getParent()));
                row.addView(remove);
                rows.addView(row);
            };
            for (Stock.RecipeLine l : recipe.lines) {
                add.accept(l);
            }
            if (recipe.lines.isEmpty()) {
                add.accept(null);
            }
            LinearLayout box = Ui.column(this,
                    Ui.note(this, "Lượng nguyên liệu cho 1 phần " + p.name + ". Để trống hết = món không trừ kho."),
                    rows, Ui.outline(this, "+ Thêm nguyên liệu", v -> add.accept(null)), error);
            box.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), 0);
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            scroll.addView(box);
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Công thức · " + p.name)
                    .setView(scroll)
                    .setPositiveButton("Lưu công thức", null)
                    .setNegativeButton("Hủy", null)
                    .create();
            dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                List<Map<String, Object>> lines = new ArrayList<>();
                for (int k = 0; k < rows.getChildCount(); k++) {
                    LinearLayout row = (LinearLayout) rows.getChildAt(k);
                    int pos = ((Spinner) row.getChildAt(0)).getSelectedItemPosition();
                    String text = ((EditText) row.getChildAt(1)).getText().toString().trim().replace(',', '.');
                    if (pos == 0 && text.isEmpty()) {
                        continue;
                    }
                    double q;
                    try {
                        q = Double.parseDouble(text);
                    } catch (NumberFormatException e) {
                        q = 0;
                    }
                    if (pos == 0 || q <= 0) {
                        error.setText("Mỗi dòng cần chọn nguyên liệu và nhập lượng lớn hơn 0.");
                        return;
                    }
                    lines.add(ApiClient.body("ingredientId", all.get(pos - 1).id, "quantity", q));
                }
                ApiClient.send(ApiClient.stock().saveRecipe(p.id, ApiClient.body("lines", lines)), r -> {
                    dialog.dismiss();
                    toast("Đã lưu công thức " + p.name);
                }, (message, status) -> error.setText(message));
            }));
            dialog.show();
        }));
    }
}
