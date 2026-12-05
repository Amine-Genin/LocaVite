package ma.locavite.admin.export;

import ma.locavite.document.service.MinioService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminExportCleanupSchedulerTest {

    @Test
    void removesExpiredObjectAndMarksTheJobExpired() {
        AdminExportJobRepository jobRepository = mock(AdminExportJobRepository.class);
        MinioService minioService = mock(MinioService.class);
        AdminExportCleanupScheduler scheduler = new AdminExportCleanupScheduler(jobRepository, minioService);
        AdminExportJob job = new AdminExportJob(3L, AdminExportType.FLEET, AdminExportFormat.CSV, "{}");
        ReflectionTestUtils.setField(job, "id", 12L);
        job.setStatus(AdminExportJobStatus.READY);
        job.setObjectPath("admin-exports/12/fleet_2026-05-12.csv");
        job.setExpiresAt(Instant.now().minusSeconds(1));
        when(jobRepository.findByStatusAndExpiresAtBefore(
                org.mockito.ArgumentMatchers.eq(AdminExportJobStatus.READY),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenReturn(List.of(job));

        scheduler.deleteExpiredExports();

        verify(minioService).deleteExport("admin-exports/12/fleet_2026-05-12.csv");
        verify(jobRepository).save(job);
        org.assertj.core.api.Assertions.assertThat(job.getStatus()).isEqualTo(AdminExportJobStatus.EXPIRED);
        org.assertj.core.api.Assertions.assertThat(job.getObjectPath()).isNull();
    }
}
