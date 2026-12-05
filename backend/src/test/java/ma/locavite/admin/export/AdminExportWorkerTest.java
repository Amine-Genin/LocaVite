package ma.locavite.admin.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.admin.service.StatisticsExportService;
import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.document.service.MinioService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminExportWorkerTest {

    @Test
    void storesTheReportAndPublishesItsReadyEvent() {
        AdminExportJobRepository jobRepository = mock(AdminExportJobRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        AdminReportDataService reportDataService = mock(AdminReportDataService.class);
        AdminExportFileGenerator fileGenerator = mock(AdminExportFileGenerator.class);
        StatisticsExportService statisticsExportService = mock(StatisticsExportService.class);
        MinioService minioService = mock(MinioService.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        AdminExportJob job = new AdminExportJob(7L, AdminExportType.FLEET, AdminExportFormat.CSV, "{}");
        ReflectionTestUtils.setField(job, "id", 42L);
        User admin = new User();
        admin.setId(7L);
        admin.setEmail("admin@locavite.ma");
        admin.setActive(true);
        admin.setDeleted(false);
        admin.setRoles(Set.of(new Role(1L, "ADMIN")));
        AdminExportData report = new AdminExportData(List.of("id"), List.of(List.of("1")));
        byte[] content = "id\r\n1\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String path = "admin-exports/42/fleet_" + java.time.LocalDate.now() + ".csv";

        when(jobRepository.findById(42L)).thenReturn(Optional.of(job));
        when(userRepository.findById(7L)).thenReturn(Optional.of(admin));
        when(reportDataService.loadAll(AdminExportType.FLEET, AdminExportFilters.empty())).thenReturn(report);
        when(fileGenerator.generate(report, AdminExportFormat.CSV)).thenReturn(content);
        when(minioService.getExportPresignedUrl(any(), any())).thenReturn("https://minio/ready");

        AdminExportWorker worker = new AdminExportWorker(
                jobRepository, userRepository, reportDataService, fileGenerator,
                statisticsExportService, minioService, eventPublisher, new ObjectMapper());
        worker.processExport(42L).join();

        assertThat(job.getStatus()).isEqualTo(AdminExportJobStatus.READY);
        assertThat(job.getObjectPath()).isEqualTo(path);
        assertThat(job.getExpiresAt()).isAfter(Instant.now().plusSeconds(23 * 60 * 60));
        verify(minioService).putExport(eq(path), eq(content), eq(AdminExportFormat.CSV.contentType()));
        verify(eventPublisher).publishEvent(new ExportReadyEvent(
                7L, "admin@locavite.ma", job.getFilename(), "https://minio/ready"));
        verify(jobRepository, times(2)).save(job);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
