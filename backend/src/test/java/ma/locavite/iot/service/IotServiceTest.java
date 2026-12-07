package ma.locavite.iot.service;

import ma.locavite.catalog.domain.Brand;
import ma.locavite.iot.domain.IotAlert;
import ma.locavite.iot.domain.IotAlertType;
import ma.locavite.iot.domain.IotDevice;
import ma.locavite.iot.domain.IotGeofence;
import ma.locavite.iot.domain.VehicleLocation;
import ma.locavite.iot.dto.GeofenceRequest;
import ma.locavite.iot.dto.IotDeviceTokenResponse;
import ma.locavite.iot.dto.IotLocationResponse;
import ma.locavite.iot.dto.RecordLocationRequest;
import ma.locavite.iot.repository.IotAlertRepository;
import ma.locavite.iot.repository.IotDeviceRepository;
import ma.locavite.iot.repository.IotGeofenceRepository;
import ma.locavite.iot.repository.VehicleLocationRepository;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.service.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class IotServiceTest {
    private static final Long VEHICLE_ID = 17L;

    private IotDeviceRepository devices;
    private VehicleLocationRepository locations;
    private IotGeofenceRepository geofences;
    private IotAlertRepository alerts;
    private VehicleRepository vehicles;
    private CurrentUserService currentUser;
    private IotService service;
    private final AtomicReference<IotDevice> savedDevice = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        devices = mock(IotDeviceRepository.class);
        locations = mock(VehicleLocationRepository.class);
        geofences = mock(IotGeofenceRepository.class);
        alerts = mock(IotAlertRepository.class);
        vehicles = mock(VehicleRepository.class);
        currentUser = mock(CurrentUserService.class);
        service = new IotService(devices, locations, geofences, alerts, vehicles, currentUser, 120);

        Brand brand = new Brand();
        brand.setName("Dacia");
        Vehicle vehicle = new Vehicle();
        vehicle.setId(VEHICLE_ID);
        vehicle.setBrand(brand);
        vehicle.setModele("Duster");
        vehicle.setMatricule("12345-A-1");
        vehicle.setAgenceId(3L);
        when(vehicles.findById(VEHICLE_ID)).thenReturn(Optional.of(vehicle));
        when(currentUser.isAdmin()).thenReturn(true);
        when(devices.findByVehicleId(VEHICLE_ID)).thenReturn(Optional.empty());
        when(devices.save(any(IotDevice.class))).thenAnswer(invocation -> {
            IotDevice device = invocation.getArgument(0);
            if (device.getCreatedAt() == null) {
                device.setCreatedAt(Instant.now());
            }
            savedDevice.set(device);
            return device;
        });
    }

    @Test
    void recordsLocationWhenTheDeviceTokenIsValid() {
        String token = provisionDevice();
        when(devices.findEnabledByVehicleIdForUpdate(VEHICLE_ID))
                .thenAnswer(invocation -> Optional.ofNullable(savedDevice.get()));
        when(locations.findFirstByVehicleIdOrderByCapturedAtDesc(VEHICLE_ID)).thenReturn(Optional.empty());
        when(locations.save(any(VehicleLocation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(geofences.findByVehicleId(VEHICLE_ID)).thenReturn(Optional.empty());
        when(alerts.findFirstByVehicleIdAndTypeAndResolvedAtIsNull(any(), any())).thenReturn(Optional.empty());
        when(alerts.findByVehicleIdAndResolvedAtIsNullOrderByDetectedAtDesc(VEHICLE_ID)).thenReturn(java.util.List.of());

        IotLocationResponse response = service.recordLocation(token, request(33.5731, -7.5898, 42));

        assertEquals(VEHICLE_ID, response.vehicleId());
        assertEquals("Dacia Duster · 12345-A-1", response.vehicleLabel());
        assertEquals(0, new BigDecimal("42.00").compareTo(response.speedKmh()));
        verify(locations).save(any(VehicleLocation.class));
        assertNotNull(savedDevice.get().getLastSeenAt());
    }

    @Test
    void rejectsInvalidDeviceTokens() {
        provisionDevice();
        when(devices.findEnabledByVehicleIdForUpdate(VEHICLE_ID))
                .thenAnswer(invocation -> Optional.ofNullable(savedDevice.get()));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.recordLocation("not-the-device-token", request(33.5731, -7.5898, 42)));

        assertEquals(401, exception.getStatusCode().value());
        verify(locations, never()).save(any(VehicleLocation.class));
    }

    @Test
    void raisesGeofenceAlertWhenVehicleLeavesItsConfiguredRadius() {
        IotGeofence geofence = new IotGeofence();
        geofence.setVehicleId(VEHICLE_ID);
        geofence.setCenterLatitude(BigDecimal.ZERO);
        geofence.setCenterLongitude(BigDecimal.ZERO);
        geofence.setRadiusMeters(100);
        when(geofences.findByVehicleId(VEHICLE_ID)).thenReturn(Optional.of(geofence));
        when(geofences.save(any(IotGeofence.class))).thenReturn(geofence);
        service.saveGeofence(VEHICLE_ID, new GeofenceRequest(BigDecimal.ZERO, BigDecimal.ZERO, 100));

        when(devices.findEnabledByVehicleIdForUpdate(VEHICLE_ID))
                .thenAnswer(invocation -> Optional.ofNullable(savedDevice.get()));
        when(locations.findFirstByVehicleIdOrderByCapturedAtDesc(VEHICLE_ID)).thenReturn(Optional.empty());
        when(locations.save(any(VehicleLocation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(alerts.findFirstByVehicleIdAndTypeAndResolvedAtIsNull(any(), any())).thenReturn(Optional.empty());
        when(alerts.save(any(IotAlert.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(alerts.findByVehicleIdAndResolvedAtIsNullOrderByDetectedAtDesc(VEHICLE_ID)).thenReturn(java.util.List.of());

        service.recordLocation(provisionDevice(), request(1, 1, 30));

        verify(alerts).save(argThat((IotAlert alert) -> alert.getType() == IotAlertType.GEOFENCE_EXIT));
    }

    @Test
    void simulatorGeneratesAndStoresMoroccanCoordinates() {
        when(locations.findFirstByVehicleIdOrderByCapturedAtDesc(VEHICLE_ID)).thenReturn(Optional.empty());
        when(locations.save(any(VehicleLocation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(geofences.findByVehicleId(VEHICLE_ID)).thenReturn(Optional.empty());
        when(alerts.findFirstByVehicleIdAndTypeAndResolvedAtIsNull(any(), any())).thenReturn(Optional.empty());
        when(alerts.findByVehicleIdAndResolvedAtIsNullOrderByDetectedAtDesc(VEHICLE_ID)).thenReturn(java.util.List.of());

        IotLocationResponse response = service.simulateLocation(VEHICLE_ID);

        assertTrue(response.latitude().doubleValue() >= 33.5711 && response.latitude().doubleValue() <= 33.5751);
        assertTrue(response.longitude().doubleValue() >= -7.5918 && response.longitude().doubleValue() <= -7.5878);
        assertTrue(response.speedKmh().doubleValue() >= 0 && response.speedKmh().doubleValue() <= 90);
        verify(locations).save(any(VehicleLocation.class));
    }

    @Test
    void returnsTheMostRecentLocationForAnAuthorizedAgency() {
        VehicleLocation location = location(33.5731, -7.5898, 24, Instant.now());
        when(currentUser.isAdmin()).thenReturn(false);
        when(currentUser.getCurrentUserId()).thenReturn(Optional.of(3L));
        when(locations.findFirstByVehicleIdOrderByCapturedAtDesc(VEHICLE_ID)).thenReturn(Optional.of(location));
        when(alerts.findByVehicleIdAndResolvedAtIsNullOrderByDetectedAtDesc(VEHICLE_ID)).thenReturn(java.util.List.of());

        IotLocationResponse response = service.getLatestLocation(VEHICLE_ID);

        assertEquals(33.5731, response.latitude().doubleValue());
        assertEquals(24, response.speedKmh().intValue());
    }

    @Test
    void returnsTrackWithinTheRequestedTimeRange() {
        Instant to = Instant.now();
        Instant from = to.minusSeconds(3600);
        VehicleLocation location = location(33.5731, -7.5898, 24, to.minusSeconds(60));
        when(locations.findByVehicleIdAndCapturedAtBetweenOrderByCapturedAtAsc(
                eq(VEHICLE_ID), eq(from), eq(to), any(Pageable.class))).thenReturn(java.util.List.of(location));

        var track = service.getTrack(VEHICLE_ID, from, to, 1000);

        assertEquals(1, track.size());
        assertEquals(location.getCapturedAt(), track.get(0).capturedAt());
        verify(locations).findByVehicleIdAndCapturedAtBetweenOrderByCapturedAtAsc(
                eq(VEHICLE_ID), eq(from), eq(to), any(Pageable.class));
    }

    private String provisionDevice() {
        IotDeviceTokenResponse response = service.provisionDevice(VEHICLE_ID);
        return response.deviceToken();
    }

    private RecordLocationRequest request(double latitude, double longitude, double speed) {
        return new RecordLocationRequest(VEHICLE_ID, BigDecimal.valueOf(latitude), BigDecimal.valueOf(longitude),
                BigDecimal.valueOf(speed), Instant.now());
    }

    private VehicleLocation location(double latitude, double longitude, double speed, Instant capturedAt) {
        VehicleLocation location = new VehicleLocation();
        location.setVehicleId(VEHICLE_ID);
        location.setLatitude(BigDecimal.valueOf(latitude));
        location.setLongitude(BigDecimal.valueOf(longitude));
        location.setSpeedKmh(BigDecimal.valueOf(speed));
        location.setCapturedAt(capturedAt);
        return location;
    }
}
