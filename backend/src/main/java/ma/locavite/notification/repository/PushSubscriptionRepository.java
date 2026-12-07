package ma.locavite.notification.repository;

import ma.locavite.notification.domain.PushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {

    List<PushSubscription> findByUserId(Long userId);

    Optional<PushSubscription> findByEndpoint(String endpoint);

    long countByUserId(Long userId);

    void deleteByUserIdAndEndpoint(Long userId, String endpoint);

    void deleteByUserId(Long userId);

    void deleteByEndpoint(String endpoint);
}
