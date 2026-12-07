package ma.locavite.iot.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record GeofenceRequest(
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") @Digits(integer = 2, fraction = 7) BigDecimal centerLatitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") @Digits(integer = 3, fraction = 7) BigDecimal centerLongitude,
        @NotNull @Min(50) @Max(100000) Integer radiusMeters) {
}
