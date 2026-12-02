package ma.locavite.admin.service;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import ma.locavite.admin.dto.stats.CategoryRevenueItem;
import ma.locavite.admin.dto.stats.CustomerStatsResponse;
import ma.locavite.admin.dto.stats.OccupancyStatsResponse;
import ma.locavite.admin.dto.stats.ReservationStatsResponse;
import ma.locavite.admin.dto.stats.RevenuePeriodPoint;
import ma.locavite.admin.dto.stats.RevenueStatsResponse;
import ma.locavite.admin.dto.stats.SalesStatsResponse;
import ma.locavite.admin.dto.stats.SeasonalityComparison;
import ma.locavite.admin.dto.stats.TopCustomerStats;
import ma.locavite.admin.dto.stats.TopVehicleStats;
import ma.locavite.admin.dto.stats.VehicleOccupancyItem;
import ma.locavite.admin.dto.stats.VehicleRevenueItem;
import ma.locavite.admin.service.StatisticsExportService.ExportedReport;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class StatisticsExportServiceTest {

    @Mock
    private StatisticsService statisticsService;

    @InjectMocks
    private StatisticsExportService exportService;

    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = LocalDate.of(2026, 1, 31);

    @BeforeEach
    void setUp() {
        SeasonalityComparison season = new SeasonalityComparison(
                new BigDecimal("15000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("5000.00"),
                50.0
        );

        lenient().when(statisticsService.getRevenueStats(any(), any(), anyString())).thenReturn(
                new RevenueStatsResponse(
                        from, to, "day",
                        new BigDecimal("15000.00"), 10L,
                        List.of(new RevenuePeriodPoint("2026-01-10", new BigDecimal("15000.00"), 10L)),
                        List.of(new VehicleRevenueItem(1L, "Dacia Logan (2023)", "Citadine", new BigDecimal("15000.00"), 10L)),
                        List.of(new CategoryRevenueItem(1L, "Citadine", new BigDecimal("15000.00"), 10L)),
                        season
                )
        );
        lenient().when(statisticsService.getReservationStats(any(), any())).thenReturn(
                new ReservationStatsResponse(from, to, 12L, 2L, 16.67, 4.5, Map.of("COMPLETED", 10L, "CANCELLED", 2L), season)
        );
        lenient().when(statisticsService.getTopVehicles(anyInt())).thenReturn(
                List.of(new TopVehicleStats(1L, "Dacia", "Logan", 2023, "Citadine", "Casablanca", 10L, new BigDecimal("15000.00")))
        );
        lenient().when(statisticsService.getTopCustomers(anyInt())).thenReturn(
                new CustomerStatsResponse(5, 30L, 12L, 5L,
                        List.of(new TopCustomerStats(10L, "Sara Alami", "sara@locavite.ma", 4L, new BigDecimal("6000.00"))))
        );
        lenient().when(statisticsService.getOccupancyStats(any(), any())).thenReturn(
                new OccupancyStatsResponse(from, to, 31L, 1, 45.16,
                        List.of(new VehicleOccupancyItem(1L, "Dacia Logan (2023)", "Citadine", 14L, 31L, 45.16)),
                        season)
        );
        lenient().when(statisticsService.getSalesStats(any(), any())).thenReturn(
                new SalesStatsResponse(from, to, 4L, 2L, 1L, new BigDecimal("120000.00"),
                        new BigDecimal("120000.00"), 7.5, season)
        );
    }

    @Test
    @DisplayName("Génère un export CSV UTF-8 valide avec toutes les sections")
    void shouldExportValidCsv() {
        ExportedReport report = exportService.exportReport("csv", from, to);

        String csv = new String(report.content(), StandardCharsets.UTF_8);
        assertThat(report.filename()).isEqualTo("locavite-stats-2026-01-01-to-2026-01-31.csv");
        assertThat(csv).startsWith("\uFEFF\"Section\",\"Metric\",\"Value\",\"Extra\"");
        assertThat(csv).contains("\"Revenue\",\"Total Revenue (MAD)\",\"15000.00\"");
        assertThat(csv).contains("\"Top Vehicles\",\"Dacia Logan\"");
        assertThat(csv).contains("\"Top Customers\",\"Sara Alami\"");
    }

    @Test
    @DisplayName("Génère un classeur Excel XLSX lisible via Apache POI")
    void shouldExportValidExcel() throws Exception {
        ExportedReport report = exportService.exportReport("excel", from, to);

        assertThat(report.filename()).endsWith(".xlsx");
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(report.content()))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(5);
            assertThat(workbook.getSheet("Summary")).isNotNull();
            assertThat(workbook.getSheet("Top Vehicles").getRow(1).getCell(1).getStringCellValue()).isEqualTo("Dacia");
        }
    }

    @Test
    @DisplayName("Génère un document PDF valide via iText 7")
    void shouldExportValidPdf() throws Exception {
        ExportedReport report = exportService.exportReport("pdf", from, to);

        assertThat(report.filename()).endsWith(".pdf");
        String header = new String(report.content(), 0, 4, StandardCharsets.US_ASCII);
        assertThat(header).isEqualTo("%PDF");

        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(report.content())))) {
            assertThat(pdf.getNumberOfPages()).isGreaterThanOrEqualTo(1);
        }
    }

    @Test
    @DisplayName("Rejette un format d'export non supporté")
    void shouldRejectUnsupportedFormat() {
        assertThatThrownBy(() -> exportService.exportReport("xml", from, to))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
