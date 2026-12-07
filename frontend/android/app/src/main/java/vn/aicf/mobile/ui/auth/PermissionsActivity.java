package vn.aicf.mobile.ui.auth;

import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Account;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.Ui;

// Chủ quán tick quyền cho từng vai trò; nhân viên thuộc vai trò đó thấy / dùng được chức năng tương ứng.
public class PermissionsActivity extends BaseActivity {

    private Account.PermMatrix matrix;
    private String current = "MANAGER";
    private final Map<String, Set<String>> drafts = new HashMap<>();
    private TextView summary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useScroll("Phân quyền");
    }

    @Override
    protected void load() {
        call(ApiClient.auth().permissions(), m -> {
            matrix = m;
            drafts.clear();
            draw();
        });
    }

    private Account.RolePerms role(String code) {
        for (Account.RolePerms r : matrix.roles) {
            if (r.role.equals(code)) {
                return r;
            }
        }
        return matrix.roles.get(0);
    }

    private Set<String> draft(String code) {
        if (!drafts.containsKey(code)) {
            drafts.put(code, new HashSet<>(role(code).perms));
        }
        return drafts.get(code);
    }

    private boolean dirty(String code) {
        return drafts.containsKey(code) && !drafts.get(code).equals(new HashSet<>(role(code).perms));
    }

    private void draw() {
        content.removeAllViews();
        Account.RolePerms info = role(current);
        boolean locked = !info.editable;
        Set<String> draft = draft(current);

        ChipGroup chips = new ChipGroup(this);
        chips.setSingleSelection(true);
        for (Account.RolePerms r : matrix.roles) {
            Chip chip = new Chip(this);
            chip.setText(r.label + (dirty(r.role) ? " •" : ""));
            chip.setCheckable(true);
            chip.setChecked(r.role.equals(current));
            chip.setOnClickListener(v -> {
                current = r.role;
                draw();
            });
            chips.addView(chip);
        }
        content.addView(chips);
        summary = Ui.note(this, "");
        content.addView(summary);

        Map<String, LinearLayout> groups = new LinkedHashMap<>();
        for (Account.PermInfo p : matrix.perms) {
            if (!groups.containsKey(p.group)) {
                groups.put(p.group, Ui.column(this, Ui.title(this, p.group)));
            }
            CheckBox box = new CheckBox(this);
            box.setText(p.label + "\n" + p.code);
            box.setChecked(locked || draft.contains(p.code));
            box.setEnabled(!locked);
            box.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    draft.add(p.code);
                } else {
                    draft.remove(p.code);
                }
                updateBottom();
            });
            groups.get(p.group).addView(box);
        }
        for (LinearLayout g : groups.values()) {
            content.addView(Ui.card(this, g));
        }
        content.addView(Ui.outline(this, "Khôi phục mặc định", v -> Ui.confirm(this, "Khôi phục mặc định?",
                "Quyền của 5 vai trò (trừ chủ quán) trở về như lúc mới cài. Những gì đã tick tay sẽ mất.", "Khôi phục",
                () -> call(ApiClient.auth().resetPermissions(), m -> {
                    toast("Đã khôi phục quyền mặc định");
                    matrix = m;
                    drafts.clear();
                    draw();
                }))));
        updateBottom();
    }

    private void updateBottom() {
        Account.RolePerms info = role(current);
        boolean locked = !info.editable;
        boolean dirty = dirty(current);
        summary.setText(locked ? "Chủ quán luôn có mọi quyền, không bỏ tick được."
                : info.label + ": đang tick " + draft(current).size() + "/" + matrix.perms.size() + " quyền." + (dirty ? " Chưa lưu." : ""));
        if (locked) {
            setBottom();
            return;
        }
        Button undo = Ui.outline(this, "Bỏ thay đổi", v -> {
            drafts.remove(current);
            draw();
        });
        undo.setEnabled(dirty);
        Button save = Ui.button(this, "Lưu quyền " + info.label, v -> save());
        save.setEnabled(dirty);
        setBottom(Ui.row(this, undo, save));
    }

    private void save() {
        call(ApiClient.auth().savePermissions(current, ApiClient.body("perms", new ArrayList<>(draft(current)))), saved -> {
            for (int i = 0; i < matrix.roles.size(); i++) {
                if (matrix.roles.get(i).role.equals(saved.role)) {
                    matrix.roles.set(i, saved);
                }
            }
            drafts.remove(current);
            toast("Đã lưu quyền " + saved.label + ". Có hiệu lực ngay.");
            draw();
        });
    }
}
