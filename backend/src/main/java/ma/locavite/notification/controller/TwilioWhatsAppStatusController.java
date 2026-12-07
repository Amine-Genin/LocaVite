package ma.locavite.notification.controller;

import com.twilio.security.RequestValidator;
import ma.locavite.notification.config.TwilioProperties;
import ma.locavite.notification.domain.NotificationLog;
import ma.locavite.notification.repository.NotificationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications/twilio/whatsapp")
public class TwilioWhatsAppStatusController {

    private static final Logger log = LoggerFactory.getLogger(TwilioWhatsAppStatusController.class);

    private final TwilioProperties twilioProperties;
    private final NotificationLogRepository logRepository;

    public TwilioWhatsAppStatusController(TwilioProperties twilioProperties,
                                          NotificationLogRepository logRepository) {
        this.twilioProperties = twilioProperties;
        this.logRepository = logRepository;
    }

    @PostMapping(value = "/status", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Void> updateStatus(
            @RequestParam Map<String, String> parameters,
            @RequestHeader(value = "X-Twilio-Signature", required = false) String signature) {
        String url = twilioProperties.getWhatsappStatusCallbackUrl();
        if (!isValidSignature(signature, url, parameters)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Signature Twilio invalide");
        }

        String messageSid = parameters.get("MessageSid");
        String deliveryStatus = parameters.get("MessageStatus");
        if (messageSid == null || messageSid.isBlank() || deliveryStatus == null || deliveryStatus.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "MessageSid et MessageStatus sont requis");
        }

        logRepository.findByProviderMessageSid(messageSid).ifPresentOrElse(notification -> {
            notification.setDeliveryStatus(deliveryStatus.trim().toUpperCase(Locale.ROOT));
            String errorCode = parameters.get("ErrorCode");
            if (errorCode != null && !errorCode.isBlank()) {
                notification.setErrorMessage("Erreur de livraison Twilio " + errorCode.trim());
            }
            logRepository.save(notification);
        }, () -> log.warn("Accusé WhatsApp reçu pour un SID inconnu [providerMessageSid={}]", messageSid));

        return ResponseEntity.noContent().build();
    }

    private boolean isValidSignature(String signature, String url, Map<String, String> parameters) {
        String authToken = twilioProperties.getAuthToken();
        if (signature == null || url == null || url.isBlank() || authToken == null || authToken.isBlank()
                || authToken.toLowerCase(Locale.ROOT).contains("mock")) {
            return false;
        }
        return new RequestValidator(authToken).validate(url, parameters, signature);
    }
}
