package ma.locavite.admin.dto;

import java.time.Instant;

public record AuditLogResponse(
        Long id,
        Long userId,
        String action,
        String entity,
        String entityId,
        String ip,
        String userAgent,
        Instant timestamp,
        String details
) {}
