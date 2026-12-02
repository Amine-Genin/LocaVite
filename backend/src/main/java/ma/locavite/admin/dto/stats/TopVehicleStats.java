package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;

public record TopVehicleStats(
    Long vehicleId,
    String brand,
    String modele,
    Integer annee,
    String categoryName,
    String ville,
    long reservationCount,
    BigDecimal totalRevenue
) implements Serializable {
}
