package ma.locavite.admin.export;

import java.util.Locale;

public enum AdminExportFormat {
    CSV("csv", "text/csv;charset=UTF-8"),
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PDF("pdf", "application/pdf");

    private final String extension;
    private final String contentType;

    AdminExportFormat(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }

    public static AdminExportFormat fromQuery(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "csv" -> CSV;
            case "excel", "xlsx" -> EXCEL;
            case "pdf" -> PDF;
            default -> throw new IllegalArgumentException("Format non supporté (csv, excel, pdf) : " + value);
        };
    }
}
