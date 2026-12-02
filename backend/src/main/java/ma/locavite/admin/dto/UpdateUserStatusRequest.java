package ma.locavite.admin.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(
        @NotNull(message = "Le statut actif est obligatoire")
        Boolean active
) {}
