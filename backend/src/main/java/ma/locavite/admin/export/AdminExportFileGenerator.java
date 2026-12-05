package ma.locavite.admin.export;

import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.UnitValue;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class AdminExportFileGenerator {

    public byte[] generate(AdminExportData data, AdminExportFormat format) {
        return switch (format) {
            case CSV -> generateCsv(data);
            case EXCEL -> generateExcel(data);
            case PDF -> generatePdf(data);
        };
    }

    private byte[] generateCsv(AdminExportData data) {
        StringBuilder csv = new StringBuilder("\uFEFF");
        appendCsvRow(csv, data.headers());
        data.rows().forEach(row -> appendCsvRow(csv, row));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private void appendCsvRow(StringBuilder csv, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escapeCsv(values.get(i)));
        }
        csv.append("\r\n");
    }

    private String escapeCsv(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            if (first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r'
                    || (first == '-' && !isNumeric(safe))) {
                safe = "'" + safe;
            }
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private boolean isNumeric(String value) {
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private byte[] generateExcel(AdminExportData data) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Rapport");
            writeExcelRow(sheet, 0, data.headers());
            for (int i = 0; i < data.rows().size(); i++) {
                writeExcelRow(sheet, i + 1, data.rows().get(i));
            }
            for (int column = 0; column < data.headers().size(); column++) {
                sheet.autoSizeColumn(column);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Impossible de générer le fichier Excel", exception);
        }
    }

    private void writeExcelRow(Sheet sheet, int rowIndex, List<String> values) {
        Row row = sheet.createRow(rowIndex);
        for (int column = 0; column < values.size(); column++) {
            row.createCell(column).setCellValue(values.get(column) == null ? "" : values.get(column));
        }
    }

    private byte[] generatePdf(AdminExportData data) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PdfDocument pdf = new PdfDocument(new PdfWriter(output));
            try (Document document = new Document(pdf, PageSize.A4.rotate())) {
                document.add(new Paragraph("LocaVite - Rapport administrateur").setBold().setFontSize(16));
                Table table = new Table(UnitValue.createPercentArray(data.headers().size())).useAllAvailableWidth();
                data.headers().forEach(header -> table.addHeaderCell(new Cell().add(new Paragraph(header).setBold())));
                data.rows().forEach(row -> row.forEach(value -> table.addCell(value == null ? "" : value)));
                document.add(table);
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Impossible de générer le fichier PDF", exception);
        }
    }
}
