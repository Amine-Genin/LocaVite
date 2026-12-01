package ma.locavite.vehicle;

import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.domain.NotificationPreference;
import ma.locavite.notification.service.SmsService;
import ma.locavite.notification.service.WhatsAppService;
import ma.locavite.vehicle.domain.Maintenance;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import ma.locavite.vehicle.domain.MaintenanceType;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.repository.MaintenanceRepository;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.scheduler.MaintenanceReminderScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class MaintenanceReminderSchedulerTest {
    @Mock MaintenanceRepository maintenanceRepository;
    @Mock VehicleRepository vehicleRepository;
    @Mock UserRepository userRepository;
    @Mock SmsService smsService;
    @Mock WhatsAppService whatsAppService;

    @Test
    void sendsReminderAtJ30J7AndJ1() {
        MaintenanceReminderScheduler scheduler = new MaintenanceReminderScheduler(
                maintenanceRepository, vehicleRepository, userRepository, smsService, whatsAppService);
        LocalDate today = LocalDate.of(2026, 12, 1);
        Maintenance j30 = maintenance(1L, today.plusDays(30));
        Maintenance j7 = maintenance(2L, today.plusDays(7));
        Maintenance j1 = maintenance(3L, today.plusDays(1));
        Maintenance notDue = maintenance(4L, today.plusDays(8));

        when(maintenanceRepository.findByStatut(MaintenanceStatus.PLANNED))
                .thenReturn(List.of(j30, j7, j1, notDue));
        when(vehicleRepository.findById(anyLong())).thenAnswer(invocation -> {
            Vehicle vehicle = new Vehicle();
            vehicle.setId(invocation.getArgument(0));
            vehicle.setAgenceId(4L);
            vehicle.setMatricule("TEST-" + invocation.getArgument(0));
            return Optional.of(vehicle);
        });
        User agency = new User();
        agency.setId(4L);
        agency.setTelephone("+212600000000");
        agency.setPreferenceNotification(NotificationPreference.SMS);
        when(userRepository.findById(4L)).thenReturn(Optional.of(agency));
        lenient().when(smsService.sendSms(nullable(Long.class), anyLong(), anyString(), anyString(), any()))
                .thenReturn(true);

        int sent = scheduler.sendRemindersForDate(today);

        assertThat(sent).isEqualTo(3);
    }

    private Maintenance maintenance(Long id, LocalDate due) {
        Maintenance maintenance = new Maintenance();
        maintenance.setVehicleId(id);
        maintenance.setType(MaintenanceType.CONTROLE_TECHNIQUE);
        maintenance.setDateDebut(due);
        maintenance.setEcheance(due);
        maintenance.setStatut(MaintenanceStatus.PLANNED);
        return maintenance;
    }
}
