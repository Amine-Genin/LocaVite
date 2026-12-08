package ma.locavite.notification.controller;

import ma.locavite.notification.dto.WhatsAppDeliveryStatisticsResponse;
import ma.locavite.notification.repository.NotificationLogRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/notifications/whatsapp")
@PreAuthorize("hasRole('ADMIN')")
public class AdminWhatsAppStatsController {

    private static final String WHATSAPP = "WHATSAPP";

    private final NotificationLogRepository logRepository;

    public AdminWhatsAppStatsController(NotificationLogRepository logRepository) {
        this.logRepository = logRepository;
    }

    @GetMapping("/stats")
    public WhatsAppDeliveryStatisticsResponse getStatistics() {
        long failed = logRepository.countByChannelIgnoreCaseAndStatusIgnoreCase(WHATSAPP, "FAILED")
                + logRepository.countByChannelIgnoreCaseAndDeliveryStatusIgnoreCase(WHATSAPP, "FAILED");
        return new WhatsAppDeliveryStatisticsResponse(
                logRepository.countByChannelIgnoreCase(WHATSAPP),
                logRepository.countByChannelIgnoreCaseAndStatusIgnoreCase(WHATSAPP, "SENT"),
                failed,
                logRepository.countByChannelIgnoreCaseAndDeliveryStatusIgnoreCase(WHATSAPP, "DELIVERED"),
                logRepository.countByChannelIgnoreCaseAndDeliveryStatusIgnoreCase(WHATSAPP, "READ"),
                logRepository.countByChannelIgnoreCaseAndDeliveryStatusIgnoreCase(WHATSAPP, "QUEUED")
        );
    }
}
