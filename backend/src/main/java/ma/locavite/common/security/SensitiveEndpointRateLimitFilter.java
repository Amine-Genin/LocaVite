package ma.locavite.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.locavite.auth.config.SecurityHardeningProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * Filtre de rate limiting pour les endpoints sensibles d'authentification et de paiement.
 * L'endpoint /api/payments/cmi/webhook conserve son filtre dédié plus strict (CmiWebhookFilter).
 */
@Component
public class SensitiveEndpointRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SensitiveEndpointRateLimitFilter.class);

    private final SensitiveEndpointRateLimiter rateLimiter;
    private final SecurityHardeningProperties properties;

    public SensitiveEndpointRateLimitFilter(
            SensitiveEndpointRateLimiter rateLimiter,
            SecurityHardeningProperties properties) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (!properties.getRateLimit().isEnabled()) {
            return true;
        }
        String uri = request.getRequestURI();
        if (uri == null || HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        if ("/api/auth/csrf".equals(uri)) {
            return true;
        }
        if (uri.startsWith("/api/payments/cmi/webhook")) {
            return true;
        }
        return !(uri.startsWith("/api/auth/") || uri.startsWith("/api/payments/"));
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String uri = request.getRequestURI();
        String scope = uri.startsWith("/api/auth/") ? "auth" : "payment";
        String clientIp = resolveClientIp(request);

        SensitiveEndpointRateLimiter.RateLimitDecision decision = rateLimiter.tryConsume(scope, clientIp);
        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            log.warn("SECURITY_RATE_LIMIT [scope={}] ip={} uri={}", scope, clientIp, uri);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(String.format(
                    "{\"timestamp\":\"%s\",\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Trop de requêtes sur un endpoint sensible. Réessayez plus tard.\"}",
                    LocalDateTime.now()));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int commaIdx = forwarded.indexOf(',');
            return (commaIdx > 0 ? forwarded.substring(0, commaIdx) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
