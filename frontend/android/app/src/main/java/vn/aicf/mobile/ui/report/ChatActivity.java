package vn.aicf.mobile.ui.report;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Shop;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Trợ lý AI: hỏi doanh thu, món bán chạy, kho sắp hết… Máy chủ gọi Gemini (có khóa API) hoặc trả lời theo từ khóa.
public class ChatActivity extends BaseActivity {

    private final List<Shop.ChatMessage> messages = new ArrayList<>();
    private RowAdapter<Shop.ChatMessage> adapter;
    private ChipGroup suggestions;
    private EditText input;
    private Button send;
    private boolean loaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Trợ lý AI");
        addHeader(Ui.outline(this, "🗑 Xóa hội thoại", v -> Ui.confirm(this, "Xóa hội thoại", "Xóa toàn bộ tin nhắn với trợ lý?", "Xóa",
                () -> call(ApiClient.report().clearChat(), r -> {
                    messages.clear();
                    adapter.show(messages);
                    showEmpty(true, "Hỏi trợ lý về doanh thu, món bán chạy, kho, nhân sự…");
                }))));
        adapter = new RowAdapter<>((row, m) -> {
            boolean mine = "user".equalsIgnoreCase(m.role);
            row.title(mine ? "🧑 Bạn" : "🤖 Trợ lý").sub(m.content);
            if (mine) {
                row.color("info");
            }
        });
        list.setAdapter(adapter);

        suggestions = new ChipGroup(this);
        suggestions.setSingleLine(true);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.addView(suggestions);
        input = new EditText(this);
        input.setHint("Nhập câu hỏi…");
        send = Ui.button(this, "Gửi", v -> ask(input.getText().toString().trim()));
        LinearLayout row = new LinearLayout(this);
        row.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(send);
        LinearLayout box = Ui.column(this, scroll, row);
        box.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        setBottom(box);
    }

    @Override
    protected void load() {
        call(ApiClient.report().chatStatus(), st -> {
            setSubtitle(st.mode);
            showSuggestions(st.suggestions);
            if (loaded) {
                return;
            }
            call(ApiClient.report().chatHistory(50), rows -> {
                loaded = true;
                messages.clear();
                messages.addAll(rows);
                draw();
            });
        });
    }

    private void setSubtitle(String mode) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle("LLM".equals(mode) ? "AI thật (Gemini)" : "Chế độ cơ bản (theo từ khóa)");
        }
    }

    private void showSuggestions(List<String> items) {
        suggestions.removeAllViews();
        if (items == null) {
            return;
        }
        for (String s : items) {
            Chip chip = new Chip(this);
            chip.setText(s);
            chip.setOnClickListener(v -> ask(s));
            suggestions.addView(chip);
        }
    }

    private void draw() {
        adapter.show(new ArrayList<>(messages));
        showEmpty(messages.isEmpty(), "Hỏi trợ lý về doanh thu, món bán chạy, kho, nhân sự…");
        if (!messages.isEmpty()) {
            list.scrollToPosition(messages.size() - 1);
        }
    }

    private void ask(String question) {
        if (question.isEmpty()) {
            return;
        }
        Shop.ChatMessage mine = new Shop.ChatMessage();
        mine.role = "user";
        mine.content = question;
        messages.add(mine);
        Shop.ChatMessage wait = new Shop.ChatMessage();
        wait.role = "assistant";
        wait.content = "Đang suy nghĩ…";
        messages.add(wait);
        draw();
        input.setText("");
        send.setEnabled(false);
        call(ApiClient.report().ask(ApiClient.body("message", question)), r -> {
            wait.content = r.reply + (r.notice == null ? "" : "\n\nℹ️ " + r.notice);
            setSubtitle(r.mode);
            showSuggestions(r.suggestions);
            send.setEnabled(true);
            draw();
        }, (message, status) -> {
            wait.content = "⚠ " + message;
            send.setEnabled(true);
            draw();
        });
    }
}
