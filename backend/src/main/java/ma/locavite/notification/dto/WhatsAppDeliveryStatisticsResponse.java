package ma.locavite.notification.dto;

public record WhatsAppDeliveryStatisticsResponse(
        long total,
        long sent,
        long failed,
        long delivered,
        long read,
        long queued
) {
}
