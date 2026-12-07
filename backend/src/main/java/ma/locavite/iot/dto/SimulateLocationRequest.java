package ma.locavite.iot.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SimulateLocationRequest(@NotNull @Positive Long vehicleId) {
}
