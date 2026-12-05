package ma.locavite.admin.controller;

import jakarta.validation.Valid;
import ma.locavite.admin.dto.AdminNotificationResponse;
import ma.locavite.admin.dto.AdminNotificationSettingsRequest;
import ma.locavite.admin.dto.AdminNotificationSettingsResponse;
import ma.locavite.admin.dto.UnreadNotificationCountResponse;
import ma.locavite.admin.service.AdminNotificationService;
import ma.locavite.auth.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/notifications")
@PreAuthorize("hasRole('ADMIN')")
public class AdminNotificationController {

    private final AdminNotificationService notificationService;

    public AdminNotificationController(AdminNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<Page<AdminNotificationResponse>> list(
            @AuthenticationPrincipal User admin,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(notificationService.list(admin.getId(), pageable));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadNotificationCountResponse> unreadCount(@AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(new UnreadNotificationCountResponse(notificationService.unreadCount(admin.getId())));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<AdminNotificationResponse> markRead(
            @AuthenticationPrincipal User admin,
            @PathVariable Long id) {
        return ResponseEntity.ok(notificationService.markRead(admin.getId(), id));
    }

    @PutMapping("/read-all")
    public ResponseEntity<Integer> markAllRead(@AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(notificationService.markAllRead(admin.getId()));
    }

    @GetMapping("/preferences")
    public ResponseEntity<AdminNotificationSettingsResponse> getSettings(@AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(notificationService.getSettings(admin.getId()));
    }

    @PutMapping("/preferences")
    public ResponseEntity<AdminNotificationSettingsResponse> updateSettings(
            @AuthenticationPrincipal User admin,
            @Valid @RequestBody AdminNotificationSettingsRequest request) {
        return ResponseEntity.ok(notificationService.updateSettings(admin.getId(), request));
    }
}
