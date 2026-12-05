package ma.locavite.admin.export;

import java.util.Arrays;
import java.util.Locale;

public enum AdminExportType {
    FLEET("fleet"),
    RESERVATIONS("reservations"),
    PAYMENTS("payments"),
    CLIENTS("clients"),
    SALES("sales"),
    MAINTENANCE("maintenance"),
    STATISTICS("statistics");

    private final String slug;

    AdminExportType(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }

    public static AdminExportType fromPath(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if ("flotte".equals(normalized)) {
            return FLEET;
        }
        if ("stats".equals(normalized)) {
            return STATISTICS;
        }
        return Arrays.stream(values())
                .filter(type -> type.slug.equals(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Type d'export non supporté : " + value));
    }
}
