package ma.locavite.audit.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditLogFiltersTest {
    @Test
    void normalizesOptionalTextFilters() {
        AuditLogFilters filters = new AuditLogFilters(
                8L, " USER_ROLE_CHANGE ", " ", " 42 ", null, null);

        assertThat(filters.action()).isEqualTo("USER_ROLE_CHANGE");
        assertThat(filters.entity()).isNull();
        assertThat(filters.entityId()).isEqualTo("42");
    }

    @Test
    void rejectsAnInvertedTimeRange() {
        assertThatThrownBy(() -> new AuditLogFilters(
                null, null, null, null,
                Instant.parse("2025-02-02T00:00:00Z"),
                Instant.parse("2025-02-01T00:00:00Z")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
