package ma.locavite.common.logging;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.regex.Pattern;

/**
 * Convertisseur Logback masquant automatiquement les données sensibles
 * (JWT Bearer, mots de passe, clés secrètes, refresh tokens, PAN/CVV et identifiants d'URL)
 * avant écriture dans les journaux applicatifs.
 */
public class SensitiveDataMaskingConverter extends MessageConverter {

    private static final Pattern BEARER_PATTERN =
            Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern KEY_VALUE_SECRET_PATTERN =
            Pattern.compile("(?i)(\"?(?:password|motDePasse|secret|secretKey|secret_key|storeKey|store_key|apiKey|api_key|refreshToken|refresh_token|accessToken|access_token|jwtSecret|token|authorization|cvv|cvc|cavv|pan|cardNumber|card_number)\"?\\s*[:=]\\s*\"?)(?!Bearer\\b)[^\",}\\s]+");
    private static final Pattern URL_CREDENTIALS_PATTERN =
            Pattern.compile("([a-zA-Z][a-zA-Z0-9+.-]*://[^/:\\s]+:)[^@\\s]+(@)");
    private static final Pattern PAN_PATTERN =
            Pattern.compile("\\b\\d{13,19}\\b");

    @Override
    public String convert(ILoggingEvent event) {
        return mask(super.convert(event));
    }

    public static String mask(String message) {
        if (message == null || message.isEmpty()) {
            return message;
        }
        String masked = BEARER_PATTERN.matcher(message).replaceAll("$1[REDACTED]");
        masked = KEY_VALUE_SECRET_PATTERN.matcher(masked).replaceAll("$1[REDACTED]");
        masked = URL_CREDENTIALS_PATTERN.matcher(masked).replaceAll("$1[REDACTED]$2");
        masked = PAN_PATTERN.matcher(masked).replaceAll("[REDACTED_PAN]");
        return masked;
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "[empty]";
        }
        int atIndex = email.indexOf('@');
        if (atIndex <= 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(atIndex);
    }
}
