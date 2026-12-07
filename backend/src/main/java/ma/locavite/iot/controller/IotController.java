package ma.locavite.iot.controller;

import jakarta.validation.Valid;
import ma.locavite.iot.domain.IotGeofence;
import ma.locavite.iot.dto.*;
import ma.locavite.iot.service.IotService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.List;

@RestController
public class IotController {
    private final IotService iotService;

    public IotController(IotService iotService) {
        this.iotService = iotService;
    }

    @PostMapping("/api/iot/location")
    public IotLocationResponse recordLocation(
            @RequestHeader(value = "X-Device-Token", required = false) String deviceToken,
            @Valid @RequestBody RecordLocationRequest request) {
        return iotService.recordLocation(deviceToken, request);
    }

    @PostMapping("/api/iot/simulate")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public IotLocationResponse simulate(@Valid @RequestBody SimulateLocationRequest request) {
        return iotService.simulateLocation(request.vehicleId());
    }

    @GetMapping("/api/admin/fleet/{vehicleId}/location")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public IotLocationResponse getLatest(@PathVariable Long vehicleId) {
        return iotService.getLatestLocation(vehicleId);
    }

    @GetMapping("/api/admin/fleet/{vehicleId}/track")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public List<IotLocationResponse> getTrack(
            @PathVariable Long vehicleId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1000") int limit) {
        return iotService.getTrack(vehicleId, from, to == null ? Instant.now() : to, limit);
    }

    @GetMapping("/api/admin/fleet/map")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public List<IotLocationResponse> getFleetMap() {
        return iotService.getFleetMap();
    }

    @GetMapping("/api/admin/fleet/{vehicleId}/alerts")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public List<IotAlertResponse> getAlerts(@PathVariable Long vehicleId) {
        return iotService.getActiveAlerts(vehicleId);
    }

    @PostMapping("/api/admin/fleet/{vehicleId}/device")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public IotDeviceTokenResponse provisionDevice(@PathVariable Long vehicleId) {
        return iotService.provisionDevice(vehicleId);
    }

    @PutMapping("/api/admin/fleet/{vehicleId}/geofence")
    @PreAuthorize("hasAnyRole('AGENCE', 'ADMIN')")
    public IotGeofence saveGeofence(@PathVariable Long vehicleId, @Valid @RequestBody GeofenceRequest request) {
        return iotService.saveGeofence(vehicleId, request);
    }
}
