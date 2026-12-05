package ma.locavite.vehicle.scheduler;

import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.domain.NotificationPreference;
import ma.locavite.notification.service.SmsService;
import ma.locavite.notification.service.WhatsAppService;
import ma.locavite.vehicle.domain.Maintenance;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import ma.locavite.vehicle.repository.MaintenanceRepository;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.event.MaintenanceDueEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class MaintenanceReminderScheduler {
    private final MaintenanceRepository maintenanceRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final SmsService smsService;
    private final WhatsAppService whatsAppService;
    private final ApplicationEventPublisher eventPublisher;

    public MaintenanceReminderScheduler(MaintenanceRepository maintenanceRepository,
                                        VehicleRepository vehicleRepository,
                                        UserRepository userRepository,
                                        SmsService smsService,
                                        WhatsAppService whatsAppService) {
        this(maintenanceRepository, vehicleRepository, userRepository, smsService, whatsAppService, event -> { });
    }

    @Autowired
    public MaintenanceReminderScheduler(MaintenanceRepository maintenanceRepository,
                                        VehicleRepository vehicleRepository,
                                        UserRepository userRepository,
                                        SmsService smsService,
                                        WhatsAppService whatsAppService,
                                        ApplicationEventPublisher eventPublisher) {
        this.maintenanceRepository = maintenanceRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.smsService = smsService;
        this.whatsAppService = whatsAppService;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(cron = "0 0 8 * * *")
    public int sendDailyReminders() {
        return sendRemindersForDate(LocalDate.now());
    }

    public int sendRemindersForDate(LocalDate today) {
        int sent = 0;
        for (Maintenance maintenance : maintenanceRepository.findByStatut(MaintenanceStatus.PLANNED)) {
            LocalDate due = maintenance.getEcheance() != null
                    ? maintenance.getEcheance()
                    : maintenance.getDateDebut();
            long days = ChronoUnit.DAYS.between(today, due);
            if (days != 30 && days != 7 && days != 1) continue;

            NotificationType type = days == 30 ? NotificationType.MAINTENANCE_REMINDER_J30
                    : days == 7 ? NotificationType.MAINTENANCE_REMINDER_J7
                    : NotificationType.MAINTENANCE_REMINDER_J1;
            var vehicle = vehicleRepository.findById(maintenance.getVehicleId()).orElse(null);
            if (vehicle == null) continue;
            eventPublisher.publishEvent(new MaintenanceDueEvent(
                    maintenance.getId(), vehicle.getId(), vehicle.getMatricule(),
                    maintenance.getType(), due, days));
            var agency = userRepository.findById(vehicle.getAgenceId()).orElse(null);
            if (agency == null || agency.getTelephone() == null || agency.getTelephone().isBlank()) continue;

            String message = "Rappel maintenance LocaVite : échéance dans " + days
                    + " jour(s) pour le véhicule " + vehicle.getMatricule()
                    + " (maintenance #" + maintenance.getId() + ").";
            boolean success;
            if (agency.getPreferenceNotification() == NotificationPreference.WHATSAPP) {
                success = whatsAppService.sendWhatsApp(
                        maintenance.getId(), agency.getId(), agency.getTelephone(), message, type);
            } else {
                success = smsService.sendSms(
                        maintenance.getId(), agency.getId(), agency.getTelephone(), message, type);
            }
            if (success) sent++;
        }
        return sent;
    }
}
