package ma.locavite.payment.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;

@Service
public class InvoiceDownloadLinkService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] secret;
    private final String publicApiBaseUrl;
    private final long ttlSeconds;

    public InvoiceDownloadLinkService(
            @Value("${security.jwt.secret}") String secret,
            @Value("${locavite.api.public-base-url:http://localhost:8082}") String publicApiBaseUrl,
            @Value("${locavite.invoice-link-ttl-seconds:86400}") long ttlSeconds) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("La clé de signature des liens de facture est requise");
        }
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("La durée de validité des liens de facture doit être positive");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.publicApiBaseUrl = publicApiBaseUrl.replaceAll("/+$", "");
        this.ttlSeconds = ttlSeconds;
    }

    public String createDownloadUrl(Long paymentId) {
        if (paymentId == null || paymentId <= 0) {
            throw new IllegalArgumentException("Un identifiant de paiement valide est requis");
        }
        long expiresAt = Instant.now().plusSeconds(ttlSeconds).getEpochSecond();
        String signature = sign(paymentId, expiresAt);
        return publicApiBaseUrl + "/api/public/invoices/" + paymentId
                + "?expires=" + expiresAt + "&token=" + signature;
    }

    public boolean isValid(Long paymentId, long expiresAt, String token) {
        if (paymentId == null || paymentId <= 0 || token == null || token.isBlank()) {
            return false;
        }
        long now = Instant.now().getEpochSecond();
        if (expiresAt <= now || expiresAt > now + ttlSeconds) {
            return false;
        }
        byte[] expected = sign(paymentId, expiresAt).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = token.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    private String sign(Long paymentId, long expiresAt) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            byte[] signature = mac.doFinal((paymentId + ":" + expiresAt).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("HMAC-SHA256 n'est pas disponible", exception);
        } catch (java.security.InvalidKeyException exception) {
            throw new IllegalStateException("La clé de signature des liens de facture est invalide", exception);
        }
    }
}
