package vn.aicf.mobile.web.dto;

import jakarta.validation.constraints.Size;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;

public final class SePayDtos {

    private SePayDtos() {
    }

    public record PaymentCheck(boolean paid, boolean autoConfirm, String message, OrderResponse order) {
    }

    public record SePaySettings(boolean apiTokenSet) {
    }

    public record SePaySettingsRequest(
            @Size(max = 200) String apiToken,
            Boolean clear) {
    }
}
