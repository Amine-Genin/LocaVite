package ma.locavite.admin.repository;

import ma.locavite.admin.domain.AdminNotificationSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdminNotificationSettingsRepository extends JpaRepository<AdminNotificationSettings, Long> {
    Optional<AdminNotificationSettings> findByAdminId(Long adminId);
}
