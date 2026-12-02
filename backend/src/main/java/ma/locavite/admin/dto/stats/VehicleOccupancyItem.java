package ma.locavite.admin.dto.stats;

import java.io.Serializable;

public record VehicleOccupancyItem(
    Long vehicleId,
    String label,
    String categoryName,
    long occupiedDays,
    long totalDays,
    double occupancyRate
) implements Serializable {
}
