package ma.locavite.vehicle.dto;

import jakarta.validation.constraints.*;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import ma.locavite.vehicle.domain.MaintenanceType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MaintenanceRequest(
        @NotNull Long vehicleId,
        @NotNull MaintenanceType type,
        @NotNull LocalDate dateDebut,
        LocalDate dateFin,
        @NotNull @PositiveOrZero Integer kilometrage,
        @PositiveOrZero BigDecimal cout,
        @Size(max = 255) String garage,
        @Size(max = 5000) String description,
        MaintenanceStatus statut,
        List<String> documents,
        @Positive Integer intervalKm,
        @Positive Integer intervalMois,
        LocalDate echeance
) {}
