package ma.locavite.iot.service;

import ma.locavite.iot.domain.*;
import ma.locavite.iot.dto.*;
import ma.locavite.iot.repository.*;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.service.CurrentUserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true)
public class IotService {
    private static final Duration MAX_FUTURE_TIMESTAMP = Duration.ofMinutes(5);
    private static final Duration STATIONARY_DURATION = Duration.ofMinutes(30);
    private static final double STATIONARY_RADIUS_METERS = 25d;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final IotDeviceRepository devices;
    private final VehicleLocationRepository locations;
    private final IotGeofenceRepository geofences;
    private final IotAlertRepository alerts;
    private final VehicleRepository vehicles;
    private final CurrentUserService currentUser;
    private final double speedLimitKmh;

    public IotService(IotDeviceRepository devices, VehicleLocationRepository locations,
                      IotGeofenceRepository geofences, IotAlertRepository alerts,
                      VehicleRepository vehicles, CurrentUserService currentUser,
                      @Value("${locavite.iot.speed-limit-kmh:120}") double speedLimitKmh) {
        this.devices = devices;
        this.locations = locations;
        this.geofences = geofences;
        this.alerts = alerts;
        this.vehicles = vehicles;
        this.currentUser = currentUser;
        this.speedLimitKmh = speedLimitKmh;
    }

    @Transactional
    public IotLocationResponse recordLocation(String deviceToken, RecordLocationRequest request) {
        IotDevice device = devices.findEnabledByVehicleIdForUpdate(request.vehicleId())
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Appareil IoT non autorisé"));
        if (!matchesToken(deviceToken, device.getTokenHash())) {
            throw new ResponseStatusException(UNAUTHORIZED, "Token d'appareil invalide");
        }
        validateTimestamp(request.capturedAt());
        VehicleLocation previous = locations.findFirstByVehicleIdOrderByCapturedAtDesc(request.vehicleId())
                .orElse(null);
        if (previous != null && !request.capturedAt().isAfter(previous.getCapturedAt())) {
            throw new ResponseStatusException(CONFLICT, "L'horodatage doit être postérieur à la dernière position");
        }
        device.setLastSeenAt(Instant.now());
        devices.save(device);
        return persistLocation(request.vehicleId(), request.latitude(), request.longitude(),
                request.speedKmh(), request.capturedAt(), previous);
    }

    @Transactional
    public IotDeviceTokenResponse provisionDevice(Long vehicleId) {
        manageableVehicle(vehicleId);
        byte[] random = new byte[32];
        SECURE_RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        IotDevice device = devices.findByVehicleId(vehicleId).orElseGet(IotDevice::new);
        device.setVehicleId(vehicleId);
        device.setTokenHash(hashToken(token));
        device.setEnabled(true);
        device.setCreatedAt(Instant.now());
        IotDevice saved = devices.save(device);
        return new IotDeviceTokenResponse(vehicleId, token, saved.getCreatedAt());
    }

    @Transactional
    public IotLocationResponse simulateLocation(Long vehicleId) {
        Vehicle vehicle = manageableVehicle(vehicleId);
        VehicleLocation previous = locations.findFirstByVehicleIdOrderByCapturedAtDesc(vehicleId)
                .orElse(null);
        double baseLatitude = previous == null ? 33.5731 : previous.getLatitude().doubleValue();
        double baseLongitude = previous == null ? -7.5898 : previous.getLongitude().doubleValue();
        BigDecimal latitude = BigDecimal.valueOf(baseLatitude + ThreadLocalRandom.current().nextDouble(-0.002, 0.002))
                .setScale(7, java.math.RoundingMode.HALF_UP);
        BigDecimal longitude = BigDecimal.valueOf(baseLongitude + ThreadLocalRandom.current().nextDouble(-0.002, 0.002))
                .setScale(7, java.math.RoundingMode.HALF_UP);
        BigDecimal speed = BigDecimal.valueOf(ThreadLocalRandom.current().nextDouble(0, 90))
                .setScale(2, java.math.RoundingMode.HALF_UP);
        Instant capturedAt = Instant.now();
        if (previous != null && !capturedAt.isAfter(previous.getCapturedAt())) {
            capturedAt = previous.getCapturedAt().plusMillis(1);
        }
        return persistLocation(vehicleId, latitude, longitude, speed, capturedAt, previous);
    }

    @Transactional
    public IotGeofence saveGeofence(Long vehicleId, GeofenceRequest request) {
        manageableVehicle(vehicleId);
        IotGeofence geofence = geofences.findByVehicleId(vehicleId).orElseGet(IotGeofence::new);
        geofence.setVehicleId(vehicleId);
        geofence.setCenterLatitude(request.centerLatitude());
        geofence.setCenterLongitude(request.centerLongitude());
        geofence.setRadiusMeters(request.radiusMeters());
        return geofences.save(geofence);
    }

    public IotLocationResponse getLatestLocation(Long vehicleId) {
        Vehicle vehicle = manageableVehicle(vehicleId);
        VehicleLocation location = locations.findFirstByVehicleIdOrderByCapturedAtDesc(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Aucune position disponible"));
        return toResponse(vehicle, location, activeAlerts(vehicleId));
    }

    public List<IotLocationResponse> getTrack(Long vehicleId, Instant from, Instant to, int limit) {
        Vehicle vehicle = manageableVehicle(vehicleId);
        validateRange(from, to);
        if (limit < 1 || limit > 10000) {
            throw new ResponseStatusException(BAD_REQUEST, "La limite doit être comprise entre 1 et 10 000");
        }
        return locations.findByVehicleIdAndCapturedAtBetweenOrderByCapturedAtAsc(
                        vehicleId, from, to, PageRequest.of(0, limit))
                .stream().map(location -> toResponse(vehicle, location, List.of())).toList();
    }

    public List<IotLocationResponse> getFleetMap() {
        List<Vehicle> fleet = manageableVehicles();
        List<IotLocationResponse> result = new ArrayList<>();
        for (Vehicle vehicle : fleet) {
            locations.findFirstByVehicleIdOrderByCapturedAtDesc(vehicle.getId())
                    .ifPresent(location -> result.add(toResponse(vehicle, location, activeAlerts(vehicle.getId()))));
        }
        return result;
    }

    public List<IotAlertResponse> getActiveAlerts(Long vehicleId) {
        manageableVehicle(vehicleId);
        return activeAlerts(vehicleId);
    }

    private IotLocationResponse persistLocation(Long vehicleId, BigDecimal latitude, BigDecimal longitude,
                                                BigDecimal speedKmh, Instant capturedAt, VehicleLocation previous) {
        VehicleLocation location = new VehicleLocation();
        location.setVehicleId(vehicleId);
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        location.setSpeedKmh(speedKmh);
        location.setCapturedAt(capturedAt);
        location = locations.save(location);
        evaluateAlerts(vehicleId, location, previous);
        Vehicle vehicle = vehicles.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Véhicule introuvable"));
        return toResponse(vehicle, location, activeAlerts(vehicleId));
    }

    private void evaluateAlerts(Long vehicleId, VehicleLocation current, VehicleLocation previous) {
        Instant now = current.getCapturedAt();
        Optional<IotGeofence> geofence = geofences.findByVehicleId(vehicleId);
        boolean outsideGeofence = geofence.isPresent()
                && distanceMeters(current.getLatitude().doubleValue(), current.getLongitude().doubleValue(),
                geofence.get().getCenterLatitude().doubleValue(), geofence.get().getCenterLongitude().doubleValue())
                > geofence.get().getRadiusMeters();
        synchronizeAlert(vehicleId, IotAlertType.GEOFENCE_EXIT, outsideGeofence,
                "Le véhicule est sorti de sa zone définie.", now);

        boolean speeding = current.getSpeedKmh().doubleValue() > speedLimitKmh;
        synchronizeAlert(vehicleId, IotAlertType.SPEED_LIMIT, speeding,
                "Vitesse excessive : " + current.getSpeedKmh().stripTrailingZeros().toPlainString() + " km/h.", now);

        boolean stationary = previous != null
                && Duration.between(previous.getCapturedAt(), current.getCapturedAt()).compareTo(STATIONARY_DURATION) >= 0
                && current.getSpeedKmh().doubleValue() <= 5d
                && previous.getSpeedKmh().doubleValue() <= 5d
                && distanceMeters(previous.getLatitude().doubleValue(), previous.getLongitude().doubleValue(),
                current.getLatitude().doubleValue(), current.getLongitude().doubleValue()) <= STATIONARY_RADIUS_METERS;
        synchronizeAlert(vehicleId, IotAlertType.STATIONARY, stationary,
                "Le véhicule est immobile depuis au moins 30 minutes.", now);
    }

    private void synchronizeAlert(Long vehicleId, IotAlertType type, boolean active, String message, Instant at) {
        Optional<IotAlert> existing = alerts.findFirstByVehicleIdAndTypeAndResolvedAtIsNull(vehicleId, type);
        if (active && existing.isEmpty()) {
            IotAlert alert = new IotAlert();
            alert.setVehicleId(vehicleId);
            alert.setType(type);
            alert.setMessage(message);
            alert.setDetectedAt(at);
            alerts.save(alert);
        } else if (!active && existing.isPresent()) {
            existing.get().setResolvedAt(at);
            alerts.save(existing.get());
        }
    }

    private List<IotAlertResponse> activeAlerts(Long vehicleId) {
        return alerts.findByVehicleIdAndResolvedAtIsNullOrderByDetectedAtDesc(vehicleId)
                .stream().map(alert -> new IotAlertResponse(alert.getId(), alert.getVehicleId(),
                        alert.getType(), alert.getMessage(), alert.getDetectedAt()))
                .toList();
    }

    private IotLocationResponse toResponse(Vehicle vehicle, VehicleLocation location, List<IotAlertResponse> vehicleAlerts) {
        String label = vehicle.getBrand().getName() + " " + vehicle.getModele() + " · " + vehicle.getMatricule();
        return new IotLocationResponse(vehicle.getId(), label, location.getLatitude(), location.getLongitude(),
                location.getSpeedKmh(), location.getCapturedAt(), vehicleAlerts);
    }

    private Vehicle manageableVehicle(Long vehicleId) {
        Vehicle vehicle = vehicles.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Véhicule introuvable"));
        if (!currentUser.isAdmin() && !currentUser.getCurrentUserId().filter(vehicle.getAgenceId()::equals).isPresent()) {
            throw new AccessDeniedException("Vous n'êtes pas propriétaire de ce véhicule");
        }
        return vehicle;
    }

    private List<Vehicle> manageableVehicles() {
        if (currentUser.isAdmin()) {
            return vehicles.findAll();
        }
        Long agencyId = currentUser.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Utilisateur non authentifié"));
        return vehicles.findByAgenceId(agencyId);
    }

    private void validateTimestamp(Instant timestamp) {
        Instant now = Instant.now();
        if (timestamp.isAfter(now.plus(MAX_FUTURE_TIMESTAMP))) {
            throw new ResponseStatusException(BAD_REQUEST, "L'horodatage ne peut pas être dans le futur");
        }
        if (timestamp.isBefore(sixMonthsAgo(now))) {
            throw new ResponseStatusException(BAD_REQUEST, "La position dépasse la rétention maximale de six mois");
        }
    }

    private void validateRange(Instant from, Instant to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new ResponseStatusException(BAD_REQUEST, "La période demandée est invalide");
        }
        if (from.isBefore(sixMonthsAgo(Instant.now()))) {
            throw new ResponseStatusException(BAD_REQUEST, "L'historique est limité aux six derniers mois");
        }
    }

    private static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusMeters = 6_371_000d;
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        return earthRadiusMeters * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static Instant sixMonthsAgo(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).minusMonths(6).toInstant();
    }

    private static boolean matchesToken(String token, String expectedHash) {
        return token != null && MessageDigest.isEqual(
                hashToken(token).getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }

    private static String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponible", exception);
        }
    }
}
