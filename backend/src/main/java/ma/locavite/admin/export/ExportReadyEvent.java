package ma.locavite.admin.export;

public record ExportReadyEvent(Long adminId, String email, String filename, String downloadUrl) {
}
