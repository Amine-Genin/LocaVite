package ma.locavite.chatbot.dto;

import java.util.List;
import java.util.Map;

public record ChatbotStatsResponse(
    long totalConversations,
    long resolvedCount,
    long escalatedCount,
    double resolutionRate,
    List<FrequentQuestionItem> frequentQuestions,
    Map<String, Long> byLanguage
) {
    public record FrequentQuestionItem(
        String intent,
        long count
    ) {
    }
}
