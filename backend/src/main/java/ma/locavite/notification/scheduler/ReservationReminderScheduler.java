package ma.locavite.notification.scheduler;

import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.repository.NotificationLogRepository;
import ma.locavite.notification.service.NotificationService;
import ma.locavite.notification.service.PushNotificationService;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class ReservationReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationReminderScheduler.class);

    private final ReservationRepository reservationRepository;
    private final NotificationService notificationService;
    private final NotificationLogRepository logRepository;
    private final PushNotificationService pushNotificationService;

    public ReservationReminderScheduler(
            ReservationRepository reservationRepository,
            NotificationService notificationService,
            NotificationLogRepository logRepository) {
        this(reservationRepository, notificationService, logRepository, null);
    }

    @Autowired
    public ReservationReminderScheduler(
            ReservationRepository reservationRepository,
            NotificationService notificationService,
            NotificationLogRepository logRepository,
            @Autowired(required = false) PushNotificationService pushNotificationService) {
        this.reservationRepository = reservationRepository;
        this.notificationService = notificationService;
        this.logRepository = logRepository;
        this.pushNotificationService = pushNotificationService;
    }

    @Scheduled(cron = "${locavite.notifications.reminder-cron:0 0 9 * * *}")
    public int sendDailyReminders() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        return sendRemindersForDate(tomorrow) + sendRentalEndRemindersForDate(tomorrow);
    }

    public int sendRemindersForDate(LocalDate targetDate) {
        log.info("Lancement du traitement des rappels de réservation J-1 pour la date : {}", targetDate);
        List<Reservation> reservations = reservationRepository.findByStatutAndDateDebut(
                ReservationStatus.CONFIRMED, targetDate);

        if (reservations.isEmpty()) {
            log.info("Aucune réservation confirmée pour la date {}", targetDate);
            return 0;
        }

        int count = 0;
        for (Reservation reservation : reservations) {
            try {
                boolean alreadySent = logRepository.existsByReservationIdAndNotificationTypeAndStatus(
                        reservation.getId(), NotificationType.REMINDER_J1.name(), "SENT");

                if (!alreadySent) {
                    notificationService.sendReminderJ1(reservation);
                    if (pushNotificationService != null) {
                        pushNotificationService.sendReminderJ1(reservation);
                    }
                    count++;
                } else {
                    log.debug("Rappel J-1 déjà envoyé pour la réservation {}", reservation.getId());
                }
            } catch (Exception e) {
                log.error("Erreur lors de l'envoi du rappel J-1 pour la réservation {} : {}",
                        reservation.getId(), e.getMessage());
            }
        }

        log.info("Fin du traitement des rappels J-1 : {} notifications traitées", count);
        return count;
    }

    public int sendRentalEndRemindersForDate(LocalDate targetDate) {
        log.info("Lancement des rappels de fin de location J-1 pour la date : {}", targetDate);
        List<Reservation> reservations = reservationRepository.findByStatutInAndDateFin(
                List.of(ReservationStatus.CONFIRMED, ReservationStatus.ACTIVE), targetDate);

        int count = 0;
        for (Reservation reservation : reservations) {
            try {
                boolean alreadySent = logRepository.existsByReservationIdAndNotificationTypeAndStatus(
                        reservation.getId(), NotificationType.REMINDER_END_J1.name(), "SENT");
                if (!alreadySent) {
                    notificationService.sendRentalEndReminderJ1(reservation);
                    count++;
                }
            } catch (Exception e) {
                log.error("Erreur lors de l'envoi du rappel de fin de location pour la réservation {} : {}",
                        reservation.getId(), e.getMessage());
            }
        }
        return count;
    }
}
