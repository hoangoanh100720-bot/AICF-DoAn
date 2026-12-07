package vn.aicf.mobile.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record ChatRequest(@NotBlank(message = "hãy nhập câu hỏi") @Size(max = 2000, message = "tối đa 2000 ký tự") String message) {
    }

    public record ChatReply(String reply, String mode, String notice, List<String> suggestions) {
    }

    public record MessageResponse(Long id, String role, String content, String mode, LocalDateTime createdAt) {
    }

    public record ChatStatus(String mode, String provider, List<String> suggestions) {
    }
}
