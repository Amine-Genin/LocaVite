package ma.locavite.admin.export;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.admin.service.StatisticsExportService;
import ma.locavite.auth.domain.User;
import ma.locavite.document.service.MinioService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

@Service
public class AdminExportService {

    public static final int ASYNC_THRESHOLD = 1000;
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AdminReportDataService reportDataService;
    private final AdminExportFileGenerator fileGenerator;
    private final StatisticsExportService statisticsExportService;
    private final AdminExportJobRepository jobRepository;
    private final AdminExportWorker exportWorker;
    private final MinioService minioService;
    private final ObjectMapper objectMapper;

    public AdminExportService(
            AdminReportDataService reportDataService,
            AdminExportFileGenerator fileGenerator,
            StatisticsExportService statisticsExportService,
            AdminExportJobRepository jobRepository,
            AdminExportWorker exportWorker,
            MinioService minioService,
            ObjectMapper objectMapper) {
        this.reportDataService = reportDataService;
        this.fileGenerator = fileGenerator;
        this.statisticsExportService = statisticsExportService;
        this.jobRepository = jobRepository;
        this.exportWorker = exportWorker;
        this.minioService = minioService;
        this.objectMapper = objectMapper;
    }

    public AdminExportRequestResult requestExport(
            String typeValue,
            String formatValue,
            AdminExportFilters filters,
            User admin) {
        AdminExportType type = AdminExportType.fromPath(typeValue);
        AdminExportFormat format = AdminExportFormat.fromQuery(formatValue);
        AdminExportFilters resolvedFilters = filters == null ? AdminExportFilters.empty() : filters;
        LocalDate statisticsFrom = null;
        LocalDate statisticsTo = null;
        if (type == AdminExportType.STATISTICS) {
            statisticsFrom = parseDate(resolvedFilters.from(), "from");
            statisticsTo = parseDate(resolvedFilters.to(), "to");
            if (statisticsFrom != null && statisticsTo != null && statisticsFrom.isAfter(statisticsTo)) {
                throw new IllegalArgumentException("La date de début doit être antérieure ou égale à la date de fin.");
            }
        }

        if (reportDataService.countRows(type, resolvedFilters) > ASYNC_THRESHOLD) {
            AdminExportJob job = new AdminExportJob(
                    admin.getId(), type, format, serializeFilters(resolvedFilters));
            AdminExportJob saved = jobRepository.save(job);
            try {
                exportWorker.processExport(saved.getId());
            } catch (TaskRejectedException exception) {
                saved.setStatus(AdminExportJobStatus.FAILED);
                saved.setErrorMessage("La file d'exports est saturée; veuillez réessayer plus tard.");
                saved.setCompletedAt(Instant.now());
                jobRepository.save(saved);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, saved.getErrorMessage(), exception);
            }
            return AdminExportRequestResult.queued(toResponse(saved, null));
        }

        byte[] content;
        if (type == AdminExportType.STATISTICS) {
            content = statisticsExportService.exportReport(
                    format == AdminExportFormat.EXCEL ? "excel" : format.extension(),
                    statisticsFrom,
                    statisticsTo
            ).content();
        } else {
            content = fileGenerator.generate(reportDataService.loadAll(type, resolvedFilters), format);
        }
        return AdminExportRequestResult.immediate(content, filename(type, format), format.contentType());
    }

    public AdminExportJobResponse getJob(Long id, User admin) {
        AdminExportJob job = jobRepository.findByIdAndAdminId(id, admin.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Export introuvable"));
        String downloadUrl = null;
        if (job.getStatus() == AdminExportJobStatus.READY) {
            if (job.getExpiresAt() == null || job.getExpiresAt().isBefore(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.GONE, "Le lien de cet export a expiré");
            }
            downloadUrl = minioService.getExportPresignedUrl(job.getObjectPath(), job.getFilename());
        }
        return toResponse(job, downloadUrl);
    }

    static String filename(AdminExportType type, AdminExportFormat format) {
        return type.slug() + "_" + FILE_DATE.format(LocalDate.now()) + "." + format.extension();
    }

    private LocalDate parseDate(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Format de date invalide pour " + name + " (AAAA-MM-JJ)");
        }
    }

    private String serializeFilters(AdminExportFilters filters) {
        try {
            return objectMapper.writeValueAsString(filters);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Impossible de mémoriser les filtres de l'export", exception);
        }
    }

    private AdminExportJobResponse toResponse(AdminExportJob job, String downloadUrl) {
        return new AdminExportJobResponse(
                job.getId(),
                job.getType().slug(),
                job.getFormat().name().toLowerCase(),
                job.getStatus().name(),
                job.getFilename(),
                "/api/admin/export/jobs/" + job.getId(),
                downloadUrl,
                job.getErrorMessage(),
                job.getCreatedAt(),
                job.getCompletedAt(),
                job.getExpiresAt()
        );
    }
}
