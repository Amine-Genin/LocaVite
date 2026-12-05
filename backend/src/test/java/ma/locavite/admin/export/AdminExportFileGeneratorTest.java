package ma.locavite.admin.export;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AdminExportFileGeneratorTest {

    private final AdminExportFileGenerator generator = new AdminExportFileGenerator();
    private final AdminExportData data = new AdminExportData(
            List.of("client", "notes"),
            List.of(List.of("Ayoub", "=1+1"))
    );

    @Test
    void generatesCsvWithEscapingAndFormulaProtection() {
        byte[] content = generator.generate(data, AdminExportFormat.CSV);
        String csv = new String(content, StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF\"client\",\"notes\"");
        assertThat(csv).contains("\"Ayoub\",\"'=1+1\"");
    }

    @Test
    void generatesReadableExcelWorkbook() throws Exception {
        byte[] content = generator.generate(data, AdminExportFormat.EXCEL);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            assertThat(workbook.getSheet("Rapport").getRow(0).getCell(0).getStringCellValue()).isEqualTo("client");
            assertThat(workbook.getSheet("Rapport").getRow(1).getCell(1).getStringCellValue()).isEqualTo("=1+1");
        }
    }

    @Test
    void generatesReadablePdfDocument() throws Exception {
        byte[] content = generator.generate(data, AdminExportFormat.PDF);

        assertThat(new String(content, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(content)))) {
            assertThat(pdf.getNumberOfPages()).isPositive();
        }
    }
}
