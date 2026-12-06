package ma.locavite.sale.dto;

import java.math.BigDecimal;
import java.util.Map;

public record MlEstimateResponse(
        BigDecimal prixEstime,
        BigDecimal fourchetteMin,
        BigDecimal fourchetteMax,
        Double confiance,
        Map<String, Double> featureImportance,
        String modelName
) {
}
