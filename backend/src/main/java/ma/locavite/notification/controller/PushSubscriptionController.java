package ma.locavite.notification.controller;

import jakarta.validation.Valid;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.dto.PushOptOutRequest;
import ma.locavite.notification.dto.PushStatusResponse;
import ma.locavite.notification.dto.PushSubscribeRequest;
import ma.locavite.notification.dto.PushSubscriptionResponse;
import ma.locavite.notification.service.PushNotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/push")
public class PushSubscriptionController {

    private final PushNotificationService pushNotificationService;
    private final UserRepository userRepository;

    public PushSubscriptionController(
            PushNotificationService pushNotificationService,
            UserRepository userRepository) {
        this.pushNotificationService = pushNotificationService;
        this.userRepository = userRepository;
    }

    @GetMapping("/vapid-public-key")
    public ResponseEntity<Map<String, String>> getVapidPublicKey() {
        return ResponseEntity.ok(Map.of("publicKey", pushNotificationService.getVapidPublicKey()));
    }

    @PostMapping("/subscribe")
    public ResponseEntity<PushSubscriptionResponse> subscribe(
            @AuthenticationPrincipal User principal,
            Authentication authentication,
            @Valid @RequestBody PushSubscribeRequest request) {
        Long userId = resolveUserId(principal, authentication);
        PushSubscriptionResponse response = pushNotificationService.subscribe(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/subscribe")
    public ResponseEntity<Void> unsubscribe(
            @AuthenticationPrincipal User principal,
            Authentication authentication,
            @RequestParam(required = false) String endpoint) {
        Long userId = resolveUserId(principal, authentication);
        pushNotificationService.unsubscribe(userId, endpoint);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/status")
    public ResponseEntity<PushStatusResponse> getStatus(
            @AuthenticationPrincipal User principal,
            Authentication authentication) {
        Long userId = resolveUserId(principal, authentication);
        return ResponseEntity.ok(pushNotificationService.getStatus(userId));
    }

    @PutMapping("/opt-out")
    public ResponseEntity<PushStatusResponse> updateOptOut(
            @AuthenticationPrincipal User principal,
            Authentication authentication,
            @RequestBody PushOptOutRequest request) {
        Long userId = resolveUserId(principal, authentication);
        return ResponseEntity.ok(pushNotificationService.setOptOut(userId, request.optOut()));
    }

    @PostMapping("/badge/reset")
    public ResponseEntity<Map<String, Integer>> resetBadge(
            @AuthenticationPrincipal User principal,
            Authentication authentication) {
        Long userId = resolveUserId(principal, authentication);
        int unread = pushNotificationService.resetBadge(userId);
        return ResponseEntity.ok(Map.of("unreadCount", unread));
    }

    private Long resolveUserId(User principal, Authentication authentication) {
        if (principal != null && principal.getId() != null) {
            return principal.getId();
        }
        if (authentication != null && authentication.getName() != null) {
            return userRepository.findByEmail(authentication.getName())
                    .map(User::getId)
                    .orElseThrow(() -> new AccessDeniedException("Utilisateur non authentifié"));
        }
        throw new AccessDeniedException("Utilisateur non authentifié");
    }
}
