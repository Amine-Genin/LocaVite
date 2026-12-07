package ma.locavite.iot.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public record RecordLocationRequest(
        @NotNull @Positive Long vehicleId,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") @Digits(integer = 2, fraction = 7) BigDecimal latitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") @Digits(integer = 3, fraction = 7) BigDecimal longitude,
        @NotNull @DecimalMin("0.0") @DecimalMax("500.0") @Digits(integer = 3, fraction = 2) BigDecimal speedKmh,
        @NotNull Instant capturedAt) {
}
