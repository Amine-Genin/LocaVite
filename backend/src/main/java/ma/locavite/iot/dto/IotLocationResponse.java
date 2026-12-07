package ma.locavite.iot.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record IotLocationResponse(
        Long vehicleId,
        String vehicleLabel,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal speedKmh,
        Instant capturedAt,
        List<IotAlertResponse> alerts) {
}
