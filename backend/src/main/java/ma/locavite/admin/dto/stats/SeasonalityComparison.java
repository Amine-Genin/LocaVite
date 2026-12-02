package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;

public record SeasonalityComparison(
    BigDecimal currentValue,
    BigDecimal previousYearValue,
    BigDecimal changeAmount,
    double changePercentage
) implements Serializable {
}
