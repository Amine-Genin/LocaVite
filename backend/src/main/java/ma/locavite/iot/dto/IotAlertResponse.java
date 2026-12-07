package ma.locavite.iot.dto;

import ma.locavite.iot.domain.IotAlertType;
import java.time.Instant;

public record IotAlertResponse(Long id, Long vehicleId, IotAlertType type, String message, Instant detectedAt) {
}
