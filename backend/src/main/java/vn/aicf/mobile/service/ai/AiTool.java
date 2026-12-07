package vn.aicf.mobile.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import vn.aicf.mobile.config.AuthUser;

import java.util.function.BiFunction;

public record AiTool(String name, String description, String schema, boolean managerOnly,
                     BiFunction<JsonNode, AuthUser, Object> handler) {
}
