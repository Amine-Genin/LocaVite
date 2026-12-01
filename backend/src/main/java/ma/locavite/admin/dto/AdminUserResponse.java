package ma.locavite.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

public record AdminUserResponse(
        Long id,
        String nom,
        String prenom,
        String email,
        String telephone,
        String preferenceNotification,
        Boolean notificationOptIn,
        Set<String> roles,
        LocalDateTime createdAt,
        boolean actif,
        LocalDateTime deletedAt,
        LocalDateTime lastLoginAt,
        long reservationCount,
        BigDecimal totalSpent,
        boolean documentsVerified
) {
}
