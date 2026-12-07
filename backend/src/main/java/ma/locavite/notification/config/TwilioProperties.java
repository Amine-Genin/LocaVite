package ma.locavite.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.reservation.domain.ContractLanguage;

import java.util.Map;

@Configuration
@ConfigurationProperties(prefix = "twilio")
public class TwilioProperties {

    private boolean enabled = false;
    private String accountSid = "mock-account-sid";
    private String authToken = "mock-auth-token";
    private String phoneNumber = "+212522000000";
    private String whatsappNumber = "whatsapp:+14155238886";
    private String whatsappStatusCallbackUrl = "";
    private Map<String, Map<String, String>> whatsappTemplates = Map.of();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getAccountSid() {
        return accountSid;
    }

    public void setAccountSid(String accountSid) {
        this.accountSid = accountSid;
    }

    public String getAuthToken() {
        return authToken;
    }

    public void setAuthToken(String authToken) {
        this.authToken = authToken;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getWhatsappNumber() {
        return whatsappNumber;
    }

    public void setWhatsappNumber(String whatsappNumber) {
        this.whatsappNumber = whatsappNumber;
    }

    public String getWhatsappStatusCallbackUrl() {
        return whatsappStatusCallbackUrl;
    }

    public void setWhatsappStatusCallbackUrl(String whatsappStatusCallbackUrl) {
        this.whatsappStatusCallbackUrl = whatsappStatusCallbackUrl;
    }

    public Map<String, Map<String, String>> getWhatsappTemplates() {
        return whatsappTemplates;
    }

    public void setWhatsappTemplates(Map<String, Map<String, String>> whatsappTemplates) {
        this.whatsappTemplates = whatsappTemplates != null ? whatsappTemplates : Map.of();
    }

    public String getWhatsappTemplateSid(NotificationType type, ContractLanguage language) {
        String typeKey = type.name().toLowerCase().replace('_', '-');
        String languageKey = language.name().toLowerCase();
        String configured = getTemplateSid(typeKey, languageKey);
        return configured != null ? configured : getTemplateSid("default", languageKey);
    }

    private String getTemplateSid(String type, String language) {
        Map<String, String> translations = whatsappTemplates.get(type);
        if (translations == null) {
            return null;
        }
        String sid = translations.get(language);
        return sid != null && !sid.isBlank() ? sid : null;
    }
}
