package ma.locavite.recommendation.service;

import ma.locavite.common.config.RedisConfig;
import ma.locavite.reservation.event.ReservationCancelledEvent;
import ma.locavite.reservation.event.ReservationCompletedEvent;
import ma.locavite.reservation.event.ReservationConfirmedEvent;
import ma.locavite.reservation.event.ReservationRequestedEvent;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RecommendationCacheInvalidator {

    private final CacheManager cacheManager;

    public RecommendationCacheInvalidator(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReservationRequested(ReservationRequestedEvent event) {
        clearRecommendations();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReservationConfirmed(ReservationConfirmedEvent event) {
        clearRecommendations();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReservationCompleted(ReservationCompletedEvent event) {
        clearRecommendations();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReservationCancelled(ReservationCancelledEvent event) {
        clearRecommendations();
    }

    private void clearRecommendations() {
        Cache cache = cacheManager.getCache(RedisConfig.CACHE_VEHICLE_RECOMMENDATIONS);
        if (cache != null) {
            cache.clear();
        }
    }
}
