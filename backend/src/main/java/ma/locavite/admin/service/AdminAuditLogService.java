package ma.locavite.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import ma.locavite.admin.dto.AdminAuditLogResponse;
import ma.locavite.audit.domain.AuditLog;
import ma.locavite.audit.repository.AuditLogRepository;
import ma.locavite.audit.service.AuditLogFilters;
import ma.locavite.audit.service.AuditLogService;
import ma.locavite.document.domain.Document;
import ma.locavite.document.repository.DocumentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class AdminAuditLogService {
    private static final int EXPORT_PAGE_SIZE = 1000;
    private static final String ANONYMIZED_DETAILS = "{\"anonymized\":true}";

    private final AuditLogRepository auditLogRepository;
    private final DocumentRepository documentRepository;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public AdminAuditLogService(
            AuditLogRepository auditLogRepository,
            DocumentRepository documentRepository,
            AuditLogService auditLogService,
            ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.documentRepository = documentRepository;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<AdminAuditLogResponse> findLogs(AuditLogFilters filters, Pageable pageable) {
        return filteredPage(filters, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(AuditLogFilters filters, Long actorId) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int rowCount = 0;
        try (OutputStreamWriter writer = new OutputStreamWriter(output, StandardCharsets.UTF_8)) {
            writer.write('\uFEFF');
            writeCsvRow(writer, List.of(
                    "id", "userId", "action", "entity", "entityId",
                    "ancienneValeur", "nouvelleValeur", "ip", "userAgent", "timestamp", "details"
            ));

            int page = 0;
            Page<AuditLog> results;
            do {
                results = filteredPage(filters, PageRequest.of(
                        page++, EXPORT_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "timestamp")));
                for (AuditLog log : results.getContent()) {
                    writeCsvRow(writer, List.of(
                            value(log.getId()),
                            value(log.getUserId()),
                            value(log.getAction()),
                            value(log.getEntity()),
                            value(log.getEntityId()),
                            value(log.getOldValue()),
                            value(log.getNewValue()),
                            value(log.getIp()),
                            value(log.getUserAgent()),
                            value(log.getTimestamp()),
                            value(log.getDetails())
                    ));
                    rowCount++;
                }
            } while (results.hasNext());
        } catch (IOException exception) {
            throw new IllegalStateException("Impossible de générer l'export CSV des journaux d'audit", exception);
        }

        auditLogService.recordFromCurrentRequest(
                actorId,
                "AUDIT_LOG_EXPORT",
                "AuditLog",
                null,
                null,
                Map.of("format", "CSV", "rowCount", rowCount),
                Map.of("filters", filters)
        );
        return output.toByteArray();
    }

    @Transactional
    public int anonymizeUser(Long userId, Long actorId) {
        Map<Long, AuditLog> relatedLogs = new LinkedHashMap<>();
        auditLogRepository.findUserRelatedLogs(userId, String.valueOf(userId))
                .forEach(log -> relatedLogs.put(log.getId(), log));

        List<Document> documents = documentRepository.findByUserIdOrderByUploadedAtDesc(userId);
        List<String> documentIds = documents.stream().map(document -> String.valueOf(document.getId())).toList();
        if (!documentIds.isEmpty()) {
            auditLogRepository.findByEntityAndEntityIdInOrderByTimestampDesc("DOCUMENT", documentIds)
                    .forEach(log -> relatedLogs.put(log.getId(), log));
        }

        int anonymizedCount = 0;
        for (AuditLog log : relatedLogs.values()) {
            boolean userWasActor = Objects.equals(log.getUserId(), userId);
            boolean userWasSubject = "USER".equalsIgnoreCase(log.getEntity())
                    && String.valueOf(userId).equals(log.getEntityId());
            boolean userDocument = "DOCUMENT".equalsIgnoreCase(log.getEntity())
                    && documentIds.contains(log.getEntityId());

            if (userWasActor) {
                log.setUserId(null);
                log.setIp(null);
                log.setUserAgent(null);
            }
            if (userWasActor || userWasSubject || userDocument) {
                log.setDetails(ANONYMIZED_DETAILS);
                log.setOldValue(null);
                log.setNewValue(null);
            }
            if (userWasSubject) {
                log.setEntityId(null);
            }
            anonymizedCount++;
        }
        auditLogRepository.saveAll(relatedLogs.values());

        auditLogService.recordFromCurrentRequest(
                actorId,
                "AUDIT_LOG_ANONYMIZATION",
                "AuditLog",
                null,
                null,
                Map.of("recordsAnonymized", anonymizedCount),
                Map.of("requestType", "GDPR")
        );
        return anonymizedCount;
    }

    private Page<AuditLog> filteredPage(AuditLogFilters filters, Pageable pageable) {
        return auditLogRepository.findFiltered(
                filters.userId(),
                filters.action(),
                filters.entity(),
                filters.entityId(),
                filters.from(),
                filters.to(),
                pageable);
    }

    private AdminAuditLogResponse toResponse(AuditLog log) {
        return new AdminAuditLogResponse(
                log.getId(),
                log.getUserId(),
                log.getAction(),
                log.getEntity(),
                log.getEntityId(),
                parseJson(log.getOldValue()),
                parseJson(log.getNewValue()),
                log.getIp(),
                log.getUserAgent(),
                log.getTimestamp(),
                log.getDetails()
        );
    }

    private JsonNode parseJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (IOException exception) {
            return TextNode.valueOf(value);
        }
    }

    private void writeCsvRow(OutputStreamWriter writer, List<String> columns) throws IOException {
        for (int index = 0; index < columns.size(); index++) {
            if (index > 0) {
                writer.write(',');
            }
            String cell = protectFormula(columns.get(index));
            writer.write('"');
            writer.write(cell.replace("\"", "\"\""));
            writer.write('"');
        }
        writer.write("\r\n");
    }

    private String protectFormula(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String firstMeaningfulCharacter = value.stripLeading();
        if (!firstMeaningfulCharacter.isEmpty()
                && "=+-@\t\r".indexOf(firstMeaningfulCharacter.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
