package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.math.BigDecimal;

public record CategoryRevenueItem(
    Long categoryId,
    String categoryName,
    BigDecimal revenue,
    long reservationCount
) implements Serializable {
}
