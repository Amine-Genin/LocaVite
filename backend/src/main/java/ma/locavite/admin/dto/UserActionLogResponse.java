package ma.locavite.admin.dto;

import java.time.LocalDateTime;

public record UserActionLogResponse(
        Long id,
        Long userId,
        String action,
        Long adminId,
        String details,
        LocalDateTime timestamp
) {
}
