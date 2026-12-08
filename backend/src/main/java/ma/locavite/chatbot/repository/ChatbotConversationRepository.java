package ma.locavite.chatbot.repository;

import ma.locavite.chatbot.domain.ChatbotConversation;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ChatbotConversationRepository extends JpaRepository<ChatbotConversation, Long> {

    List<ChatbotConversation> findBySessionIdOrderByTimestampAsc(String sessionId);

    long countByEscalatedFalse();

    long countByEscalatedTrue();

    @Query("""
        SELECT c.intent, COUNT(c)
        FROM ChatbotConversation c
        WHERE c.escalated = false
        GROUP BY c.intent
        ORDER BY COUNT(c) DESC
    """)
    List<Object[]> aggregateFrequentIntents(Pageable pageable);

    @Query("""
        SELECT c.langue, COUNT(c)
        FROM ChatbotConversation c
        GROUP BY c.langue
    """)
    List<Object[]> aggregateByLanguage();
}
