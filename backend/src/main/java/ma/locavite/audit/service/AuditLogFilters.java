package ma.locavite.audit.service;

import java.time.Instant;

public record AuditLogFilters(
        Long userId,
        String action,
        String entity,
        String entityId,
        Instant from,
        Instant to
) {
    public AuditLogFilters {
        action = normalize(action);
        entity = normalize(entity);
        entityId = normalize(entityId);
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
