package ma.locavite.notification.service;

import ma.locavite.notification.domain.NotificationLog;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.repository.NotificationLogRepository;
import ma.locavite.notification.config.TwilioProperties;
import ma.locavite.reservation.domain.ContractLanguage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.retry.support.RetrySynchronizationManager;
import org.springframework.stereotype.Service;

@Service
public class WhatsAppServiceImpl implements WhatsAppService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppServiceImpl.class);
    private static final String CHANNEL = "WHATSAPP";

    private final TwilioGateway twilioGateway;
    private final NotificationLogRepository logRepository;
    private final NotificationTemplateService templateService;
    private final TwilioProperties twilioProperties;

    public WhatsAppServiceImpl(TwilioGateway twilioGateway,
                               NotificationLogRepository logRepository,
                               NotificationTemplateService templateService,
                               TwilioProperties twilioProperties) {
        this.twilioGateway = twilioGateway;
        this.logRepository = logRepository;
        this.templateService = templateService;
        this.twilioProperties = twilioProperties;
    }

    @Override
    @Retryable(
            retryFor = {Exception.class},
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2)
    )
    public boolean sendWhatsApp(String toPhoneNumber, String message) {
        return sendWhatsApp(null, null, toPhoneNumber, message, NotificationType.CONFIRMATION, ContractLanguage.FR);
    }

    @Override
    @Retryable(
            retryFor = {Exception.class},
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2)
    )
    public boolean sendWhatsApp(Long reservationId, Long userId, String toPhoneNumber, String message) {
        return sendWhatsApp(reservationId, userId, toPhoneNumber, message, NotificationType.CONFIRMATION, ContractLanguage.FR);
    }

    @Override
    @Retryable(
            retryFor = {Exception.class},
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2)
    )
    public boolean sendWhatsApp(Long reservationId, Long userId, String toPhoneNumber,
                                String message, NotificationType type) {
        return sendWhatsApp(reservationId, userId, toPhoneNumber, message, type, ContractLanguage.FR);
    }

    @Override
    @Retryable(
            retryFor = {Exception.class},
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2)
    )
    public boolean sendWhatsApp(Long reservationId, Long userId, String toPhoneNumber,
                                String message, NotificationType type, ContractLanguage language) {
        String formattedNumber = templateService.formatMoroccanPhoneNumber(toPhoneNumber);
        String notifType = (type != null) ? type.name() : NotificationType.CONFIRMATION.name();

        NotificationType effectiveType = type != null ? type : NotificationType.CONFIRMATION;
        ContractLanguage effectiveLanguage = language != null ? language : ContractLanguage.FR;
        String templateSid = twilioProperties.getWhatsappTemplateSid(effectiveType, effectiveLanguage);
        String providerMessageSid = twilioGateway.sendWhatsApp(formattedNumber, templateSid, message);

        int attempt = 1;
        if (RetrySynchronizationManager.getContext() != null) {
            attempt = RetrySynchronizationManager.getContext().getRetryCount() + 1;
        }

        saveLog(reservationId, userId, formattedNumber, notifType, message, "SENT", null, attempt, providerMessageSid);
        log.info("WhatsApp envoyé [reservationId={}, tentative={}, providerMessageSid={}]",
                reservationId, attempt, providerMessageSid);
        return true;
    }

    @Recover
    public boolean recover(Exception exception, Long reservationId, Long userId, String toPhoneNumber,
                           String message, NotificationType type, ContractLanguage language) {
        return recoverFailure(exception, reservationId, userId, toPhoneNumber, message, type, language);
    }

    @Recover
    public boolean recover(Exception exception, Long reservationId, Long userId, String toPhoneNumber,
                           String message, NotificationType type) {
        return recoverFailure(exception, reservationId, userId, toPhoneNumber, message, type, ContractLanguage.FR);
    }

    @Recover
    public boolean recover(Exception exception, Long reservationId, Long userId, String toPhoneNumber,
                           String message) {
        return recoverFailure(
                exception, reservationId, userId, toPhoneNumber, message,
                NotificationType.CONFIRMATION, ContractLanguage.FR);
    }

    @Recover
    public boolean recover(Exception exception, String toPhoneNumber, String message) {
        return recoverFailure(
                exception, null, null, toPhoneNumber, message,
                NotificationType.CONFIRMATION, ContractLanguage.FR);
    }

    private boolean recoverFailure(Exception exception, Long reservationId, Long userId, String toPhoneNumber,
                                   String message, NotificationType type, ContractLanguage language) {
        String formattedNumber = templateService.formatMoroccanPhoneNumber(toPhoneNumber);
        String notifType = (type != null) ? type.name() : NotificationType.CONFIRMATION.name();
        log.error("Échec définitif de l'envoi WhatsApp à {} après 3 tentatives [reservationId={}] : {}",
                formattedNumber, reservationId, exception.getMessage());
        saveLog(reservationId, userId, formattedNumber, notifType, message, "FAILED", exception.getMessage(), 3, null);
        return false;
    }

    private void saveLog(Long reservationId, Long userId, String recipient,
                         String notificationType, String content, String status,
                         String errorMessage, int attempts, String providerMessageSid) {
        if (logRepository == null) {
            return;
        }
        try {
            NotificationLog logEntry = new NotificationLog(
                    reservationId,
                    userId,
                    recipient,
                    CHANNEL,
                    notificationType,
                    content,
                    status,
                    errorMessage,
                    attempts
            );
            logEntry.setProviderMessageSid(providerMessageSid);
            logEntry.setDeliveryStatus("SENT".equals(status) ? "QUEUED" : null);
            logRepository.save(logEntry);
        } catch (Exception e) {
            log.error("Impossible d'enregistrer le log de notification WhatsApp : {}", e.getMessage());
        }
    }
}
