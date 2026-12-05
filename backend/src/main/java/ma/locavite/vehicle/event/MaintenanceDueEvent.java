package ma.locavite.vehicle.event;

import ma.locavite.vehicle.domain.MaintenanceType;

import java.time.LocalDate;

public record MaintenanceDueEvent(
        Long maintenanceId,
        Long vehicleId,
        String matricule,
        MaintenanceType type,
        LocalDate dueDate,
        long daysRemaining
) {
}
