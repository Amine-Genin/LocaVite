package ma.locavite.admin.export;

import ma.locavite.document.service.MinioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class AdminExportCleanupScheduler {
    private static final Logger log = LoggerFactory.getLogger(AdminExportCleanupScheduler.class);

    private final AdminExportJobRepository jobRepository;
    private final MinioService minioService;

    public AdminExportCleanupScheduler(AdminExportJobRepository jobRepository, MinioService minioService) {
        this.jobRepository = jobRepository;
        this.minioService = minioService;
    }

    @Scheduled(fixedDelayString = "${locavite.exports.cleanup-interval-ms:3600000}")
    public void deleteExpiredExports() {
        for (AdminExportJob job : jobRepository.findByStatusAndExpiresAtBefore(AdminExportJobStatus.READY, Instant.now())) {
            try {
                minioService.deleteExport(job.getObjectPath());
                job.setStatus(AdminExportJobStatus.EXPIRED);
                job.setObjectPath(null);
                jobRepository.save(job);
            } catch (RuntimeException exception) {
                log.error("Impossible de supprimer l'export arrivé à expiration [jobId={}]", job.getId(), exception);
            }
        }
    }
}
