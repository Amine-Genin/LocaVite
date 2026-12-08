package ma.locavite.notification.dto;

public record PushStatusResponse(
        boolean subscribed,
        long subscriptionCount,
        boolean optOut,
        int unreadCount,
        String vapidPublicKey
) {}
