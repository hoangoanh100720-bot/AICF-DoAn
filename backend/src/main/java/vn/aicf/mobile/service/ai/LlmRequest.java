package vn.aicf.mobile.service.ai;

import vn.aicf.mobile.config.AuthUser;

import java.util.List;

public record LlmRequest(AuthUser user, List<ChatTurn> history, String message, String systemPrompt, List<AiTool> tools) {
}
