package ma.locavite.audit.scheduler;

import ma.locavite.audit.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class AuditLogRetentionScheduler {
    private static final Logger log = LoggerFactory.getLogger(AuditLogRetentionScheduler.class);
    private static final long RETENTION_DAYS = 365;

    private final AuditLogRepository auditLogRepository;

    public AuditLogRetentionScheduler(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Scheduled(cron = "${locavite.audit.cleanup-cron:0 15 3 * * *}")
    @Transactional
    public void deleteExpiredLogs() {
        Instant cutoff = Instant.now().minus(RETENTION_DAYS, ChronoUnit.DAYS);
        long deletedCount = auditLogRepository.deleteByTimestampBefore(cutoff);
        if (deletedCount > 0) {
            log.info("Audit log retention removed expired records [count={}, cutoff={}]", deletedCount, cutoff);
        }
    }
}
