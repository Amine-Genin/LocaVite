package ma.locavite.chatbot.dto;

public record FaqEntryResponse(
    Long id,
    String intent,
    String question,
    String reponse,
    String categorie,
    String langue,
    int ordre
) {
}
