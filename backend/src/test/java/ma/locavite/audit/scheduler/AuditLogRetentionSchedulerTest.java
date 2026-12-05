package ma.locavite.audit.scheduler;

import ma.locavite.audit.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AuditLogRetentionSchedulerTest {
    @Test
    void deletesOnlyRecordsOlderThanOneYear() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        AuditLogRetentionScheduler scheduler = new AuditLogRetentionScheduler(repository);

        scheduler.deleteExpiredLogs();

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(repository).deleteByTimestampBefore(cutoff.capture());
        assertThat(cutoff.getValue())
                .isAfter(Instant.now().minus(366, ChronoUnit.DAYS))
                .isBefore(Instant.now().minus(364, ChronoUnit.DAYS));
    }
}
