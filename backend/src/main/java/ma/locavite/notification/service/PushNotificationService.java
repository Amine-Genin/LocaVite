package ma.locavite.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PushNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PushNotificationService.class);
    private static final String DEFAULT_ICON = "/icons/icon-192x192.png";
    private static final String DEFAULT_BADGE = "/icons/icon-72x72.png";

    private final PushSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final WebPushGateway webPushGateway;
    private final WebPushProperties properties;
    private final ObjectMapper objectMapper;

    public PushNotificationService(
            PushSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            WebPushGateway webPushGateway,
            WebPushProperties properties,
            ObjectMapper objectMapper) {
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.webPushGateway = webPushGateway;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public String getVapidPublicKey() {
        return properties.getVapid().getPublicKey();
    }

    @Transactional
    public PushSubscriptionResponse subscribe(Long userId, PushSubscribeRequest request) {
        String p256dh = request.resolvedP256dh();
        String auth = request.resolvedAuth();
        if (p256dh == null || p256dh.isBlank() || auth == null || auth.isBlank()) {
            throw new IllegalArgumentException("Les clés p256dh et auth sont obligatoires");
        }
        String endpoint = request.endpoint().trim();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable : " + userId));
        if (Boolean.TRUE.equals(user.getPushOptOut())) {
            user.setPushOptOut(Boolean.FALSE);
            userRepository.save(user);
        }

        PushSubscription subscription = subscriptionRepository.findByEndpoint(endpoint)
                .map(existing -> {
                    existing.setUserId(userId);
                    existing.setP256dh(p256dh);
                    existing.setAuth(auth);
                    return existing;
                })
                .orElseGet(() -> new PushSubscription(userId, endpoint, p256dh, auth));

        PushSubscription saved = subscriptionRepository.save(subscription);
        log.info("Abonnement push enregistré [userId={}, subscriptionId={}]", userId, saved.getId());

        return new PushSubscriptionResponse(
                saved.getId(),
                saved.getUserId(),
                saved.getEndpoint(),
                true,
                Boolean.TRUE.equals(user.getPushOptOut()),
                user.getPushUnreadCount()
        );
    }

    @Transactional
    public void unsubscribe(Long userId, String endpoint) {
        if (endpoint != null && !endpoint.isBlank()) {
            subscriptionRepository.deleteByUserIdAndEndpoint(userId, endpoint.trim());
        } else {
            subscriptionRepository.deleteByUserId(userId);
        }
        log.info("Abonnement push supprimé [userId={}]", userId);
    }

    @Transactional
    public PushStatusResponse setOptOut(Long userId, boolean optOut) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable : " + userId));
        user.setPushOptOut(optOut);
        if (optOut) {
            subscriptionRepository.deleteByUserId(userId);
            user.setPushUnreadCount(0);
        }
        userRepository.save(user);
        long count = subscriptionRepository.countByUserId(userId);
        return new PushStatusResponse(
                !optOut && count > 0,
                count,
                optOut,
                user.getPushUnreadCount(),
                getVapidPublicKey()
        );
    }

    @Transactional(readOnly = true)
    public PushStatusResponse getStatus(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable : " + userId));
        long count = subscriptionRepository.countByUserId(userId);
        boolean optOut = Boolean.TRUE.equals(user.getPushOptOut());
        return new PushStatusResponse(
                !optOut && count > 0,
                count,
                optOut,
                user.getPushUnreadCount(),
                getVapidPublicKey()
        );
    }

    @Transactional
    public int resetBadge(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable : " + userId));
        user.setPushUnreadCount(0);
        userRepository.save(user);
        return 0;
    }

    @Transactional
    public int sendToUser(
            Long userId,
            PushNotificationType type,
            String title,
            String body,
            String targetUrl,
            String tag) {
        if (userId == null) {
            return 0;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || Boolean.TRUE.equals(user.getPushOptOut())) {
            log.debug("Notification push ignorée (utilisateur absent ou opt-out) [userId={}, type={}]", userId, type);
            return 0;
        }

        List<PushSubscription> subscriptions = subscriptionRepository.findByUserId(userId);
        if (subscriptions.isEmpty()) {
            log.debug("Aucun abonnement push actif [userId={}, type={}]", userId, type);
            return 0;
        }

        int newBadgeCount = user.getPushUnreadCount() + 1;
        user.setPushUnreadCount(newBadgeCount);
        userRepository.save(user);

        String payload = buildPayload(type, title, body, targetUrl, tag, newBadgeCount);
        int sentCount = 0;

        for (PushSubscription sub : subscriptions) {
            int status = webPushGateway.send(sub, payload);
            if (status >= 200 && status < 300) {
                sentCount++;
            } else if (status == 404 || status == 410) {
                log.info("Suppression d'un abonnement push expiré [subscriptionId={}, status={}]", sub.getId(), status);
                subscriptionRepository.delete(sub);
            }
        }
        return sentCount;
    }

    @Transactional
    public int sendReservationConfirmation(Reservation reservation) {
        if (reservation == null || reservation.getUserId() == null) {
            return 0;
        }
        User client = userRepository.findById(reservation.getUserId()).orElse(null);
        if (client == null) {
            return 0;
        }
        String ref = formatReservationRef(reservation);
        ContractLanguage lang = client.getPreferredLanguage();

        String title = switch (lang) {
            case EN -> "Booking confirmed";
            case AR -> "تم تأكيد الحجز";
            default -> "Réservation confirmée";
        };
        String body = switch (lang) {
            case EN -> "Your booking " + ref + " is confirmed.";
            case AR -> "تم تأكيد حجزك " + ref + ".";
            default -> "Votre réservation " + ref + " est confirmée.";
        };
        return sendToUser(
                client.getId(),
                PushNotificationType.RESERVATION_CONFIRMED,
                title,
                body,
                "/reservations/" + reservation.getId(),
                "reservation-confirmed-" + reservation.getId()
        );
    }

    @Transactional
    public int sendReminderJ1(Reservation reservation) {
        if (reservation == null || reservation.getUserId() == null) {
            return 0;
        }
        User client = userRepository.findById(reservation.getUserId()).orElse(null);
        if (client == null) {
            return 0;
        }
        String ref = formatReservationRef(reservation);
        ContractLanguage lang = client.getPreferredLanguage();

        String title = switch (lang) {
            case EN -> "Rental reminder (Tomorrow)";
            case AR -> "تذكير بالحجز (غداً)";
            default -> "Rappel J-1 : votre location démarre demain";
        };
        String body = switch (lang) {
            case EN -> "Reminder: your rental " + ref + " starts tomorrow.";
            case AR -> "تذكير: يبدأ استئجارك " + ref + " غداً.";
            default -> "Rappel : votre location " + ref + " commence demain.";
        };
        return sendToUser(
                client.getId(),
                PushNotificationType.REMINDER_J1,
                title,
                body,
                "/reservations/" + reservation.getId(),
                "reminder-j1-" + reservation.getId()
        );
    }

    @Transactional
    public int sendRentalEnd(Reservation reservation) {
        if (reservation == null || reservation.getUserId() == null) {
            return 0;
        }
        User client = userRepository.findById(reservation.getUserId()).orElse(null);
        if (client == null) {
            return 0;
        }
        String ref = formatReservationRef(reservation);
        ContractLanguage lang = client.getPreferredLanguage();

        String title = switch (lang) {
            case EN -> "Rental ended";
            case AR -> "نهاية الإيجار";
            default -> "Fin de location";
        };
        String body = switch (lang) {
            case EN -> "Your rental " + ref + " is complete. Thank you for choosing LocaVite!";
            case AR -> "انتهى استئجارك " + ref + ". شكراً لاختيارك LocaVite!";
            default -> "Votre location " + ref + " est terminée. Merci d'avoir choisi LocaVite !";
        };
        return sendToUser(
                client.getId(),
                PushNotificationType.RENTAL_END,
                title,
                body,
                "/reservations/" + reservation.getId(),
                "rental-end-" + reservation.getId()
        );
    }

    @Transactional
    public int sendChatbotReply(Long userId, String sessionId, String replyPreview) {
        if (userId == null) {
            return 0;
        }
        User user = userRepository.findById(userId).orElse(null);
        ContractLanguage lang = user != null ? user.getPreferredLanguage() : ContractLanguage.FR;
        String truncated = truncate(replyPreview, 120);

        String title = switch (lang) {
            case EN -> "New reply from LocaVite Assistant";
            case AR -> "رد جديد من مساعد LocaVite";
            default -> "Réponse de l'assistant LocaVite";
        };
        String body = !truncated.isBlank() ? truncated : switch (lang) {
            case EN -> "You have a new message in the chatbot.";
            case AR -> "لديك رسالة جديدة في المحادثة.";
            default -> "Vous avez reçu une nouvelle réponse dans le chatbot.";
        };
        String tag = "chatbot-reply-" + (sessionId != null ? sessionId : "default");
        return sendToUser(
                userId,
                PushNotificationType.CHATBOT_REPLY,
                title,
                body,
                "/vehicles?openChatbot=true",
                tag
        );
    }

    @Transactional
    public int sendFavoriteNewListing(Long userId, String vehicleLabel, String targetUrl, String tag) {
        if (userId == null) {
            return 0;
        }
        User user = userRepository.findById(userId).orElse(null);
        ContractLanguage lang = user != null ? user.getPreferredLanguage() : ContractLanguage.FR;
        String label = (vehicleLabel != null && !vehicleLabel.isBlank()) ? vehicleLabel : "Véhicule";

        String title = switch (lang) {
            case EN -> "New listing matching your favorites";
            case AR -> "إعلان جديد مطابق لمفضلتك";
            default -> "Nouvelle annonce dans vos favoris";
        };
        String body = switch (lang) {
            case EN -> label + " is now available on LocaVite!";
            case AR -> label + " متاح الآن على LocaVite!";
            default -> label + " vient d'être publié sur LocaVite !";
        };
        return sendToUser(
                userId,
                PushNotificationType.FAVORITE_NEW_LISTING,
                title,
                body,
                targetUrl,
                tag
        );
    }

    String buildPayload(
            PushNotificationType type,
            String title,
            String body,
            String targetUrl,
            String tag,
            int badgeCount) {
        String safeUrl = (targetUrl != null && !targetUrl.isBlank()) ? targetUrl : "/vehicles";

        Map<String, Object> onActionClick = new LinkedHashMap<>();
        onActionClick.put("default", Map.of(
                "operation", "navigateLastFocusedOrOpen",
                "url", safeUrl
        ));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", safeUrl);
        data.put("type", type.name());
        data.put("badgeCount", badgeCount);
        data.put("timestamp", Instant.now().toString());
        data.put("onActionClick", onActionClick);

        Map<String, Object> notification = new LinkedHashMap<>();
        notification.put("title", title);
        notification.put("body", body);
        notification.put("icon", DEFAULT_ICON);
        notification.put("badge", DEFAULT_BADGE);
        notification.put("tag", tag != null ? tag : type.name().toLowerCase());
        notification.put("vibrate", List.of(100, 50, 100));
        notification.put("data", data);

        Map<String, Object> root = Map.of("notification", notification);
        try {
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Impossible de sérialiser le payload WebPush", e);
        }
    }

    private String formatReservationRef(Reservation reservation) {
        if (reservation.getCode() != null && !reservation.getCode().isBlank()) {
            return reservation.getCode();
        }
        return "#" + reservation.getId();
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        return trimmed.substring(0, maxLen - 1) + "…";
    }
}
