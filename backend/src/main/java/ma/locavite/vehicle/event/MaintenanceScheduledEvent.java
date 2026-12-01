package ma.locavite.vehicle.event;

import java.time.LocalDate;

public record MaintenanceScheduledEvent(
        Long maintenanceId, Long vehicleId, LocalDate dateDebut, LocalDate dateFin
) {}
