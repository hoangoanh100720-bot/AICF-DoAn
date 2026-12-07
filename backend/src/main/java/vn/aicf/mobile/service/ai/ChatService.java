package vn.aicf.mobile.service.ai;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.ChatMessage;
import vn.aicf.mobile.repository.ChatMessageRepository;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.service.SettingsService;
import vn.aicf.mobile.web.dto.ChatDtos.ChatReply;
import vn.aicf.mobile.web.dto.ChatDtos.ChatStatus;
import vn.aicf.mobile.web.dto.ChatDtos.MessageResponse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
public class ChatService {

    private static final int MAX_STORED = 8000;
    private static final String[] DAY_NAMES = {"Thứ hai", "Thứ ba", "Thứ tư", "Thứ năm", "Thứ sáu", "Thứ bảy", "Chủ nhật"};

    private final ChatMessageRepository messages;
    private final UserRepository users;
    private final AiToolRegistry tools;
    private final OfflineAssistant offline;
    private final SettingsService settings;
    private final TransactionTemplate tx;
    private final LlmProvider llm;

    public ChatService(ChatMessageRepository messages, UserRepository users, AiToolRegistry tools, OfflineAssistant offline,
                       SettingsService settings, TransactionTemplate tx, LlmProvider llm) {
        this.messages = messages;
        this.users = users;
        this.tools = tools;
        this.offline = offline;
        this.settings = settings;
        this.tx = tx;
        this.llm = llm;
    }

    public ChatReply chat(AuthUser user, String message) {
        String msg = message == null ? "" : message.trim();
        if (msg.isEmpty()) {
            throw ApiException.badRequest("Hãy nhập câu hỏi");
        }
        List<ChatTurn> history = recentTurns(user.id(), 12);
        save(user.id(), ChatMessage.USER, msg, null);

        String reply = null;
        String mode = "OFFLINE";
        String notice = null;
        if (llm.hasKey()) {
            try {
                reply = llm.chat(new LlmRequest(user, history, msg, systemPrompt(user), tools.availableFor(user)));
                mode = "LLM";
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                log.warn("AI thật chưa trả lời được, dùng chế độ cơ bản: {}", e.toString());
                notice = "AI đang gặp sự cố (" + shorten(e.getMessage()) + ") nên mình trả lời bằng chế độ cơ bản.";
            }
        }
        if (reply == null) {
            reply = offline.answer(user, msg);
        }
        save(user.id(), ChatMessage.ASSISTANT, reply, mode);
        return new ChatReply(reply, mode, notice, offline.suggestions(user));
    }

    public ChatStatus status(AuthUser user) {
        boolean ready = llm.hasKey();
        return new ChatStatus(ready ? "LLM" : "OFFLINE", ready ? llm.id() + " / " + llm.model() : null, offline.suggestions(user));
    }

    public List<MessageResponse> history(AuthUser user, int limit) {
        List<ChatMessage> latest = tx.execute(s ->
                messages.findByUserIdOrderByIdDesc(user.id(), PageRequest.of(0, Math.max(1, Math.min(limit, 200)))));
        List<MessageResponse> out = new ArrayList<>();
        for (ChatMessage m : latest == null ? List.<ChatMessage>of() : latest) {
            out.add(new MessageResponse(m.getId(), m.getRole(), m.getContent(), m.getMode(), m.getCreatedAt()));
        }
        Collections.reverse(out);
        return out;
    }

    public void clear(AuthUser user) {
        tx.executeWithoutResult(s -> messages.deleteAllOfUser(user.id()));
    }

    public boolean llmReady() {
        return llm.hasKey();
    }

    private String systemPrompt(AuthUser user) {
        LocalDate today = LocalDate.now();
        String who = user.fullName() + " (" + user.role().label().toLowerCase() + " của quán)";
        return "Bạn là Trợ lý AI của quán cà phê \"" + settings.get(SettingsService.SHOP_NAME, "AICF Coffee")
                + "\", đang trò chuyện trong app bán hàng nội bộ của quán với " + who + ".\n"
                + "Hôm nay là " + DAY_NAMES[today.getDayOfWeek().getValue() - 1] + ", ngày " + today + " (giờ Việt Nam). Tiền tệ: đồng (đ).\n"
                + "Quy tắc:\n"
                + "- Trả lời bằng tiếng Việt, thân thiện, ngắn gọn (tối đa khoảng 120 từ), phù hợp màn hình điện thoại.\n"
                + "- Thực đơn, giá, đơn hàng, doanh thu: CHỈ dùng số liệu lấy từ công cụ, không bịa. Công cụ báo lỗi hoặc không có quyền thì nói thẳng.\n"
                + "- Cần khoảng ngày thì tự đổi \"hôm nay / hôm qua / tuần này\" thành ngày YYYY-MM-DD dựa vào ngày hôm nay.\n"
                + "- Bạn chỉ ĐỌC dữ liệu. Muốn gọi món, hủy đơn, thu tiền, sửa giá... thì hướng dẫn người dùng thao tác trong app.\n"
                + "- Không nhắc tới khóa API, mật khẩu hay chi tiết kỹ thuật nội bộ.";
    }

    private List<ChatTurn> recentTurns(Long userId, int n) {
        List<ChatMessage> latest = tx.execute(s -> messages.findByUserIdOrderByIdDesc(userId, PageRequest.of(0, n)));
        List<ChatTurn> out = new ArrayList<>();
        for (ChatMessage m : latest == null ? List.<ChatMessage>of() : latest) {
            out.add(new ChatTurn(m.getRole(), m.getContent()));
        }
        Collections.reverse(out);
        return out;
    }

    private void save(Long userId, String role, String content, String mode) {
        tx.executeWithoutResult(s -> {
            ChatMessage m = new ChatMessage();
            m.setUser(users.getReferenceById(userId));
            m.setRole(role);
            m.setContent(content.length() <= MAX_STORED ? content : content.substring(0, MAX_STORED - 1) + "…");
            m.setMode(mode);
            messages.save(m);
        });
    }

    private static String shorten(String s) {
        if (s == null) {
            return "lỗi không rõ";
        }
        return s.length() <= 140 ? s : s.substring(0, 139) + "…";
    }
}
