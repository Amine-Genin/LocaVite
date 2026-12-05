package ma.locavite.admin.export;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AdminExportJobRepository extends JpaRepository<AdminExportJob, Long> {
    Optional<AdminExportJob> findByIdAndAdminId(Long id, Long adminId);

    List<AdminExportJob> findByStatusAndExpiresAtBefore(AdminExportJobStatus status, Instant expiresAt);
}
