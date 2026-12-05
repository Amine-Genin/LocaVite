package ma.locavite.admin.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

public record AdminAuditLogResponse(
        Long id,
        Long userId,
        String action,
        String entity,
        String entityId,
        JsonNode oldValue,
        JsonNode newValue,
        String ip,
        String userAgent,
        Instant timestamp,
        String details
) {
}
