package ma.locavite.ocr.repository;

import ma.locavite.ocr.domain.OcrResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OcrResultRepository extends JpaRepository<OcrResult, Long> {

    List<OcrResult> findByDocumentIdOrderByCreatedAtDesc(Long documentId);

    Optional<OcrResult> findTopByDocumentIdOrderByCreatedAtDesc(Long documentId);
}
