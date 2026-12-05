package ma.locavite.admin.repository;

import ma.locavite.admin.domain.AdminNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {

    Page<AdminNotification> findByAdminIdOrderByCreatedAtDesc(Long adminId, Pageable pageable);

    long countByAdminIdAndLuFalse(Long adminId);

    java.util.Optional<AdminNotification> findByIdAndAdminId(Long id, Long adminId);

    @Modifying
    @Query("UPDATE AdminNotification n SET n.lu = true WHERE n.adminId = :adminId AND n.lu = false")
    int markAllRead(@Param("adminId") Long adminId);
}
