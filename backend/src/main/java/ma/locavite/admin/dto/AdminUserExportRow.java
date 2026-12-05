package ma.locavite.admin.dto;

import java.time.LocalDateTime;
import java.util.Set;

public record AdminUserExportRow(
        Long id,
        String nom,
        String prenom,
        String email,
        String telephone,
        Set<String> roles,
        Boolean active,
        Boolean deleted,
        LocalDateTime createdAt,
        String documentStatus
) {
}
