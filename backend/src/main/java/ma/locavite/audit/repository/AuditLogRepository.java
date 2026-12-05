package ma.locavite.audit.repository;

import ma.locavite.audit.domain.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.time.Instant;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("SELECT a FROM AuditLog a WHERE a.userId = :userId OR (a.entity = 'USER' AND a.entityId = :userIdStr) ORDER BY a.timestamp DESC")
    List<AuditLog> findUserRelatedLogs(@Param("userId") Long userId, @Param("userIdStr") String userIdStr);

    List<AuditLog> findByEntityAndEntityIdInOrderByTimestampDesc(String entity, Collection<String> entityIds);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:userId IS NULL OR a.userId = :userId)
              AND (:action IS NULL OR LOWER(a.action) = LOWER(:action))
              AND (:entity IS NULL OR LOWER(a.entity) = LOWER(:entity))
              AND (:entityId IS NULL OR a.entityId = :entityId)
              AND (:from IS NULL OR a.timestamp >= :from)
              AND (:to IS NULL OR a.timestamp <= :to)
            """)
    Page<AuditLog> findFiltered(
            @Param("userId") Long userId,
            @Param("action") String action,
            @Param("entity") String entity,
            @Param("entityId") String entityId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    long countByUserIdAndActionAndTimestampAfter(Long userId, String action, Instant timestamp);

    long deleteByTimestampBefore(Instant timestamp);
}
