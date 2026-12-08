package ma.locavite.recommendation.dto;

import java.math.BigDecimal;

public record VehicleSearchInteractionRequest(
        Long categoryId,
        Long brandId,
        String category,
        String brand,
        String city,
        BigDecimal priceMin,
        BigDecimal priceMax
) {}
