package ma.locavite.common.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveDataMaskingConverterTest {

    @Test
    @DisplayName("Masque les JWT Bearer, mots de passe, tokens, secrets et URL credentials dans les logs")
    void shouldMaskSensitiveValuesInLogMessages() {
        String raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig " +
                "password=\"SuperSecret123!\" refreshToken=rt-99887766 " +
                "jdbc:postgresql://locavite:DbPass123@postgres:5432/locavite " +
                "cardNumber=4532123456789012 cvv=842";

        String masked = SensitiveDataMaskingConverter.mask(raw);

        assertThat(masked).doesNotContain("eyJhbGciOiJIUzI1NiJ9");
        assertThat(masked).doesNotContain("SuperSecret123!");
        assertThat(masked).doesNotContain("rt-99887766");
        assertThat(masked).doesNotContain("DbPass123");
        assertThat(masked).doesNotContain("4532123456789012");
        assertThat(masked).doesNotContain("842");
        assertThat(masked).contains("Bearer [REDACTED]");
        assertThat(masked).contains("jdbc:postgresql://locavite:[REDACTED]@postgres:5432/locavite");
    }

    @Test
    @DisplayName("Masque partiellement les adresses email pour la confidentialité des logs")
    void shouldMaskEmailPartially() {
        assertThat(SensitiveDataMaskingConverter.maskEmail("fatima.alaoui@example.com"))
                .isEqualTo("f***@example.com");
        assertThat(SensitiveDataMaskingConverter.maskEmail("a@b.ma")).isEqualTo("***");
        assertThat(SensitiveDataMaskingConverter.maskEmail(null)).isEqualTo("[empty]");
    }
}
