package ma.locavite.vehicle;

import ma.locavite.vehicle.domain.*;
import ma.locavite.vehicle.dto.MaintenanceRequest;
import ma.locavite.vehicle.repository.MaintenanceRepository;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.service.CurrentUserService;
import ma.locavite.vehicle.service.MaintenanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaintenanceServiceTest {
    @Mock MaintenanceRepository maintenanceRepository;
    @Mock VehicleRepository vehicleRepository;
    @Mock CurrentUserService currentUser;
    @Mock ApplicationEventPublisher eventPublisher;

    MaintenanceService service;

    @BeforeEach
    void setUp() {
        service = new MaintenanceService(
                maintenanceRepository, vehicleRepository, currentUser, eventPublisher);
    }

    @Test
    void creationBlocksVehicleAndPublishesMaintenanceEvent() {
        Vehicle vehicle = vehicle();
        MaintenanceRequest request = request(LocalDate.now(), LocalDate.now().plusDays(2));
        when(currentUser.isAdmin()).thenReturn(false);
        when(currentUser.getCurrentUserId()).thenReturn(Optional.of(4L));
        when(vehicleRepository.findById(10L)).thenReturn(Optional.of(vehicle));
        when(maintenanceRepository.save(any(Maintenance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(request);

        assertThat(vehicle.getStatut()).isEqualTo(VehicleStatus.MAINTENANCE);
        verify(vehicleRepository).save(vehicle);
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue()).isInstanceOf(ma.locavite.vehicle.event.MaintenanceScheduledEvent.class);
        assertThat(((ma.locavite.vehicle.event.MaintenanceScheduledEvent) eventCaptor.getValue()).vehicleId())
                .isEqualTo(10L);
    }

    @Test
    void completionUpdatesStatusAndKilometrage() {
        Vehicle vehicle = vehicle();
        Maintenance maintenance = maintenance(LocalDate.now(), LocalDate.now().plusDays(2));
        maintenance.setStatut(MaintenanceStatus.IN_PROGRESS);
        maintenance.setKilometrage(15000);
        when(currentUser.isAdmin()).thenReturn(false);
        when(currentUser.getCurrentUserId()).thenReturn(Optional.of(4L));
        when(maintenanceRepository.findById(1L)).thenReturn(Optional.of(maintenance));
        when(vehicleRepository.findById(10L)).thenReturn(Optional.of(vehicle));
        when(maintenanceRepository.save(any(Maintenance.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(maintenanceRepository.findOverlapping(eq(10L), any(LocalDate.class), any(LocalDate.class), anyList()))
                .thenReturn(List.of());

        var response = service.complete(1L);

        assertThat(response.statut()).isEqualTo(MaintenanceStatus.COMPLETED);
        assertThat(vehicle.getKilometrage()).isEqualTo(15000);
        assertThat(vehicle.getStatut()).isEqualTo(VehicleStatus.PUBLISHED);
    }

    private MaintenanceRequest request(LocalDate start, LocalDate end) {
        return new MaintenanceRequest(10L, MaintenanceType.PREVENTIVE, start, end,
                15000, new BigDecimal("900.00"), "Garage Test", "Vidange",
                MaintenanceStatus.PLANNED, List.of("facture.pdf"), 10000, 6,
                end.plusMonths(6));
    }

    private Vehicle vehicle() {
        Vehicle vehicle = new Vehicle();
        vehicle.setId(10L);
        vehicle.setAgenceId(4L);
        vehicle.setStatut(VehicleStatus.PUBLISHED);
        vehicle.setKilometrage(14000);
        return vehicle;
    }

    private Maintenance maintenance(LocalDate start, LocalDate end) {
        Maintenance maintenance = new Maintenance();
        maintenance.setVehicleId(10L);
        maintenance.setType(MaintenanceType.PREVENTIVE);
        maintenance.setDateDebut(start);
        maintenance.setDateFin(end);
        maintenance.setKilometrage(15000);
        maintenance.setCreatedBy(4L);
        return maintenance;
    }
}
