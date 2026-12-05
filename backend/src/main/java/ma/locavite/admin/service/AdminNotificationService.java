package ma.locavite.admin.service;

import ma.locavite.admin.domain.AdminNotification;
import ma.locavite.admin.domain.AdminNotificationSettings;
import ma.locavite.admin.domain.AdminNotificationType;
import ma.locavite.admin.dto.AdminNotificationResponse;
import ma.locavite.admin.dto.AdminNotificationSettingsRequest;
import ma.locavite.admin.dto.AdminNotificationSettingsResponse;
import ma.locavite.admin.repository.AdminNotificationRepository;
import ma.locavite.admin.repository.AdminNotificationSettingsRepository;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.service.SmsService;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminNotificationService {

    private static final Logger log = LoggerFactory.getLogger(AdminNotificationService.class);

    private final AdminNotificationRepository notificationRepository;
    private final AdminNotificationSettingsRepository settingsRepository;
    private final UserRepository userRepository;
    private final JavaMailSender mailSender;
    private final SmsService smsService;

    public AdminNotificationService(
            AdminNotificationRepository notificationRepository,
            AdminNotificationSettingsRepository settingsRepository,
            UserRepository userRepository,
            JavaMailSender mailSender,
            SmsService smsService) {
        this.notificationRepository = notificationRepository;
        this.settingsRepository = settingsRepository;
        this.userRepository = userRepository;
        this.mailSender = mailSender;
        this.smsService = smsService;
    }

    @Transactional(readOnly = true)
    public Page<AdminNotificationResponse> list(Long adminId, Pageable pageable) {
        return notificationRepository.findByAdminIdOrderByCreatedAtDesc(adminId, pageable)
                .map(AdminNotificationResponse::from);
    }

    @Transactional
    public AdminNotificationResponse markRead(Long adminId, Long notificationId) {
        AdminNotification notification = notificationRepository.findByIdAndAdminId(notificationId, adminId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable"));
        notification.setLu(true);
        return AdminNotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional
    public int markAllRead(Long adminId) {
        return notificationRepository.markAllRead(adminId);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long adminId) {
        return notificationRepository.countByAdminIdAndLuFalse(adminId);
    }

    @Transactional(readOnly = true)
    public AdminNotificationSettingsResponse getSettings(Long adminId) {
        return settingsRepository.findByAdminId(adminId)
                .map(AdminNotificationSettingsResponse::from)
                .orElseGet(AdminNotificationSettingsResponse::defaults);
    }

    @Transactional
    public AdminNotificationSettingsResponse updateSettings(
            Long adminId,
            AdminNotificationSettingsRequest request) {
        AdminNotificationSettings settings = settingsRepository.findByAdminId(adminId)
                .orElseGet(() -> new AdminNotificationSettings(adminId, true, true));
        settings.setEmailEnabled(request.emailEnabled());
        settings.setSmsEnabled(request.smsEnabled());
        return AdminNotificationSettingsResponse.from(settingsRepository.save(settings));
    }

    public void notifyAdmins(AdminNotificationType type, String titre, String message, String link) {
        for (User admin : userRepository.findActiveAdmins()) {
            try {
                notificationRepository.save(new AdminNotification(admin.getId(), type.name(), titre, message, link));
            } catch (DataAccessException exception) {
                log.error("Enregistrement de notification impossible [adminId={}, type={}]: {}",
                        admin.getId(), type, exception.getMessage(), exception);
                continue;
            }
            AdminNotificationSettings settings = settingsRepository.findByAdminId(admin.getId())
                    .orElseGet(() -> new AdminNotificationSettings(admin.getId(), true, true));
            if (settings.isEmailEnabled()) {
                sendEmail(admin, titre, message, link);
            }
            if (settings.isSmsEnabled()) {
                sendSms(admin, type, titre, message);
            }
        }
    }

    private void sendEmail(User admin, String titre, String message, String link) {
        if (admin.getEmail() == null || admin.getEmail().isBlank()) {
            log.warn("E-mail administrateur manquant pour la notification [adminId={}]", admin.getId());
            return;
        }
        try {
            SimpleMailMessage email = new SimpleMailMessage();
            email.setFrom("noreply@locavite.ma");
            email.setTo(admin.getEmail());
            email.setSubject("[LocaVite] " + titre);
            email.setText(message + (link == null || link.isBlank() ? "" : "\n\nOuvrir : " + link));
            mailSender.send(email);
        } catch (RuntimeException exception) {
            log.error("Échec d'envoi e-mail de notification [adminId={}, type={}]: {}",
                    admin.getId(), titre, exception.getMessage(), exception);
        }
    }

    private void sendSms(User admin, AdminNotificationType type, String titre, String message) {
        if (admin.getTelephone() == null || admin.getTelephone().isBlank()) {
            log.warn("Téléphone administrateur manquant pour la notification [adminId={}]", admin.getId());
            return;
        }
        try {
            smsService.sendSms(null, admin.getId(), admin.getTelephone(),
                    titre + " : " + message, NotificationType.ADMIN_EVENT);
        } catch (RuntimeException exception) {
            log.error("Échec d'envoi SMS de notification [adminId={}, type={}]: {}",
                    admin.getId(), type, exception.getMessage(), exception);
        }
    }
}
