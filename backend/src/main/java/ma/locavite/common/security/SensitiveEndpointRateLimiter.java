package ma.locavite.common.security;

import ma.locavite.auth.config.SecurityHardeningProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Rate limiter distribué (Redis avec repli mémoire par fenêtre glissante)
 * protégeant les endpoints sensibles d'authentification et de paiement.
 */
@Service
public class SensitiveEndpointRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(SensitiveEndpointRateLimiter.class);
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final String REDIS_PREFIX = "security:ratelimit:";

    public record RateLimitDecision(boolean allowed, int limit, int remaining, long retryAfterSeconds) {
    }

    private final SecurityHardeningProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final ConcurrentHashMap<String, Deque<Long>> localBuckets = new ConcurrentHashMap<>();

    public SensitiveEndpointRateLimiter(SecurityHardeningProperties properties) {
        this(properties, null);
    }

    @Autowired
    public SensitiveEndpointRateLimiter(
            SecurityHardeningProperties properties,
            @Nullable StringRedisTemplate redisTemplate) {
        this.properties = properties;
        this.redisTemplate = redisTemplate;
    }

    public RateLimitDecision tryConsume(String scope, String clientIp) {
        int maxRequests = resolveLimit(scope);
        if (!properties.getRateLimit().isEnabled()) {
            return new RateLimitDecision(true, maxRequests, maxRequests, 0L);
        }

        String normalizedIp = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        String bucketKey = scope + ":" + normalizedIp;

        if (redisTemplate != null) {
            try {
                String redisKey = REDIS_PREFIX + bucketKey;
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null) {
                    if (count == 1L) {
                        redisTemplate.expire(redisKey, WINDOW);
                    }
                    int remaining = Math.max(0, maxRequests - count.intValue());
                    boolean allowed = count <= maxRequests;
                    return new RateLimitDecision(allowed, maxRequests, remaining, allowed ? 0L : WINDOW.toSeconds());
                }
            } catch (Exception e) {
                log.debug("Redis indisponible pour le rate limiting [scope={}], repli local : {}", scope, e.getMessage());
            }
        }

        return tryConsumeLocal(bucketKey, maxRequests);
    }

    private RateLimitDecision tryConsumeLocal(String bucketKey, int maxRequests) {
        long now = Instant.now().toEpochMilli();
        long windowStart = now - WINDOW.toMillis();

        Deque<Long> timestamps = localBuckets.computeIfAbsent(bucketKey, k -> new ConcurrentLinkedDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= windowStart) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                return new RateLimitDecision(false, maxRequests, 0, WINDOW.toSeconds());
            }
            timestamps.addLast(now);
            int remaining = Math.max(0, maxRequests - timestamps.size());
            return new RateLimitDecision(true, maxRequests, remaining, 0L);
        }
    }

    private int resolveLimit(String scope) {
        return switch (scope) {
            case "auth" -> Math.max(1, properties.getRateLimit().getAuthMaxRequestsPerMinute());
            case "payment" -> Math.max(1, properties.getRateLimit().getPaymentMaxRequestsPerMinute());
            default -> 20;
        };
    }

    public void reset() {
        localBuckets.clear();
    }
}
