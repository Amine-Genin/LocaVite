package ma.locavite.notification.listener;

import ma.locavite.catalog.domain.Brand;
import ma.locavite.catalog.domain.Category;
import ma.locavite.chatbot.event.ChatbotReplyEvent;
import ma.locavite.notification.service.PushNotificationService;
import ma.locavite.recommendation.domain.VehicleInteractionType;
import ma.locavite.recommendation.repository.VehicleInteractionRepository;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.event.ReservationCompletedEvent;
import ma.locavite.reservation.event.ReservationConfirmedEvent;
import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.event.SaleListingPublishedEvent;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.event.VehiclePublishedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PushNotificationListenerTest {

    @Mock
    private PushNotificationService pushNotificationService;
    @Mock
    private VehicleInteractionRepository interactionRepository;

    private PushNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new PushNotificationListener(pushNotificationService, interactionRepository);
    }

    @Test
    @DisplayName("Déclenche la notification push lors d'une confirmation de réservation")
    void onReservationConfirmed_sendsPush() {
        Reservation reservation = new Reservation();
        reservation.setId(12L);

        listener.onReservationConfirmed(new ReservationConfirmedEvent(reservation, null));

        verify(pushNotificationService).sendReservationConfirmation(reservation);
    }

    @Test
    @DisplayName("Déclenche la notification push lors d'une fin de location")
    void onReservationCompleted_sendsPush() {
        Reservation reservation = new Reservation();
        reservation.setId(15L);

        listener.onReservationCompleted(new ReservationCompletedEvent(reservation));

        verify(pushNotificationService).sendRentalEnd(reservation);
    }

    @Test
    @DisplayName("Déclenche la notification push lors d'une réponse du chatbot")
    void onChatbotReply_sendsPush() {
        listener.onChatbotReply(new ChatbotReplyEvent(20L, "sess-1", "Voici les tarifs"));

        verify(pushNotificationService).sendChatbotReply(20L, "sess-1", "Voici les tarifs");
    }

    @Test
    @DisplayName("Notifie les clients ayant des favoris correspondants lors de la publication d'une annonce de vente")
    void onSaleListingPublished_notifiesFavoriteUsersExcludingAgency() {
        Vehicle vehicle = createVehicle(5L, 99L);
        SaleListing listing = new SaleListing();
        listing.setId(88L);
        listing.setVehicle(vehicle);

        when(interactionRepository.findDistinctFavoriteUserIdsMatching(
                VehicleInteractionType.FAVORITE, 5L, 1L, 2L, "Casablanca"))
                .thenReturn(List.of(30L, 99L));

        listener.onSaleListingPublished(new SaleListingPublishedEvent(listing));

        verify(pushNotificationService).sendFavoriteNewListing(30L, "Dacia Logan", "/sale/88", "favorite-sale-88");
        verify(pushNotificationService, never()).sendFavoriteNewListing(eq(99L), any(), any(), any());
    }

    @Test
    @DisplayName("Notifie les clients ayant des favoris correspondants lors de la publication d'un véhicule")
    void onVehiclePublished_notifiesFavoriteUsers() {
        Vehicle vehicle = createVehicle(7L, 99L);

        when(interactionRepository.findDistinctFavoriteUserIdsMatching(
                VehicleInteractionType.FAVORITE, 7L, 1L, 2L, "Casablanca"))
                .thenReturn(List.of(40L));

        listener.onVehiclePublished(new VehiclePublishedEvent(vehicle));

        verify(pushNotificationService).sendFavoriteNewListing(40L, "Dacia Logan", "/vehicles/7", "favorite-vehicle-7");
    }

    private Vehicle createVehicle(Long id, Long agenceId) {
        Brand brand = new Brand();
        brand.setId(1L);
        brand.setName("Dacia");

        Category category = new Category();
        category.setId(2L);
        category.setName("Citadine");

        Vehicle vehicle = new Vehicle();
        vehicle.setId(id);
        vehicle.setAgenceId(agenceId);
        vehicle.setBrand(brand);
        vehicle.setCategory(category);
        vehicle.setModele("Logan");
        vehicle.setVille("Casablanca");
        return vehicle;
    }
}
