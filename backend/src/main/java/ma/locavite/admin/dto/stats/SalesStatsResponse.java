package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesStatsResponse(
    LocalDate from,
    LocalDate to,
    long totalListings,
    long activeListings,
    long soldCount,
    BigDecimal totalSalesRevenue,
    BigDecimal averageSaleAmount,
    double averageTimeToSellDays,
    SeasonalityComparison seasonality
) implements Serializable {
}
