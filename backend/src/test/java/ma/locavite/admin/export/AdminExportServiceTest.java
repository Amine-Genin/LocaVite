package ma.locavite.admin.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.admin.service.StatisticsExportService;
import ma.locavite.auth.domain.User;
import ma.locavite.document.service.MinioService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class AdminExportServiceTest {

    @Test
    void queuesExportsAboveTheThousandRowThreshold() throws Exception {
        AdminReportDataService dataService = mock(AdminReportDataService.class);
        AdminExportFileGenerator fileGenerator = mock(AdminExportFileGenerator.class);
        StatisticsExportService statisticsExportService = mock(StatisticsExportService.class);
        AdminExportJobRepository jobRepository = mock(AdminExportJobRepository.class);
        AdminExportWorker worker = mock(AdminExportWorker.class);
        MinioService minioService = mock(MinioService.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        AdminExportService service = new AdminExportService(
                dataService, fileGenerator, statisticsExportService, jobRepository, worker, minioService, objectMapper);
        AdminExportFilters filters = AdminExportFilters.empty();
        User admin = new User();
        admin.setId(7L);

        when(dataService.countRows(AdminExportType.FLEET, filters)).thenReturn(1001L);
        when(objectMapper.writeValueAsString(filters)).thenReturn("{}");
        when(jobRepository.save(any(AdminExportJob.class))).thenAnswer(invocation -> {
            AdminExportJob job = invocation.getArgument(0);
            ReflectionTestUtils.setField(job, "id", 42L);
            return job;
        });

        AdminExportRequestResult result = service.requestExport("fleet", "csv", filters, admin);

        assertThat(result.asynchronous()).isTrue();
        assertThat(result.job().id()).isEqualTo(42L);
        assertThat(result.job().status()).isEqualTo("PENDING");
        assertThat(result.job().statusUrl()).isEqualTo("/api/admin/export/jobs/42");
        verify(worker).processExport(42L);
        verify(fileGenerator, never()).generate(any(), any());
    }

    @Test
    void generatesExportsSynchronouslyAtTheThousandRowThreshold() throws Exception {
        AdminReportDataService dataService = mock(AdminReportDataService.class);
        AdminExportFileGenerator fileGenerator = mock(AdminExportFileGenerator.class);
        StatisticsExportService statisticsExportService = mock(StatisticsExportService.class);
        AdminExportJobRepository jobRepository = mock(AdminExportJobRepository.class);
        AdminExportWorker worker = mock(AdminExportWorker.class);
        MinioService minioService = mock(MinioService.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        AdminExportService service = new AdminExportService(
                dataService, fileGenerator, statisticsExportService, jobRepository, worker, minioService, objectMapper);
        AdminExportFilters filters = AdminExportFilters.empty();
        User admin = new User();
        admin.setId(7L);
        AdminExportData report = new AdminExportData(
                java.util.List.of("id"), java.util.List.of(java.util.List.of("1")));

        when(dataService.countRows(AdminExportType.FLEET, filters)).thenReturn(1000L);
        when(dataService.loadAll(AdminExportType.FLEET, filters)).thenReturn(report);
        when(fileGenerator.generate(report, AdminExportFormat.CSV)).thenReturn(new byte[] {1, 2, 3});

        AdminExportRequestResult result = service.requestExport("fleet", "csv", filters, admin);

        assertThat(result.asynchronous()).isFalse();
        assertThat(result.filename()).matches("fleet_\\d{4}-\\d{2}-\\d{2}\\.csv");
        assertThat(result.content()).containsExactly(1, 2, 3);
        verify(fileGenerator).generate(report, AdminExportFormat.CSV);
        verifyNoInteractions(worker, jobRepository);
    }
}
