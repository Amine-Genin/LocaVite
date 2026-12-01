package ma.locavite.document.repository;

import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import ma.locavite.document.domain.DocumentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByUserIdOrderByUploadedAtDesc(Long userId);

    List<Document> findByUserIdInOrderByUploadedAtDesc(Collection<Long> userIds);

    Optional<Document> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndType(Long userId, DocumentType type);

    boolean existsByUserIdAndTypeAndStatus(Long userId, DocumentType type, DocumentStatus status);

    @Query("SELECT COUNT(DISTINCT d.user.id) FROM Document d WHERE d.status = :status AND d.user.deleted = false")
    long countDistinctUsersByStatus(@Param("status") DocumentStatus status);
}
