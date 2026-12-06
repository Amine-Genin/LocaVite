package ma.locavite.chatbot.repository;

import ma.locavite.chatbot.domain.FaqEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FaqEntryRepository extends JpaRepository<FaqEntry, Long> {

    List<FaqEntry> findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc(String langue);

    List<FaqEntry> findByActifTrueOrderByLangueAscOrdreAsc();
}
