package ma.locavite.sale.dto;

import java.math.BigDecimal;
import java.util.Map;

public record PriceEstimateResponse(
        BigDecimal estimatedPrice,
        BigDecimal minimumPrice,
        BigDecimal maximumPrice,
        int comparableListings,
        Double confidence,
        Map<String, Double> featureImportance,
        String source
) {
    public PriceEstimateResponse(
            BigDecimal estimatedPrice,
            BigDecimal minimumPrice,
            BigDecimal maximumPrice,
            int comparableListings) {
        this(estimatedPrice, minimumPrice, maximumPrice, comparableListings, null, Map.of(), "HEURISTIC");
    }
}
