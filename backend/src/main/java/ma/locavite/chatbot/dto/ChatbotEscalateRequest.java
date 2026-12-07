package ma.locavite.chatbot.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChatbotEscalateRequest(
    @NotBlank(message = "L'email est requis")
    @Email(message = "Format d'email invalide")
    @Size(max = 180)
    String visitorEmail,
    @Size(max = 1000)
    String message,
    @Size(max = 100)
    String sessionId,
    @Size(max = 5)
    String language,
    @Pattern(regexp = "^(\\+212|0)[5-7]\\d{8}$", message = "Numéro WhatsApp marocain invalide")
    String visitorPhone,
    Boolean whatsappOptIn
) {
    public ChatbotEscalateRequest(String visitorEmail, String message, String sessionId, String language) {
        this(visitorEmail, message, sessionId, language, null, false);
    }

    @AssertTrue(message = "Un numéro de téléphone est requis pour recevoir une réponse WhatsApp")
    public boolean isWhatsappConsentValid() {
        return !Boolean.TRUE.equals(whatsappOptIn) || (visitorPhone != null && !visitorPhone.isBlank());
    }
}
