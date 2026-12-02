package ma.locavite.admin.dto.stats;

import java.io.Serializable;
import java.util.List;

public record CustomerStatsResponse(
    int limit,
    long totalCustomers,
    long activeCustomers,
    long newCustomersLast30Days,
    List<TopCustomerStats> topCustomers
) implements Serializable {
}
