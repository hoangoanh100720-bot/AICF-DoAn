package vn.aicf.mobile.ui.order;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import retrofit2.Call;
import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.CartDb;
import vn.aicf.mobile.model.Menu;
import vn.aicf.mobile.model.Orders;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Chọn món: chạm món để thêm vào phiếu nháp (lưu SQLite), món hết nguyên liệu bị khóa; gửi xong trả mã đơn về Bill.
public class PickerActivity extends BaseActivity {

    private String target;
    private long orderId;
    private long tableId;
    private String okText;
    private CartDb cart;
    private List<Menu.Product> products = new ArrayList<>();
    private List<Menu.Option> options = new ArrayList<>();
    private String category;
    private String query = "";
    private boolean loaded;
    private ChipGroup chips;
    private Button cartButton;
    private RowAdapter<Menu.Product> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        target = getIntent().getStringExtra("target");
        orderId = getIntent().getLongExtra("orderId", -1);
        tableId = getIntent().getLongExtra("tableId", -1);
        okText = getIntent().getStringExtra("okText");
        cart = new CartDb(this);
        useList(getIntent().getStringExtra("title") + " · Chọn món");

        EditText search = new EditText(this);
        search.setHint("🔍 Tìm món…");
        Ui.onChange(search, s -> {
            query = s.trim().toLowerCase();
            filter();
        });
        chips = new ChipGroup(this);
        chips.setSingleLine(true);
        chips.setSingleSelection(true);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.addView(chips);
        addHeader(search, scroll);

        list.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new RowAdapter<>(R.layout.item_product, (row, p) -> {
            int count = countOf(p.id);
            row.image(p.imageUrl)
                    .title(p.name)
                    .sub(p.canOrder() ? Fmt.money(p.price) : p.soldOut ? "Đã hết" : "Tạm ngưng")
                    .sub2(p.canOrder() && !optionsFor(p).isEmpty() ? "Tùy chọn: " + String.join(" · ", groups(optionsFor(p)).keySet()) : null)
                    .rightPill(count > 0 ? "×" + count : null, "ok")
                    .pill(!p.canOrder() ? (p.soldOut ? "Đã hết" : "Tạm ngưng") : p.bestSeller ? "Bán chạy" : null, p.canOrder() ? "info" : "bad");
            if (p.canOrder()) {
                row.click(() -> tap(p));
            } else {
                row.dim();
            }
        });
        list.setAdapter(adapter);
        cartButton = Ui.button(this, "", v -> openCart());
        setBottom(cartButton);
    }

    @Override
    protected void load() {
        call(ApiClient.menu().products(), items -> call(ApiClient.menu().options(), opts -> {
            products = items;
            options = opts;
            drawChips();
            filter();
            if (!loaded && !cart.lines(target).isEmpty()) {
                toast("Còn " + count() + " món chọn dở lần trước");
            }
            loaded = true;
        }));
    }

    private void drawChips() {
        Set<String> cats = new LinkedHashSet<>();
        for (Menu.Product p : products) {
            cats.add(p.categoryName);
        }
        chips.removeAllViews();
        List<String> all = new ArrayList<>();
        all.add(null);
        all.addAll(cats);
        for (String c : all) {
            Chip chip = new Chip(this);
            chip.setText(c == null ? "Tất cả" : c);
            chip.setCheckable(true);
            chip.setChecked(c == null ? category == null : c.equals(category));
            chip.setOnClickListener(v -> {
                category = c;
                drawChips();
                filter();
            });
            chips.addView(chip);
        }
    }

    private void filter() {
        List<Menu.Product> shown = new ArrayList<>();
        for (Menu.Product p : products) {
            if ((category == null || category.equals(p.categoryName)) && p.name.toLowerCase().contains(query)) {
                shown.add(p);
            }
        }
        adapter.show(shown);
        showEmpty(shown.isEmpty() && loaded, "Không có món phù hợp");
        refreshCartButton();
    }

    private List<Menu.Option> optionsFor(Menu.Product p) {
        List<Menu.Option> out = new ArrayList<>();
        for (Menu.Option o : options) {
            if (o.available && (o.categoryId == null || o.categoryId == p.categoryId)) {
                out.add(o);
            }
        }
        return out;
    }

    private static Map<String, List<Menu.Option>> groups(List<Menu.Option> opts) {
        Map<String, List<Menu.Option>> groups = new LinkedHashMap<>();
        for (Menu.Option o : opts) {
            groups.computeIfAbsent(o.groupName, k -> new ArrayList<>()).add(o);
        }
        return groups;
    }

    private void tap(Menu.Product p) {
        List<Menu.Option> opts = optionsFor(p);
        if (opts.isEmpty()) {
            cart.add(target, p, new ArrayList<>());
            filter();
            return;
        }
        chooseOptions(p, opts);
    }

    // Nhóm "chọn 1" (Size) có sẵn lựa chọn đầu tiên còn bán; nhóm chọn nhiều (Topping) để trống
    private void chooseOptions(Menu.Product p, List<Menu.Option> opts) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        List<CompoundButton> inputs = new ArrayList<>();
        List<Menu.Option> inputOptions = new ArrayList<>();
        boolean blocked = false;
        for (Map.Entry<String, List<Menu.Option>> g : groups(opts).entrySet()) {
            boolean single = false;
            for (Menu.Option o : g.getValue()) {
                single |= o.singleChoice;
            }
            box.addView(Ui.title(this, g.getKey() + (single ? " (chọn 1)" : " (chọn nhiều)")));
            RadioGroup radios = new RadioGroup(this);
            boolean picked = false;
            for (Menu.Option o : g.getValue()) {
                String label = o.name + "  " + (o.soldOut ? "· Hết" : o.price > 0 ? "+" + Fmt.money(o.price) : "· Miễn phí");
                CompoundButton input = single ? new RadioButton(this) : new CheckBox(this);
                input.setText(label);
                input.setEnabled(!o.soldOut);
                if (single && !picked && !o.soldOut) {
                    picked = true;
                    input.setChecked(true);
                }
                if (single) {
                    input.setId(android.view.View.generateViewId());
                    radios.addView(input);
                } else {
                    box.addView(input);
                }
                inputs.add(input);
                inputOptions.add(o);
            }
            if (single) {
                box.addView(radios);
                blocked |= !picked;
            }
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(p.name + " · " + Fmt.money(p.price))
                .setView(box)
                .setPositiveButton(blocked ? "Lựa chọn bắt buộc đã hết" : "Thêm vào phiếu", (d, w) -> {
                    List<Menu.Option> chosen = new ArrayList<>();
                    for (int i = 0; i < inputs.size(); i++) {
                        if (inputs.get(i).isChecked()) {
                            chosen.add(inputOptions.get(i));
                        }
                    }
                    cart.add(target, p, chosen);
                    filter();
                })
                .setNegativeButton("Hủy", null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!blocked);
    }

    private int count() {
        int n = 0;
        for (CartDb.Line l : cart.lines(target)) {
            n += l.quantity;
        }
        return n;
    }

    private int countOf(long productId) {
        int n = 0;
        for (CartDb.Line l : cart.lines(target)) {
            if (l.productId == productId) {
                n += l.quantity;
            }
        }
        return n;
    }

    private long sum(List<CartDb.Line> lines) {
        long s = 0;
        for (CartDb.Line l : lines) {
            s += l.total();
        }
        return s;
    }

    private void refreshCartButton() {
        List<CartDb.Line> lines = cart.lines(target);
        int n = count();
        cartButton.setEnabled(n > 0);
        cartButton.setText(n == 0 ? "Chạm vào món để thêm" : "Xem món đã chọn · " + n + " món · " + Fmt.money(sum(lines)));
    }

    private void openCart() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 16));
        sheet.setContentView(box);
        drawCart(sheet, box);
        sheet.setOnDismissListener(d -> filter());
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
    }

    private void drawCart(BottomSheetDialog sheet, LinearLayout box) {
        List<CartDb.Line> lines = cart.lines(target);
        if (lines.isEmpty()) {
            sheet.dismiss();
            return;
        }
        box.removeAllViews();
        box.addView(Ui.big(this, "Món đã chọn", 18));
        for (CartDb.Line l : lines) {
            EditText note = new EditText(this);
            note.setHint("Ghi chú (ít đá, ít ngọt…)");
            note.setText(l.note);
            note.setOnFocusChangeListener((v, focus) -> {
                if (!focus) {
                    cart.setNote(target, l.key, note.getText().toString());
                }
            });
            Ui.onChange(note, s -> cart.setNote(target, l.key, s));
            box.addView(Ui.card(this,
                    Ui.row(this, Ui.title(this, l.name), Ui.title(this, Fmt.money(l.total()))),
                    l.optionsText == null ? null : Ui.note(this, l.optionsText + (l.optionsPrice > 0 ? " (+" + Fmt.money(l.optionsPrice) + " / phần)" : "")),
                    Ui.row(this,
                            Ui.outline(this, "−", v -> {
                                cart.setQuantity(target, l.key, l.quantity - 1);
                                drawCart(sheet, box);
                            }),
                            Ui.big(this, "  " + l.quantity, 18),
                            Ui.outline(this, "+", v -> {
                                cart.setQuantity(target, l.key, l.quantity + 1);
                                drawCart(sheet, box);
                            })),
                    note));
        }
        Button send = Ui.button(this, okText + " · " + count() + " món · " + Fmt.money(sum(lines)), null);
        send.setOnClickListener(v -> send(send, sheet));
        box.addView(send);
    }

    private void send(Button send, BottomSheetDialog sheet) {
        List<CartDb.Line> lines = cart.lines(target);
        String requestId = cart.requestId(target);
        Call<Orders.Order> call = orderId > 0
                ? ApiClient.order().addItems(orderId, ApiClient.body("items", CartDb.toRequest(lines), "requestId", requestId))
                : ApiClient.order().create(ApiClient.body("orderType", tableId > 0 ? "DINE_IN" : "TAKEAWAY",
                "tableId", tableId > 0 ? tableId : null, "items", CartDb.toRequest(lines), "requestId", requestId));
        send.setEnabled(false);
        call(call, o -> {
            cart.clear(target);
            sheet.dismiss();
            setResult(RESULT_OK, new Intent().putExtra("orderId", o.id));
            finish();
        }, (message, status) -> {
            Ui.alert(this, message);
            send.setEnabled(true);
        });
    }
}
