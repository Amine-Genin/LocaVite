package ma.locavite.vehicle.dto;

import ma.locavite.vehicle.domain.MaintenanceStatus;
import ma.locavite.vehicle.domain.MaintenanceType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record MaintenanceResponse(
        Long id, Long vehicleId, MaintenanceType type, LocalDate dateDebut, LocalDate dateFin,
        Integer kilometrage, BigDecimal cout, String garage, String description,
        MaintenanceStatus statut, List<String> documents, Integer intervalKm, Integer intervalMois,
        LocalDate echeance, Instant createdAt, Instant updatedAt
) {}
