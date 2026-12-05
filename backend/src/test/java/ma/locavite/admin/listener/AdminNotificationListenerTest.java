package ma.locavite.admin.listener;

import ma.locavite.admin.domain.AdminNotificationType;
import ma.locavite.admin.service.AdminNotificationService;
import ma.locavite.payment.domain.Payment;
import ma.locavite.payment.event.PaymentSucceededEvent;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.event.ReservationRequestedEvent;
import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.event.SaleListingPublishedEvent;
import ma.locavite.vehicle.domain.MaintenanceType;
import ma.locavite.vehicle.event.MaintenanceDueEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AdminNotificationListenerTest {

    private AdminNotificationService service;
    private AdminNotificationListener listener;

    @BeforeEach
    void setUp() {
        service = mock(AdminNotificationService.class);
        listener = new AdminNotificationListener(service);
    }

    @Test
    void createsNotificationForNewReservationEvent() {
        Reservation reservation = new Reservation();
        reservation.setId(42L);
        reservation.setCode("LV-42");

        listener.onReservationRequested(new ReservationRequestedEvent(reservation));

        verify(service).notifyAdmins(
                AdminNotificationType.RESERVATION_CREATED,
                "Nouvelle réservation",
                "Nouvelle réservation LV-42 reçue.",
                "/admin/reservations");
    }

    @Test
    void createsNotificationForSuccessfulPaymentEvent() {
        Payment payment = new Payment();
        payment.setId(15L);
        payment.setCode("PAY-15");
        payment.setMontant(new BigDecimal("125.00"));
        payment.setDevise("MAD");

        listener.onPaymentSucceeded(new PaymentSucceededEvent(payment));

        verify(service).notifyAdmins(
                AdminNotificationType.PAYMENT_SUCCEEDED,
                "Nouveau paiement",
                "Paiement PAY-15 reçu : 125.00 MAD.",
                "/admin/payments");
    }

    @Test
    void createsMaintenanceAndInspectionNotificationsAtJ30() {
        listener.onMaintenanceDue(new MaintenanceDueEvent(
                3L, 9L, "ABC-123", MaintenanceType.CONTROLE_TECHNIQUE,
                LocalDate.of(2026, 12, 31), 30));

        verify(service).notifyAdmins(
                AdminNotificationType.MAINTENANCE_DUE_J30,
                "Contrôle technique à échéance",
                "Contrôle technique du véhicule ABC-123 prévu le 2026-12-31.",
                "/admin/maintenance");
        verify(service).notifyAdmins(
                AdminNotificationType.TECHNICAL_INSPECTION_DUE,
                "Contrôle technique à échéance",
                "Contrôle technique du véhicule ABC-123 prévu le 2026-12-31.",
                "/admin/maintenance");
    }

    @Test
    void createsNotificationForPublishedSaleListing() {
        SaleListing listing = new SaleListing();
        listing.setId(4L);
        listing.setTitre("Dacia Logan");

        listener.onSaleListingPublished(new SaleListingPublishedEvent(listing));

        verify(service).notifyAdmins(
                AdminNotificationType.SALE_LISTING_PUBLISHED,
                "Nouvelle annonce de vente publiée",
                "L'annonce Dacia Logan est publiée.",
                "/admin/sale");
    }
}
