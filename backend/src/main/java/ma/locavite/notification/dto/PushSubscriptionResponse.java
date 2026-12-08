package ma.locavite.notification.dto;

public record PushSubscriptionResponse(
        Long id,
        Long userId,
        String endpoint,
        boolean subscribed,
        boolean optOut,
        int unreadCount
) {}
