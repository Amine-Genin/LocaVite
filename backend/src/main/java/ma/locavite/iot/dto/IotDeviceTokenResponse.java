package ma.locavite.iot.dto;

import java.time.Instant;

public record IotDeviceTokenResponse(Long vehicleId, String deviceToken, Instant createdAt) {
}
