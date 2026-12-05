package ma.locavite.admin.dto;

import ma.locavite.admin.domain.AdminNotification;

import java.time.Instant;

public record AdminNotificationResponse(
        Long id,
        Long adminId,
        String type,
        String titre,
        String message,
        String link,
        boolean lu,
        Instant createdAt
) {
    public static AdminNotificationResponse from(AdminNotification notification) {
        return new AdminNotificationResponse(
                notification.getId(),
                notification.getAdminId(),
                notification.getType(),
                notification.getTitre(),
                notification.getMessage(),
                notification.getLink(),
                notification.isLu(),
                notification.getCreatedAt()
        );
    }
}
