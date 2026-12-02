package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

public record OccupancyStatsResponse(
    LocalDate from,
    LocalDate to,
    long periodDays,
    int vehicleCount,
    double globalOccupancyRate,
    List<VehicleOccupancyItem> byVehicle,
    SeasonalityComparison seasonality
) implements Serializable {
}
