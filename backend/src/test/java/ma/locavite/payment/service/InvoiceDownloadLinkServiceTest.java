package ma.locavite.payment.service;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvoiceDownloadLinkServiceTest {

    private final InvoiceDownloadLinkService linkService =
            new InvoiceDownloadLinkService("test-secret-key", "https://api.example.test/", 3600);

    @Test
    void createsVerifiableSignedLinkAndRejectsTamperedPaymentId() {
        URI uri = URI.create(linkService.createDownloadUrl(42L));
        String[] params = uri.getRawQuery().split("&");
        long expires = Long.parseLong(params[0].substring("expires=".length()));
        String token = params[1].substring("token=".length());

        assertThat(uri.getPath()).isEqualTo("/api/public/invoices/42");
        assertThat(linkService.isValid(42L, expires, token)).isTrue();
        assertThat(linkService.isValid(43L, expires, token)).isFalse();
    }

    @Test
    void rejectsExpiredTokenAndInvalidPaymentId() {
        assertThat(linkService.isValid(42L, Instant.now().minusSeconds(1).getEpochSecond(), "token")).isFalse();
        assertThatThrownBy(() -> linkService.createDownloadUrl(0L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
