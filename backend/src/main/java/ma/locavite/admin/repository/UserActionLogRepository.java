package ma.locavite.admin.repository;

import ma.locavite.admin.domain.UserActionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserActionLogRepository extends JpaRepository<UserActionLog, Long> {
    List<UserActionLog> findByUserIdOrderByTimestampDesc(Long userId);
}
