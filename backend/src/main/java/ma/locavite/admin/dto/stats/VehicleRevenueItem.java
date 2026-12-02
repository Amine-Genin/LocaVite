package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;

public record VehicleRevenueItem(
    Long vehicleId,
    String label,
    String categoryName,
    BigDecimal revenue,
    long reservationCount
) implements Serializable {
}
