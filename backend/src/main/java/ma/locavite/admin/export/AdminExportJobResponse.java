package ma.locavite.admin.export;

import java.time.Instant;

public record AdminExportJobResponse(
        Long id,
        String type,
        String format,
        String status,
        String filename,
        String statusUrl,
        String downloadUrl,
        String errorMessage,
        Instant createdAt,
        Instant completedAt,
        Instant expiresAt
) {
}
