package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;

public record RevenuePeriodPoint(
    String period,
    BigDecimal revenue,
    long paymentCount
) implements Serializable {
}
