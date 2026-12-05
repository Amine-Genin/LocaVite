package ma.locavite.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.audit.domain.AuditLog;
import ma.locavite.audit.repository.AuditLogRepository;
import ma.locavite.audit.service.AuditLogFilters;
import ma.locavite.audit.service.AuditLogService;
import ma.locavite.document.domain.Document;
import ma.locavite.document.repository.DocumentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminAuditLogServiceTest {
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final DocumentRepository documentRepository = mock(DocumentRepository.class);
    private final AuditLogService auditLogService = mock(AuditLogService.class);
    private final AdminAuditLogService service = new AdminAuditLogService(
            repository, documentRepository, auditLogService, new ObjectMapper());

    @Test
    void exportsFilteredRecordsAsFormulaSafeCsvAndAuditsTheExport() {
        AuditLog log = auditLog(1L, 7L, "=HYPERLINK(\"https://example.invalid\")", "USER", "7");
        log.setIp("198.51.100.24");
        log.setUserAgent("agent");
        log.setDetails("{\"reason\":\"test\"}");
        log.setOldValue("{\"role\":\"CLIENT\"}");
        log.setNewValue("{\"role\":\"ADMIN\"}");
        when(repository.findFiltered(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(log), PageRequest.of(0, 1000), 1));

        byte[] content = service.exportCsv(new AuditLogFilters(null, null, null, null, null, null), 9L);
        String csv = new String(content, java.nio.charset.StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF\"id\",\"userId\",\"action\"");
        assertThat(csv).contains("\"'=HYPERLINK(\"\"https://example.invalid\"\")\"");
        assertThat(csv).contains("\"{\"\"role\"\":\"\"CLIENT\"\"}\"");
        verify(auditLogService).recordFromCurrentRequest(
                eq(9L), eq("AUDIT_LOG_EXPORT"), eq("AuditLog"), isNull(),
                isNull(), argThat(value -> value.toString().contains("rowCount")),
                argThat(value -> value.toString().contains("filters")));
    }

    @Test
    void anonymizesActorSubjectAndDocumentAuditRecords() {
        AuditLog actorRecord = auditLog(1L, 42L, "USER_ROLE_CHANGE", "USER", "81");
        AuditLog subjectRecord = auditLog(2L, 9L, "USER_DELETE", "USER", "42");
        AuditLog documentRecord = auditLog(3L, 9L, "DOCUMENT_VERIFY", "DOCUMENT", "70");
        Document document = mock(Document.class);
        when(document.getId()).thenReturn(70L);
        when(repository.findUserRelatedLogs(42L, "42")).thenReturn(List.of(actorRecord, subjectRecord));
        when(documentRepository.findByUserIdOrderByUploadedAtDesc(42L)).thenReturn(List.of(document));
        when(repository.findByEntityAndEntityIdInOrderByTimestampDesc("DOCUMENT", List.of("70")))
                .thenReturn(List.of(documentRecord));

        int anonymizedRecords = service.anonymizeUser(42L, 9L);

        assertThat(anonymizedRecords).isEqualTo(3);
        assertThat(actorRecord.getUserId()).isNull();
        assertThat(actorRecord.getIp()).isNull();
        assertThat(actorRecord.getUserAgent()).isNull();
        assertThat(actorRecord.getDetails()).isEqualTo("{\"anonymized\":true}");
        assertThat(subjectRecord.getEntityId()).isNull();
        assertThat(subjectRecord.getOldValue()).isNull();
        assertThat(documentRecord.getDetails()).isEqualTo("{\"anonymized\":true}");
        verify(repository).saveAll(argThat(records -> records.spliterator().getExactSizeIfKnown() == 3));
        verify(auditLogService).recordFromCurrentRequest(
                eq(9L), eq("AUDIT_LOG_ANONYMIZATION"), eq("AuditLog"), isNull(),
                isNull(), argThat(value -> value.toString().contains("recordsAnonymized")),
                argThat(value -> value.toString().contains("GDPR")));
    }

    private AuditLog auditLog(Long id, Long userId, String action, String entity, String entityId) {
        AuditLog log = new AuditLog();
        org.springframework.test.util.ReflectionTestUtils.setField(log, "id", id);
        log.setUserId(userId);
        log.setAction(action);
        log.setEntity(entity);
        log.setEntityId(entityId);
        log.setIp("192.0.2.1");
        log.setUserAgent("test");
        log.setTimestamp(Instant.parse("2025-01-01T00:00:00Z"));
        log.setDetails("{\"private\":\"value\"}");
        log.setOldValue("{\"before\":true}");
        log.setNewValue("{\"after\":true}");
        return log;
    }
}
