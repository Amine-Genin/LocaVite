package ma.locavite.admin.listener;

import ma.locavite.admin.domain.AdminNotificationType;
import ma.locavite.admin.service.AdminNotificationService;
import ma.locavite.document.event.DocumentReviewRequestedEvent;
import ma.locavite.payment.event.PaymentSucceededEvent;
import ma.locavite.reservation.event.ReservationCancelledEvent;
import ma.locavite.reservation.event.ReservationRequestedEvent;
import ma.locavite.sale.event.ContactRequestCreatedEvent;
import ma.locavite.sale.event.SaleListingPublishedEvent;
import ma.locavite.sale.event.VisitRequestCreatedEvent;
import ma.locavite.vehicle.domain.MaintenanceType;
import ma.locavite.vehicle.event.MaintenanceDueEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class AdminNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(AdminNotificationListener.class);

    private final AdminNotificationService notificationService;

    public AdminNotificationListener(AdminNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReservationRequested(ReservationRequestedEvent event) {
        if (event == null || event.reservation() == null) return;
        var reservation = event.reservation();
        notify(AdminNotificationType.RESERVATION_CREATED, "Nouvelle réservation",
                "Nouvelle réservation " + reservation.getCode() + " reçue.",
                "/admin/reservations", reservation.getId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReservationCancelled(ReservationCancelledEvent event) {
        if (event == null || event.reservation() == null) return;
        var reservation = event.reservation();
        notify(AdminNotificationType.RESERVATION_CANCELLED, "Réservation annulée",
                "La réservation " + reservation.getCode() + " a été annulée.",
                "/admin/reservations", reservation.getId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        if (event == null || event.payment() == null) return;
        var payment = event.payment();
        notify(AdminNotificationType.PAYMENT_SUCCEEDED, "Nouveau paiement",
                "Paiement " + payment.getCode() + " reçu : " + payment.getMontant() + " " + payment.getDevise() + ".",
                "/admin/payments", payment.getId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onContactRequestCreated(ContactRequestCreatedEvent event) {
        if (event == null || event.contactRequest() == null || event.listing() == null) return;
        notify(AdminNotificationType.CONTACT_REQUEST_CREATED, "Nouveau message de contact",
                "Nouvelle demande de contact pour l'annonce " + event.listing().getTitre() + ".",
                "/admin/sale", event.contactRequest().getId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVisitRequestCreated(VisitRequestCreatedEvent event) {
        if (event == null || event.visitRequest() == null || event.listing() == null) return;
        notify(AdminNotificationType.VISIT_REQUEST_CREATED, "Nouvelle demande de visite",
                "Demande de visite pour l'annonce " + event.listing().getTitre()
                        + " le " + event.visitRequest().getDateSouhaitee() + ".",
                "/admin/sale", event.visitRequest().getId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMaintenanceDue(MaintenanceDueEvent event) {
        if (event == null) return;
        AdminNotificationType type = event.daysRemaining() == 30 ? AdminNotificationType.MAINTENANCE_DUE_J30
                : event.daysRemaining() == 7 ? AdminNotificationType.MAINTENANCE_DUE_J7
                : AdminNotificationType.MAINTENANCE_DUE_J1;
        String title = event.type() == MaintenanceType.CONTROLE_TECHNIQUE
                ? "Contrôle technique à échéance" : "Maintenance à venir J-" + event.daysRemaining();
        String message = event.type() == MaintenanceType.CONTROLE_TECHNIQUE
                ? "Contrôle technique du véhicule " + event.matricule() + " prévu le " + event.dueDate() + "."
                : "Maintenance du véhicule " + event.matricule() + " prévue le " + event.dueDate() + ".";
        notify(type, title, message, "/admin/maintenance", event.maintenanceId());
        if (event.type() == MaintenanceType.CONTROLE_TECHNIQUE) {
            notify(AdminNotificationType.TECHNICAL_INSPECTION_DUE, title, message,
                    "/admin/maintenance", event.maintenanceId());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDocumentReviewRequested(DocumentReviewRequestedEvent event) {
        if (event == null || event.document() == null) return;
        notify(AdminNotificationType.DOCUMENT_REVIEW_REQUIRED, "Document client à vérifier",
                "Un document " + event.document().getType() + " est en attente de vérification.",
                "/admin/documents/" + event.document().getId(), event.document().getId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSaleListingPublished(SaleListingPublishedEvent event) {
        if (event == null || event.listing() == null) return;
        notify(AdminNotificationType.SALE_LISTING_PUBLISHED, "Nouvelle annonce de vente publiée",
                "L'annonce " + event.listing().getTitre() + " est publiée.",
                "/admin/sale", event.listing().getId());
    }

    private void notify(AdminNotificationType type, String title, String message, String link, Long sourceId) {
        try {
            notificationService.notifyAdmins(type, title, message, link);
        } catch (RuntimeException exception) {
            log.error("Création des notifications admin impossible [type={}, sourceId={}]: {}",
                    type, sourceId, exception.getMessage(), exception);
        }
    }
}
