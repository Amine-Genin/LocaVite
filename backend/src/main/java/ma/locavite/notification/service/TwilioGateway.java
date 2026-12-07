package ma.locavite.notification.service;

import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.notification.config.TwilioProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@Component
public class TwilioGateway {

    private static final Logger log = LoggerFactory.getLogger(TwilioGateway.class);

    private final TwilioProperties twilioProperties;
    private final ObjectMapper objectMapper;
    private boolean initialized = false;

    public TwilioGateway(TwilioProperties twilioProperties, ObjectMapper objectMapper) {
        this.twilioProperties = twilioProperties;
        this.objectMapper = objectMapper;
    }

    public String sendSms(String to, String body) {
        String from = twilioProperties.getPhoneNumber();
        if (!isTwilioActive()) {
            String mockSid = "MOCK_SMS_" + UUID.randomUUID();
            log.info("[MOCK SMS] to={}, from={}, sid={}, body={}", to, from, mockSid, body);
            return mockSid;
        }

        ensureInitialized();
        Message message = Message.creator(new PhoneNumber(to), new PhoneNumber(from), body).create();
        log.info("Twilio SMS sent to={}, sid={}", to, message.getSid());
        return message.getSid();
    }

    public String sendWhatsApp(String to, String templateSid, String message) {
        String from = twilioProperties.getWhatsappNumber();
        String toFormatted = to.startsWith("whatsapp:") ? to : "whatsapp:" + to;
        String fromFormatted = from.startsWith("whatsapp:") ? from : "whatsapp:" + from;

        if (!isTwilioActive()) {
            String mockSid = "MOCK_WA_" + UUID.randomUUID();
            log.info("[MOCK WHATSAPP] to={}, templateSid={}, sid={}", toFormatted, templateSid, mockSid);
            return mockSid;
        }

        if (templateSid == null || templateSid.isBlank()) {
            throw new IllegalStateException("Aucun Content SID WhatsApp approuvé n'est configuré pour ce type et cette langue");
        }
        if (twilioProperties.getWhatsappStatusCallbackUrl() == null
                || twilioProperties.getWhatsappStatusCallbackUrl().isBlank()) {
            throw new IllegalStateException("L'URL du webhook de statut WhatsApp Twilio n'est pas configurée");
        }

        ensureInitialized();
        String contentVariables;
        try {
            contentVariables = objectMapper.writeValueAsString(Map.of("1", message));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Impossible de sérialiser les variables du template WhatsApp", exception);
        }
        Message messageResponse = Message.creator(
                new PhoneNumber(toFormatted),
                new PhoneNumber(fromFormatted),
                (String) null
        )
                .setContentSid(templateSid)
                .setContentVariables(contentVariables)
                .setStatusCallback(URI.create(twilioProperties.getWhatsappStatusCallbackUrl()))
                .create();
        log.info("Twilio WhatsApp accepted [recipient={}, sid={}]", toFormatted, messageResponse.getSid());
        return messageResponse.getSid();
    }

    public boolean isTwilioActive() {
        return twilioProperties.isEnabled()
                && twilioProperties.getAccountSid() != null
                && !twilioProperties.getAccountSid().isBlank()
                && !twilioProperties.getAccountSid().toLowerCase().contains("mock");
    }

    private synchronized void ensureInitialized() {
        if (!initialized) {
            Twilio.init(twilioProperties.getAccountSid(), twilioProperties.getAuthToken());
            initialized = true;
        }
    }
}
