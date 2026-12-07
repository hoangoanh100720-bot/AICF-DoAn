package vn.aicf.mobile.ui.common;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import retrofit2.Call;
import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;

// Hộp nhập liệu dựng bằng code: .text(..).number(..).toggle(..) rồi .show("Lưu", gọi API, xong thì làm gì).
// Lỗi từ máy chủ hiện ngay trong hộp, hộp chỉ đóng khi lưu thành công.
public class FormDialog {

    public interface Submit<T> {
        Call<T> call(FormDialog form);
    }

    private static class Field {
        String label;
        View input;
        TextInputLayout layout;
        String[] values;
        boolean required;
    }

    private final Context context;
    private final String title;
    private final LinearLayout box;
    private final TextView error;
    private final Map<String, Field> fields = new LinkedHashMap<>();
    private Field last;
    private AlertDialog dialog;

    public FormDialog(Context context, String title) {
        this.context = context;
        this.title = title;
        box = Ui.column(context);
        box.setPadding(Ui.dp(context, 20), Ui.dp(context, 8), Ui.dp(context, 20), 0);
        error = new TextView(context);
        error.setTextColor(context.getColor(R.color.bad));
        error.setVisibility(View.GONE);
    }

    public FormDialog text(String name, String label, String value) {
        return input(name, label, value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    }

    public FormDialog multiline(String name, String label, String value) {
        return input(name, label, value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    }

    public FormDialog email(String name, String label, String value) {
        return input(name, label, value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
    }

    public FormDialog phone(String name, String label, String value) {
        return input(name, label, value, InputType.TYPE_CLASS_PHONE);
    }

    public FormDialog plain(String name, String label, String value) {
        return input(name, label, value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
    }

    public FormDialog password(String name, String label) {
        input(name, label, null, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        last.layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        return this;
    }

    public FormDialog number(String name, String label, Long value) {
        return input(name, label, value == null ? null : String.valueOf(value), InputType.TYPE_CLASS_NUMBER);
    }

    public FormDialog decimal(String name, String label, Double value) {
        String text = value == null ? null : value == Math.rint(value) ? String.valueOf(value.longValue()) : String.valueOf(value);
        return input(name, label, text, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
    }

    public FormDialog date(String name, String label, String value) {
        input(name, label, value, InputType.TYPE_NULL);
        EditText e = (EditText) last.input;
        e.setFocusable(false);
        e.setOnClickListener(v -> Ui.pickDate(context, e.getText().toString(), e::setText));
        return this;
    }

    public FormDialog time(String name, String label, String value) {
        input(name, label, value == null ? null : Fmt.hm(value), InputType.TYPE_NULL);
        EditText e = (EditText) last.input;
        e.setFocusable(false);
        e.setOnClickListener(v -> Ui.pickTime(context, e.getText().toString(), e::setText));
        return this;
    }

    public FormDialog select(String name, String label, String[] values, String[] labels, String value) {
        Field f = new Field();
        f.label = label;
        f.values = values;
        Spinner spinner = new Spinner(context);
        spinner.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, labels));
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                spinner.setSelection(i);
            }
        }
        f.input = spinner;
        box.addView(Ui.note(context, label));
        box.addView(spinner);
        fields.put(name, f);
        last = f;
        return this;
    }

    public FormDialog toggle(String name, String label, boolean value) {
        Field f = new Field();
        f.label = label;
        SwitchMaterial sw = new SwitchMaterial(context);
        sw.setText(label);
        sw.setChecked(value);
        f.input = sw;
        box.addView(sw);
        fields.put(name, f);
        last = f;
        return this;
    }

    public FormDialog required() {
        last.required = true;
        if (last.layout != null) {
            last.layout.setHint(last.label + " *");
        }
        return this;
    }

    public FormDialog hint(String helper) {
        if (last.layout != null) {
            last.layout.setHelperText(helper);
        } else {
            note(helper);
        }
        return this;
    }

    public FormDialog note(String text) {
        box.addView(Ui.note(context, text));
        return this;
    }

    public FormDialog extra(View view) {
        if (view != null) {
            box.addView(view);
        }
        return this;
    }

    public FormDialog watch(String name, Consumer<String> listener) {
        Ui.onChange((EditText) fields.get(name).input, listener);
        return this;
    }

    public String text(String name) {
        Field f = fields.get(name);
        if (f.input instanceof Spinner) {
            String v = f.values[((Spinner) f.input).getSelectedItemPosition()];
            return v.isEmpty() ? null : v;
        }
        String v = ((EditText) f.input).getText().toString().trim();
        return v.isEmpty() ? null : v;
    }

    public Long num(String name) {
        String v = text(name);
        return v == null ? null : Long.valueOf(v);
    }

    public Double dec(String name) {
        String v = text(name);
        return v == null ? null : Double.valueOf(v.replace(',', '.'));
    }

    public boolean bool(String name) {
        return ((SwitchMaterial) fields.get(name).input).isChecked();
    }

    public void error(String message) {
        error.setText(message);
        error.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    public void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
        }
    }

    public <T> void show(String okText, Submit<T> submit, ApiClient.Ok<T> done) {
        box.addView(error);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(box);
        dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton(okText, null)
                .setNegativeButton("Hủy", null)
                .create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setOnClickListener(v -> {
                String problem = validate();
                if (problem != null) {
                    error(problem);
                    return;
                }
                error(null);
                Call<T> call = submit.call(this);
                if (call == null) {
                    return;
                }
                ok.setEnabled(false);
                ApiClient.send(call, data -> {
                    dialog.dismiss();
                    done.on(data);
                }, (message, status) -> {
                    error(message);
                    ok.setEnabled(true);
                });
            });
        });
        dialog.show();
    }

    private String validate() {
        for (Field f : fields.values()) {
            if (!(f.input instanceof EditText)) {
                continue;
            }
            String v = ((EditText) f.input).getText().toString().trim();
            if (f.required && v.isEmpty()) {
                return "Vui lòng nhập " + f.label.toLowerCase();
            }
            int type = ((EditText) f.input).getInputType();
            if (!v.isEmpty() && (type & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER) {
                try {
                    Double.parseDouble(v.replace(',', '.'));
                } catch (NumberFormatException e) {
                    return f.label + ": phải là số";
                }
            }
        }
        return null;
    }

    private FormDialog input(String name, String label, String value, int inputType) {
        Field f = new Field();
        f.label = label;
        TextInputLayout layout = new TextInputLayout(context);
        layout.setHint(label);
        TextInputEditText edit = new TextInputEditText(layout.getContext());
        edit.setInputType(inputType);
        if (value != null) {
            edit.setText(value);
        }
        layout.addView(edit);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(context, 6);
        box.addView(layout, lp);
        f.input = edit;
        f.layout = layout;
        fields.put(name, f);
        last = f;
        return this;
    }
}
