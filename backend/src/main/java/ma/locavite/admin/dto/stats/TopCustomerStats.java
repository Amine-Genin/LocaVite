package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;

public record TopCustomerStats(
    Long userId,
    String fullName,
    String email,
    long reservationCount,
    BigDecimal totalSpent
) implements Serializable {
}
