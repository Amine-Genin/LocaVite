package ma.locavite.chatbot.event;

public record ChatbotReplyEvent(
        Long userId,
        String sessionId,
        String reply
) {}
