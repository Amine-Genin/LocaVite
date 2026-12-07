package ma.locavite.notification.listener;

import ma.locavite.chatbot.event.ChatbotReplyEvent;
import ma.locavite.notification.service.PushNotificationService;
import ma.locavite.recommendation.domain.VehicleInteractionType;
import ma.locavite.recommendation.repository.VehicleInteractionRepository;
import ma.locavite.reservation.event.ReservationCompletedEvent;
import ma.locavite.reservation.event.ReservationConfirmedEvent;
import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.event.SaleListingPublishedEvent;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.event.VehiclePublishedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Component
public class PushNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(PushNotificationListener.class);

    private final PushNotificationService pushNotificationService;
    private final VehicleInteractionRepository interactionRepository;

    public PushNotificationListener(
            PushNotificationService pushNotificationService,
            VehicleInteractionRepository interactionRepository) {
        this.pushNotificationService = pushNotificationService;
        this.interactionRepository = interactionRepository;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReservationConfirmed(ReservationConfirmedEvent event) {
        if (event == null || event.reservation() == null) {
            return;
        }
        try {
            pushNotificationService.sendReservationConfirmation(event.reservation());
        } catch (Exception e) {
            log.error("Erreur push confirmation réservation [reservationId={}]: {}",
                    event.reservation().getId(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReservationCompleted(ReservationCompletedEvent event) {
        if (event == null || event.reservation() == null) {
            return;
        }
        try {
            pushNotificationService.sendRentalEnd(event.reservation());
        } catch (Exception e) {
            log.error("Erreur push fin de location [reservationId={}]: {}",
                    event.reservation().getId(), e.getMessage());
        }
    }

    @Async
    @EventListener
    public void onChatbotReply(ChatbotReplyEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        try {
            pushNotificationService.sendChatbotReply(event.userId(), event.sessionId(), event.reply());
        } catch (Exception e) {
            log.error("Erreur push réponse chatbot [userId={}]: {}", event.userId(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSaleListingPublished(SaleListingPublishedEvent event) {
        if (event == null || event.listing() == null || event.listing().getVehicle() == null) {
            return;
        }
        SaleListing listing = event.listing();
        Vehicle vehicle = listing.getVehicle();
        notifyFavoriteUsers(
                vehicle,
                "/sale/" + listing.getId(),
                "favorite-sale-" + listing.getId()
        );
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVehiclePublished(VehiclePublishedEvent event) {
        if (event == null || event.vehicle() == null) {
            return;
        }
        Vehicle vehicle = event.vehicle();
        notifyFavoriteUsers(
                vehicle,
                "/vehicles/" + vehicle.getId(),
                "favorite-vehicle-" + vehicle.getId()
        );
    }

    private void notifyFavoriteUsers(Vehicle vehicle, String targetUrl, String tag) {
        try {
            Long brandId = vehicle.getBrand() != null ? vehicle.getBrand().getId() : null;
            Long categoryId = vehicle.getCategory() != null ? vehicle.getCategory().getId() : null;
            String city = vehicle.getVille();

            List<Long> userIds = interactionRepository.findDistinctFavoriteUserIdsMatching(
                    VehicleInteractionType.FAVORITE,
                    vehicle.getId(),
                    brandId,
                    categoryId,
                    city
            );
            if (userIds == null || userIds.isEmpty()) {
                return;
            }
            String brandName = vehicle.getBrand() != null ? vehicle.getBrand().getName() : "";
            String modelName = vehicle.getModele() != null ? vehicle.getModele() : "";
            String label = (brandName + " " + modelName).trim();

            for (Long userId : userIds) {
                if (userId != null && !userId.equals(vehicle.getAgenceId())) {
                    pushNotificationService.sendFavoriteNewListing(userId, label, targetUrl, tag);
                }
            }
        } catch (Exception e) {
            log.error("Erreur push nouvelle annonce favoris [vehicleId={}]: {}", vehicle.getId(), e.getMessage());
        }
    }
}
