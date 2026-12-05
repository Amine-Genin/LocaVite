package ma.locavite.admin.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.admin.service.StatisticsExportService;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.document.service.MinioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;

@Service
public class AdminExportWorker {
    private static final Logger log = LoggerFactory.getLogger(AdminExportWorker.class);
    private static final long EXPORT_TTL_SECONDS = 24 * 60 * 60;

    private final AdminExportJobRepository jobRepository;
    private final UserRepository userRepository;
    private final AdminReportDataService reportDataService;
    private final AdminExportFileGenerator fileGenerator;
    private final StatisticsExportService statisticsExportService;
    private final MinioService minioService;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    public AdminExportWorker(
            AdminExportJobRepository jobRepository,
            UserRepository userRepository,
            AdminReportDataService reportDataService,
            AdminExportFileGenerator fileGenerator,
            StatisticsExportService statisticsExportService,
            MinioService minioService,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper) {
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.reportDataService = reportDataService;
        this.fileGenerator = fileGenerator;
        this.statisticsExportService = statisticsExportService;
        this.minioService = minioService;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    @Async("adminExportTaskExecutor")
    public CompletableFuture<Void> processExport(Long jobId) {
        AdminExportJob job = null;
        String objectPath = null;
        try {
            SecurityContextHolder.clearContext();
            job = jobRepository.findById(jobId)
                    .orElseThrow(() -> new IllegalArgumentException("Export introuvable : " + jobId));
            job.setStatus(AdminExportJobStatus.PROCESSING);
            jobRepository.save(job);

            User admin = userRepository.findById(job.getAdminId())
                    .orElseThrow(() -> new IllegalStateException("Administrateur de l'export introuvable"));
            if (!Boolean.TRUE.equals(admin.getActive()) || Boolean.TRUE.equals(admin.getDeleted())) {
                throw new IllegalStateException("Le compte administrateur est inactif");
            }
            installAdminSecurityContext(admin);

            AdminExportFilters filters = objectMapper.readValue(job.getFiltersJson(), AdminExportFilters.class);
            String filename = AdminExportService.filename(job.getType(), job.getFormat());
            byte[] content;
            if (job.getType() == AdminExportType.STATISTICS) {
                content = statisticsExportService.exportReport(
                        job.getFormat() == AdminExportFormat.EXCEL ? "excel" : job.getFormat().extension(),
                        parseDate(filters.from()),
                        parseDate(filters.to())
                ).content();
            } else {
                content = fileGenerator.generate(reportDataService.loadAll(job.getType(), filters), job.getFormat());
            }

            objectPath = "admin-exports/" + job.getId() + "/" + filename;
            minioService.putExport(objectPath, content, job.getFormat().contentType());

            Instant completedAt = Instant.now();
            job.setStatus(AdminExportJobStatus.READY);
            job.setFilename(filename);
            job.setObjectPath(objectPath);
            job.setCompletedAt(completedAt);
            job.setExpiresAt(completedAt.plusSeconds(EXPORT_TTL_SECONDS));
            jobRepository.save(job);

            String downloadUrl = minioService.getExportPresignedUrl(objectPath, filename);
            eventPublisher.publishEvent(new ExportReadyEvent(admin.getId(), admin.getEmail(), filename, downloadUrl));
        } catch (Exception exception) {
            log.error("Echec de la génération de l'export admin [jobId={}]", jobId, exception);
            if (job != null) {
                if (objectPath != null) {
                    try {
                        minioService.deleteExport(objectPath);
                    } catch (RuntimeException cleanupException) {
                        log.error("Echec du nettoyage de l'export incomplet [jobId={}]", jobId, cleanupException);
                    }
                }
                job.setStatus(AdminExportJobStatus.FAILED);
                job.setErrorMessage(safeMessage(exception));
                job.setCompletedAt(Instant.now());
                try {
                    jobRepository.save(job);
                } catch (RuntimeException persistenceException) {
                    log.error("Impossible d'enregistrer l'echec de l'export [jobId={}]", jobId, persistenceException);
                }
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
        return CompletableFuture.completedFuture(null);
    }

    private void installAdminSecurityContext(User admin) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }

    private LocalDate parseDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage() == null ? "Erreur inconnue pendant la generation" : exception.getMessage();
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }
}
