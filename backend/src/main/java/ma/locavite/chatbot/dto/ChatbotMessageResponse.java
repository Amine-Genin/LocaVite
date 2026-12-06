package ma.locavite.chatbot.dto;

import java.util.List;

public record ChatbotMessageResponse(
    String sessionId,
    String reply,
    List<String> quickReplies,
    String intent,
    double confidence,
    String language,
    boolean escalated
) {
}
