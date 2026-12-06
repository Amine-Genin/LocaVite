package ma.locavite.chatbot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatbotMessageRequest(
    @NotBlank(message = "Le message ne peut pas être vide")
    @Size(max = 1000, message = "Le message ne doit pas dépasser 1000 caractères")
    String message,
    @Size(max = 100)
    String sessionId,
    @Size(max = 5)
    String language
) {
}
