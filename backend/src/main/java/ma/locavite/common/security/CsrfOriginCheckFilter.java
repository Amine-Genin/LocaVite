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
import java.net.URI;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Défense CSRF en profondeur : vérifie la cohérence des en-têtes Origin / Referer
 * sur toutes les requêtes modifiant l'état (POST, PUT, PATCH, DELETE), y compris
 * lorsque l'authentification repose sur un JWT transmis dans l'en-tête Authorization.
 */
@Component
public class CsrfOriginCheckFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(CsrfOriginCheckFilter.class);
    private static final Set<String> SAFE_METHODS = Set.of(
            HttpMethod.GET.name(),
            HttpMethod.HEAD.name(),
            HttpMethod.OPTIONS.name(),
            HttpMethod.TRACE.name()
    );

    private final SecurityHardeningProperties properties;

    public CsrfOriginCheckFilter(SecurityHardeningProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (!properties.getCsrf().isEnabled() || !properties.getCsrf().isOriginCheckEnabled()) {
            return true;
        }
        String method = request.getMethod();
        if (method == null || SAFE_METHODS.contains(method.toUpperCase())) {
            return true;
        }
        String uri = request.getRequestURI();
        return uri != null && (uri.endsWith("/api/payments/cmi/webhook") || uri.endsWith("/api/payments/cmi/callback"));
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String originHeader = request.getHeader("Origin");
        String candidateOrigin = extractOrigin(originHeader);
        if (candidateOrigin == null) {
            String refererHeader = request.getHeader("Referer");
            candidateOrigin = extractOrigin(refererHeader);
        }

        if (candidateOrigin != null && !isAllowedOrigin(candidateOrigin, request)) {
            log.warn("SECURITY_CSRF_ORIGIN_BLOCKED method={} uri={} origin={}",
                    request.getMethod(), request.getRequestURI(), candidateOrigin);
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(String.format(
                    "{\"timestamp\":\"%s\",\"status\":403,\"error\":\"Forbidden\",\"message\":\"Requête cross-origin non autorisée (protection CSRF)\"}",
                    LocalDateTime.now()));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isAllowedOrigin(String origin, HttpServletRequest request) {
        if (properties.getCors().getAllowedOrigins().stream().anyMatch(allowed -> allowed.equalsIgnoreCase(origin))) {
            return true;
        }
        String serverHost = request.getServerName();
        if (serverHost == null || serverHost.isBlank()) {
            return false;
        }
        String sameOriginSchemeHost = request.getScheme() + "://" + serverHost;
        int port = request.getServerPort();
        String sameOriginWithPort = sameOriginSchemeHost + ":" + port;
        return origin.equalsIgnoreCase(sameOriginSchemeHost) || origin.equalsIgnoreCase(sameOriginWithPort);
    }

    private static String extractOrigin(String rawHeader) {
        if (rawHeader == null || rawHeader.isBlank() || "null".equalsIgnoreCase(rawHeader.trim())) {
            return null;
        }
        try {
            URI uri = URI.create(rawHeader.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            int port = uri.getPort();
            return port > 0
                    ? uri.getScheme() + "://" + uri.getHost() + ":" + port
                    : uri.getScheme() + "://" + uri.getHost();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
