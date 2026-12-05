package ma.locavite.admin.export;

import java.util.List;

public record AdminExportData(List<String> headers, List<List<String>> rows) {
    public AdminExportData {
        headers = List.copyOf(headers);
        rows = rows.stream().map(List::copyOf).toList();
    }
}
