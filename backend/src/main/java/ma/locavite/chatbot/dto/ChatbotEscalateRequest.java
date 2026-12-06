package ma.locavite.chatbot.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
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
    String language
) {
}
