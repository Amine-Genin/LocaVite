package ma.locavite.admin.service;

import ma.locavite.admin.domain.AdminNotification;
import ma.locavite.admin.domain.AdminNotificationSettings;
import ma.locavite.admin.domain.AdminNotificationType;
import ma.locavite.admin.repository.AdminNotificationRepository;
import ma.locavite.admin.repository.AdminNotificationSettingsRepository;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.service.SmsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class AdminNotificationServiceTest {

    private AdminNotificationRepository notificationRepository;
    private AdminNotificationSettingsRepository settingsRepository;
    private UserRepository userRepository;
    private JavaMailSender mailSender;
    private SmsService smsService;
    private AdminNotificationService service;

    @BeforeEach
    void setUp() {
        notificationRepository = mock(AdminNotificationRepository.class);
        settingsRepository = mock(AdminNotificationSettingsRepository.class);
        userRepository = mock(UserRepository.class);
        mailSender = mock(JavaMailSender.class);
        smsService = mock(SmsService.class);
        service = new AdminNotificationService(
                notificationRepository, settingsRepository, userRepository, mailSender, smsService);
    }

    @Test
    void notifyAdminsPersistsAndSendsThroughDefaultChannels() {
        User admin = admin();
        when(userRepository.findActiveAdmins()).thenReturn(List.of(admin));
        when(settingsRepository.findByAdminId(admin.getId())).thenReturn(Optional.empty());

        service.notifyAdmins(AdminNotificationType.RESERVATION_CREATED, "Nouvelle réservation",
                "Réservation LV-1 reçue.", "/admin/reservations");

        verify(notificationRepository).save(any(AdminNotification.class));
        verify(mailSender).send(any(SimpleMailMessage.class));
        verify(smsService).sendSms(isNull(), eq(admin.getId()), eq(admin.getTelephone()),
                contains("Nouvelle réservation"), eq(NotificationType.ADMIN_EVENT));
    }

    @Test
    void notifyAdminsRespectsSavedChannelSettings() {
        User admin = admin();
        when(userRepository.findActiveAdmins()).thenReturn(List.of(admin));
        when(settingsRepository.findByAdminId(admin.getId()))
                .thenReturn(Optional.of(new AdminNotificationSettings(admin.getId(), false, true)));

        service.notifyAdmins(AdminNotificationType.PAYMENT_SUCCEEDED, "Nouveau paiement",
                "Paiement PAY-1 reçu.", "/admin/payments");

        verify(notificationRepository).save(any(AdminNotification.class));
        verifyNoInteractions(mailSender);
        verify(smsService).sendSms(isNull(), eq(admin.getId()), anyString(),
                contains("Nouveau paiement"), eq(NotificationType.ADMIN_EVENT));
    }

    @Test
    void markReadOnlyLoadsNotificationBelongingToCurrentAdmin() {
        AdminNotification notification = new AdminNotification(
                7L, AdminNotificationType.RESERVATION_CREATED.name(), "Titre", "Message", "/admin/reservations");
        when(notificationRepository.findByIdAndAdminId(5L, 7L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);

        var response = service.markRead(7L, 5L);

        assertThat(response.lu()).isTrue();
        verify(notificationRepository).findByIdAndAdminId(5L, 7L);
    }

    @Test
    void markReadReturnsNotFoundForAnotherAdminsNotification() {
        when(notificationRepository.findByIdAndAdminId(5L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(7L, 5L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting("statusCode")
                .isEqualTo(HttpStatus.NOT_FOUND);
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void unreadCountIsScopedToCurrentAdmin() {
        when(notificationRepository.countByAdminIdAndLuFalse(7L)).thenReturn(3L);

        assertThat(service.unreadCount(7L)).isEqualTo(3L);
        verify(notificationRepository).countByAdminIdAndLuFalse(7L);
    }

    @Test
    void listIsScopedToCurrentAdmin() {
        when(notificationRepository.findByAdminIdOrderByCreatedAtDesc(eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of()));

        service.list(7L, PageRequest.of(0, 20));

        verify(notificationRepository).findByAdminIdOrderByCreatedAtDesc(eq(7L), any());
    }

    private User admin() {
        return User.builder()
                .id(7L)
                .email("admin@locavite.ma")
                .telephone("+212600000001")
                .build();
    }
}
