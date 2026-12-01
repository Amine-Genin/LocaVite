package ma.locavite.audit.repository;

import ma.locavite.audit.domain.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("SELECT a FROM AuditLog a WHERE a.userId = :userId OR (a.entity = 'USER' AND a.entityId = :userIdStr) ORDER BY a.timestamp DESC")
    List<AuditLog> findUserRelatedLogs(@Param("userId") Long userId, @Param("userIdStr") String userIdStr);

    List<AuditLog> findByEntityAndEntityIdInOrderByTimestampDesc(String entity, Collection<String> entityIds);
}
