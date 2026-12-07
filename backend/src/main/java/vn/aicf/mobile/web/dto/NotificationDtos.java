package vn.aicf.mobile.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.aicf.mobile.domain.Notification;

import java.time.LocalDateTime;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record DeviceTokenRequest(
            @NotBlank(message = "thiếu mã thiết bị") @Size(max = 4096) String token,
            @Pattern(regexp = "WEB|ANDROID|IOS", message = "chỉ nhận WEB, ANDROID hoặc IOS") String platform) {
    }

    public record NotificationResponse(Long id, String title, String body, Long orderId, boolean read,
                                       LocalDateTime createdAt) {

        public static NotificationResponse of(Notification n) {
            return new NotificationResponse(n.getId(), n.getTitle(), n.getBody(), n.getOrderId(), n.isRead(), n.getCreatedAt());
        }
    }

    public record UnreadCount(long unread) {
    }
}
