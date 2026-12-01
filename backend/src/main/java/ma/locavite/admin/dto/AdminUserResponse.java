package ma.locavite.admin.dto;

import ma.locavite.document.dto.DocumentResponse;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public record AdminUserResponse(
        Long id,
        String nom,
        String prenom,
        String email,
        String telephone,
        Set<String> roles,
        Boolean active,
        Boolean deleted,
        LocalDateTime createdAt,
        LocalDateTime deletedAt,
        List<DocumentResponse> documents,
        String documentStatusSummary
) {}
