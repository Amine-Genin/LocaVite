package ma.locavite.notification.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.config.WebPushProperties;
import ma.locavite.notification.domain.PushNotificationType;
import ma.locavite.notification.domain.PushSubscription;
import ma.locavite.notification.dto.PushStatusResponse;
import ma.locavite.notification.dto.PushSubscribeRequest;
import ma.locavite.notification.dto.PushSubscriptionResponse;
import ma.locavite.notification.repository.PushSubscriptionRepository;
import ma.locavite.reservation.domain.ContractLanguage;
import ma.locavite.reservation.domain.Reservation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PushNotificationServiceTest {

    @Mock
    private PushSubscriptionRepository subscriptionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WebPushGateway webPushGateway;

    private ObjectMapper objectMapper;
    private WebPushProperties properties;
    private PushNotificationService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        properties = new WebPushProperties();
        properties.setEnabled(true);
        properties.getVapid().setPublicKey("TEST_PUBLIC_KEY");
        properties.getVapid().setPrivateKey("TEST_PRIVATE_KEY");
        properties.getVapid().setSubject("mailto:test@locavite.ma");
        service = new PushNotificationService(
                subscriptionRepository,
                userRepository,
                webPushGateway,
                properties,
                objectMapper
        );
    }

    @Test
    @DisplayName("Enregistrement d'un abonnement push (token enregistré)")
    void subscribe_savesPushSubscriptionAndClearsOptOut() {
        User user = createUser(10L, false, 0);
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(subscriptionRepository.findByEndpoint("https://fcm.googleapis.com/fcm/send/abc"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.save(any(PushSubscription.class))).thenAnswer(inv -> {
            PushSubscription s = inv.getArgument(0);
            s.setId(99L);
            return s;
        });

        PushSubscribeRequest request = new PushSubscribeRequest(
                "https://fcm.googleapis.com/fcm/send/abc",
                null,
                null,
                new PushSubscribeRequest.Keys("p256dh-key", "auth-secret")
        );

        PushSubscriptionResponse response = service.subscribe(10L, request);

        assertThat(response.id()).isEqualTo(99L);
        assertThat(response.userId()).isEqualTo(10L);
        assertThat(response.endpoint()).isEqualTo("https://fcm.googleapis.com/fcm/send/abc");
        assertThat(response.subscribed()).isTrue();
        assertThat(response.optOut()).isFalse();
        verify(subscriptionRepository).save(any(PushSubscription.class));
    }

    @Test
    @DisplayName("Gestion opt-out : supprime les abonnements et bloque l'envoi de push")
    void optOut_deletesSubscriptionsAndPreventsSending() {
        User user = createUser(10L, false, 3);
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(subscriptionRepository.countByUserId(10L)).thenReturn(0L);

        PushStatusResponse status = service.setOptOut(10L, true);

        assertThat(status.optOut()).isTrue();
        assertThat(status.subscribed()).isFalse();
        assertThat(status.unreadCount()).isZero();
        verify(subscriptionRepository).deleteByUserId(10L);

        int sent = service.sendToUser(
                10L,
                PushNotificationType.RESERVATION_CONFIRMED,
                "Test",
                "Body",
                "/reservations/1",
                "tag-1"
        );
        assertThat(sent).isZero();
        verifyNoInteractions(webPushGateway);
    }

    @Test
    @DisplayName("Confirmation de réservation : envoie payload NGSW avec URL cible et badge incrémenté")
    void sendReservationConfirmation_dispatchesPayloadWithTargetUrlAndBadge() throws Exception {
        User user = createUser(10L, false, 2);
        Reservation reservation = createReservation(42L, user);
        PushSubscription sub = new PushSubscription(10L, "https://push.example/1", "p256", "auth");
        sub.setId(1L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(subscriptionRepository.findByUserId(10L)).thenReturn(List.of(sub));
        when(webPushGateway.send(eq(sub), anyString())).thenReturn(201);

        int sent = service.sendReservationConfirmation(reservation);

        assertThat(sent).isEqualTo(1);
        assertThat(user.getPushUnreadCount()).isEqualTo(3);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(webPushGateway).send(eq(sub), payloadCaptor.capture());

        JsonNode root = objectMapper.readTree(payloadCaptor.getValue());
        JsonNode notif = root.path("notification");
        assertThat(notif.path("title").asText()).contains("Réservation confirmée");
        assertThat(notif.path("data").path("url").asText()).isEqualTo("/reservations/42");
        assertThat(notif.path("data").path("type").asText()).isEqualTo("RESERVATION_CONFIRMED");
        assertThat(notif.path("data").path("badgeCount").asInt()).isEqualTo(3);
        assertThat(notif.path("data").path("onActionClick").path("default").path("url").asText())
                .isEqualTo("/reservations/42");
    }

    @Test
    @DisplayName("Rappel J-1, Fin de location, Réponse chatbot et Nouvelle annonce favoris envoient les bonnes URLs")
    void allNotificationTypes_routeToExpectedPages() throws Exception {
        User user = createUser(10L, false, 0);
        Reservation reservation = createReservation(77L, user);
        PushSubscription sub = new PushSubscription(10L, "https://push.example/1", "p256", "auth");

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(subscriptionRepository.findByUserId(10L)).thenReturn(List.of(sub));
        when(webPushGateway.send(eq(sub), anyString())).thenReturn(201);

        assertThat(service.sendReminderJ1(reservation)).isEqualTo(1);
        assertThat(service.sendRentalEnd(reservation)).isEqualTo(1);
        assertThat(service.sendChatbotReply(10L, "sess-1", "Bonjour, voici votre réponse")).isEqualTo(1);
        assertThat(service.sendFavoriteNewListing(10L, "Dacia Duster", "/sale/55", "fav-55")).isEqualTo(1);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(webPushGateway, times(4)).send(eq(sub), captor.capture());

        List<String> payloads = captor.getAllValues();
        assertThat(objectMapper.readTree(payloads.get(0)).path("notification").path("data").path("url").asText())
                .isEqualTo("/reservations/77");
        assertThat(objectMapper.readTree(payloads.get(1)).path("notification").path("data").path("url").asText())
                .isEqualTo("/reservations/77");
        assertThat(objectMapper.readTree(payloads.get(2)).path("notification").path("data").path("url").asText())
                .isEqualTo("/vehicles?openChatbot=true");
        assertThat(objectMapper.readTree(payloads.get(3)).path("notification").path("data").path("url").asText())
                .isEqualTo("/sale/55");
        assertThat(user.getPushUnreadCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("Abonnement expiré (HTTP 410) est supprimé automatiquement")
    void sendToUser_removesExpiredSubscriptionOn410() {
        User user = createUser(10L, false, 0);
        PushSubscription sub = new PushSubscription(10L, "https://push.example/expired", "p256", "auth");
        sub.setId(5L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(subscriptionRepository.findByUserId(10L)).thenReturn(List.of(sub));
        when(webPushGateway.send(eq(sub), anyString())).thenReturn(410);

        int sent = service.sendChatbotReply(10L, "s1", "Réponse");

        assertThat(sent).isZero();
        verify(subscriptionRepository).delete(sub);
    }

    private User createUser(Long id, boolean optOut, int unread) {
        User user = new User();
        user.setId(id);
        user.setEmail("client@locavite.ma");
        user.setPreferredLanguage(ContractLanguage.FR);
        user.setPushOptOut(optOut);
        user.setPushUnreadCount(unread);
        return user;
    }

    private Reservation createReservation(Long id, User client) {
        Reservation reservation = new Reservation();
        reservation.setId(id);
        reservation.setCode("RES-" + id);
        reservation.setUserId(client.getId());
        reservation.setVehicleId(3L);
        return reservation;
    }
}
