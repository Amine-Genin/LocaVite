package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RevenueStatsResponse(
    LocalDate from,
    LocalDate to,
    String groupBy,
    BigDecimal totalRevenue,
    long transactionCount,
    List<RevenuePeriodPoint> timeline,
    List<VehicleRevenueItem> byVehicle,
    List<CategoryRevenueItem> byCategory,
    SeasonalityComparison seasonality
) implements Serializable {
}
