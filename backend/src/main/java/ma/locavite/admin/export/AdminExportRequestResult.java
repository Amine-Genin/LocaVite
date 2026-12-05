package ma.locavite.admin.export;

public record AdminExportRequestResult(
        boolean asynchronous,
        byte[] content,
        String filename,
        String contentType,
        AdminExportJobResponse job
) {
    public static AdminExportRequestResult immediate(byte[] content, String filename, String contentType) {
        return new AdminExportRequestResult(false, content, filename, contentType, null);
    }

    public static AdminExportRequestResult queued(AdminExportJobResponse job) {
        return new AdminExportRequestResult(true, null, null, null, job);
    }
}
