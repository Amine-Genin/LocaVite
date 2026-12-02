package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Map;

public record ReservationStatsResponse(
    LocalDate from,
    LocalDate to,
    long totalCount,
    long cancelledCount,
    double cancellationRate,
    double averageDurationDays,
    Map<String, Long> byStatus,
    SeasonalityComparison seasonality
) implements Serializable {
}
