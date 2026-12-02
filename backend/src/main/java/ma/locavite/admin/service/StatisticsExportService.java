package ma.locavite.admin.service;

import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.UnitValue;
import ma.locavite.admin.dto.stats.CategoryRevenueItem;
import ma.locavite.admin.dto.stats.CustomerStatsResponse;
import ma.locavite.admin.dto.stats.OccupancyStatsResponse;
import ma.locavite.admin.dto.stats.ReservationStatsResponse;
import ma.locavite.admin.dto.stats.RevenuePeriodPoint;
import ma.locavite.admin.dto.stats.RevenueStatsResponse;
import ma.locavite.admin.dto.stats.SalesStatsResponse;
import ma.locavite.admin.dto.stats.TopCustomerStats;
import ma.locavite.admin.dto.stats.TopVehicleStats;
import ma.locavite.admin.dto.stats.VehicleOccupancyItem;
import ma.locavite.admin.dto.stats.VehicleRevenueItem;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@Service
public class StatisticsExportService {

    public static final MediaType MEDIA_TYPE_CSV = MediaType.parseMediaType("text/csv; charset=UTF-8");
    public static final MediaType MEDIA_TYPE_EXCEL = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private static final int DEFAULT_EXPORT_TOP_LIMIT = 5;

    private final StatisticsService statisticsService;

    public StatisticsExportService(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    public ExportedReport exportReport(String format, LocalDate from, LocalDate to) {
        String normalizedFormat = normalizeFormat(format);
        StatisticsSnapshot snapshot = collectSnapshot(from, to);

        return switch (normalizedFormat) {
            case "csv" -> new ExportedReport(
                    buildCsv(snapshot),
                    MEDIA_TYPE_CSV,
                    buildFilename(snapshot.revenue().from(), snapshot.revenue().to(), "csv")
            );
            case "excel", "xlsx" -> new ExportedReport(
                    buildExcel(snapshot),
                    MEDIA_TYPE_EXCEL,
                    buildFilename(snapshot.revenue().from(), snapshot.revenue().to(), "xlsx")
            );
            case "pdf" -> new ExportedReport(
                    buildPdf(snapshot),
                    MediaType.APPLICATION_PDF,
                    buildFilename(snapshot.revenue().from(), snapshot.revenue().to(), "pdf")
            );
            default -> throw new IllegalArgumentException("Format d'export non supporté: " + format);
        };
    }

    private StatisticsSnapshot collectSnapshot(LocalDate from, LocalDate to) {
        RevenueStatsResponse revenue = statisticsService.getRevenueStats(from, to, "day");
        ReservationStatsResponse reservations = statisticsService.getReservationStats(from, to);
        List<TopVehicleStats> topVehicles = statisticsService.getTopVehicles(DEFAULT_EXPORT_TOP_LIMIT);
        CustomerStatsResponse customers = statisticsService.getTopCustomers(DEFAULT_EXPORT_TOP_LIMIT);
        OccupancyStatsResponse occupancy = statisticsService.getOccupancyStats(from, to);
        SalesStatsResponse sales = statisticsService.getSalesStats(from, to);
        return new StatisticsSnapshot(revenue, reservations, topVehicles, customers, occupancy, sales);
    }

    private byte[] buildCsv(StatisticsSnapshot snapshot) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        appendCsvRow(sb, "Section", "Metric", "Value", "Extra");

        RevenueStatsResponse rev = snapshot.revenue();
        appendCsvRow(sb, "Summary", "Period", rev.from() + " -> " + rev.to(), "");
        appendCsvRow(sb, "Revenue", "Total Revenue (MAD)", rev.totalRevenue().toPlainString(),
                "Transactions: " + rev.transactionCount());
        appendCsvRow(sb, "Revenue", "Seasonality N vs N-1 (%)",
                String.valueOf(rev.seasonality().changePercentage()),
                "Previous year: " + rev.seasonality().previousYearValue().toPlainString());

        ReservationStatsResponse res = snapshot.reservations();
        appendCsvRow(sb, "Reservations", "Total Count", String.valueOf(res.totalCount()),
                "Cancelled: " + res.cancelledCount());
        appendCsvRow(sb, "Reservations", "Cancellation Rate (%)", String.valueOf(res.cancellationRate()), "");
        appendCsvRow(sb, "Reservations", "Average Duration (Days)", String.valueOf(res.averageDurationDays()), "");

        OccupancyStatsResponse occ = snapshot.occupancy();
        appendCsvRow(sb, "Occupancy", "Global Occupancy Rate (%)", String.valueOf(occ.globalOccupancyRate()),
                "Vehicles: " + occ.vehicleCount());

        CustomerStatsResponse cust = snapshot.customers();
        appendCsvRow(sb, "Customers", "Total / Active / New (30d)",
                cust.totalCustomers() + " / " + cust.activeCustomers() + " / " + cust.newCustomersLast30Days(), "");

        SalesStatsResponse sales = snapshot.sales();
        appendCsvRow(sb, "Sales", "Sold Count", String.valueOf(sales.soldCount()),
                "Total listings: " + sales.totalListings());
        appendCsvRow(sb, "Sales", "Total Sales Revenue (MAD)", sales.totalSalesRevenue().toPlainString(),
                "Avg sale: " + sales.averageSaleAmount().toPlainString());
        appendCsvRow(sb, "Sales", "Avg Time To Sell (Days)", String.valueOf(sales.averageTimeToSellDays()), "");

        for (RevenuePeriodPoint point : rev.timeline()) {
            appendCsvRow(sb, "Revenue Timeline", point.period(), point.revenue().toPlainString(),
                    "Payments: " + point.paymentCount());
        }
        for (VehicleRevenueItem v : rev.byVehicle()) {
            appendCsvRow(sb, "Revenue By Vehicle", v.label(), v.revenue().toPlainString(),
                    "Reservations: " + v.reservationCount());
        }
        for (CategoryRevenueItem c : rev.byCategory()) {
            appendCsvRow(sb, "Revenue By Category", c.categoryName(), c.revenue().toPlainString(),
                    "Reservations: " + c.reservationCount());
        }
        for (TopVehicleStats tv : snapshot.topVehicles()) {
            appendCsvRow(sb, "Top Vehicles", tv.brand() + " " + tv.modele(),
                    String.valueOf(tv.reservationCount()), tv.totalRevenue().toPlainString() + " MAD");
        }
        for (TopCustomerStats tc : cust.topCustomers()) {
            appendCsvRow(sb, "Top Customers", tc.fullName(), tc.totalSpent().toPlainString(), tc.email());
        }
        for (VehicleOccupancyItem vo : occ.byVehicle()) {
            appendCsvRow(sb, "Occupancy By Vehicle", vo.label(),
                    vo.occupancyRate() + "%", vo.occupiedDays() + "/" + vo.totalDays() + " days");
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] buildExcel(StatisticsSnapshot snapshot) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            XSSFCellStyle headerStyle = createHeaderStyle(workbook);

            writeSummarySheet(workbook, headerStyle, snapshot);
            writeRevenueTimelineSheet(workbook, headerStyle, snapshot.revenue());
            writeTopVehiclesSheet(workbook, headerStyle, snapshot.topVehicles());
            writeTopCustomersSheet(workbook, headerStyle, snapshot.customers());
            writeOccupancySheet(workbook, headerStyle, snapshot.occupancy());

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Erreur lors de la génération de l'export Excel", ex);
        }
    }

    private byte[] buildPdf(StatisticsSnapshot snapshot) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfDocument pdf = new PdfDocument(new PdfWriter(out));
            Document document = new Document(pdf, PageSize.A4);

            RevenueStatsResponse rev = snapshot.revenue();
            ReservationStatsResponse res = snapshot.reservations();
            OccupancyStatsResponse occ = snapshot.occupancy();
            CustomerStatsResponse cust = snapshot.customers();
            SalesStatsResponse sales = snapshot.sales();

            document.add(new Paragraph("LocaVite - Rapport Statistiques Administrateur")
                    .setBold().setFontSize(16));
            document.add(new Paragraph("Période : " + rev.from() + " au " + rev.to())
                    .setFontSize(10));

            Table summaryTable = new Table(UnitValue.createPercentArray(new float[]{40, 30, 30}))
                    .useAllAvailableWidth();
            addPdfHeader(summaryTable, "Indicateur", "Valeur", "Détail");
            addPdfRow(summaryTable, "Revenu total", rev.totalRevenue().toPlainString() + " MAD",
                    "N vs N-1: " + rev.seasonality().changePercentage() + "%");
            addPdfRow(summaryTable, "Réservations", String.valueOf(res.totalCount()),
                    "Annulation: " + res.cancellationRate() + "% | Durée moy: " + res.averageDurationDays() + "j");
            addPdfRow(summaryTable, "Taux d'occupation global", occ.globalOccupancyRate() + "%",
                    "Flotte: " + occ.vehicleCount() + " véhicules");
            addPdfRow(summaryTable, "Clients", String.valueOf(cust.totalCustomers()),
                    "Actifs: " + cust.activeCustomers() + " | Nouveaux 30j: " + cust.newCustomersLast30Days());
            addPdfRow(summaryTable, "Ventes", sales.soldCount() + " vendues",
                    "Montant moyen: " + sales.averageSaleAmount().toPlainString() + " MAD (" + sales.averageTimeToSellDays() + "j)");
            document.add(summaryTable);

            document.add(new Paragraph("Top Véhicules").setBold().setFontSize(12).setMarginTop(12));
            Table topVehTable = new Table(UnitValue.createPercentArray(new float[]{45, 25, 30}))
                    .useAllAvailableWidth();
            addPdfHeader(topVehTable, "Véhicule", "Réservations", "Revenus (MAD)");
            if (snapshot.topVehicles().isEmpty()) {
                addPdfRow(topVehTable, "Aucune donnée", "0", "0.00");
            } else {
                for (TopVehicleStats tv : snapshot.topVehicles()) {
                    addPdfRow(topVehTable, tv.brand() + " " + tv.modele(),
                            String.valueOf(tv.reservationCount()), tv.totalRevenue().toPlainString());
                }
            }
            document.add(topVehTable);

            document.add(new Paragraph("Top Clients").setBold().setFontSize(12).setMarginTop(12));
            Table topCustTable = new Table(UnitValue.createPercentArray(new float[]{45, 25, 30}))
                    .useAllAvailableWidth();
            addPdfHeader(topCustTable, "Client", "Réservations", "Dépenses (MAD)");
            if (cust.topCustomers().isEmpty()) {
                addPdfRow(topCustTable, "Aucune donnée", "0", "0.00");
            } else {
                for (TopCustomerStats tc : cust.topCustomers()) {
                    addPdfRow(topCustTable, tc.fullName(),
                            String.valueOf(tc.reservationCount()), tc.totalSpent().toPlainString());
                }
            }
            document.add(topCustTable);

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur lors de la génération de l'export PDF", ex);
        }
    }

    private void writeSummarySheet(XSSFWorkbook workbook, XSSFCellStyle headerStyle, StatisticsSnapshot snapshot) {
        Sheet sheet = workbook.createSheet("Summary");
        createExcelRow(sheet, 0, headerStyle, "Section", "Metric", "Value", "Details");
        int rowIdx = 1;
        RevenueStatsResponse rev = snapshot.revenue();
        ReservationStatsResponse res = snapshot.reservations();
        OccupancyStatsResponse occ = snapshot.occupancy();
        CustomerStatsResponse cust = snapshot.customers();
        SalesStatsResponse sales = snapshot.sales();

        createExcelRow(sheet, rowIdx++, null, "Period", "Range", rev.from() + " -> " + rev.to(), "");
        createExcelRow(sheet, rowIdx++, null, "Revenue", "Total Revenue (MAD)", rev.totalRevenue().toPlainString(),
                "N vs N-1: " + rev.seasonality().changePercentage() + "%");
        createExcelRow(sheet, rowIdx++, null, "Reservations", "Total Count", String.valueOf(res.totalCount()),
                "Cancellation: " + res.cancellationRate() + "% | Avg days: " + res.averageDurationDays());
        createExcelRow(sheet, rowIdx++, null, "Occupancy", "Global Rate (%)", String.valueOf(occ.globalOccupancyRate()),
                "Vehicles: " + occ.vehicleCount());
        createExcelRow(sheet, rowIdx++, null, "Customers", "Total / Active / New 30d",
                cust.totalCustomers() + " / " + cust.activeCustomers() + " / " + cust.newCustomersLast30Days(), "");
        createExcelRow(sheet, rowIdx, null, "Sales", "Sold / Avg Price / Avg Days",
                String.valueOf(sales.soldCount()),
                sales.averageSaleAmount().toPlainString() + " MAD | " + sales.averageTimeToSellDays() + " days");
    }

    private void writeRevenueTimelineSheet(XSSFWorkbook workbook, XSSFCellStyle headerStyle, RevenueStatsResponse revenue) {
        Sheet sheet = workbook.createSheet("Revenue Timeline");
        createExcelRow(sheet, 0, headerStyle, "Period", "Revenue (MAD)", "Transactions");
        int rowIdx = 1;
        for (RevenuePeriodPoint point : revenue.timeline()) {
            createExcelRow(sheet, rowIdx++, null, point.period(), point.revenue().toPlainString(),
                    String.valueOf(point.paymentCount()));
        }
    }

    private void writeTopVehiclesSheet(XSSFWorkbook workbook, XSSFCellStyle headerStyle, List<TopVehicleStats> topVehicles) {
        Sheet sheet = workbook.createSheet("Top Vehicles");
        createExcelRow(sheet, 0, headerStyle, "ID", "Brand", "Model", "Category", "Reservations", "Revenue (MAD)");
        int rowIdx = 1;
        for (TopVehicleStats tv : topVehicles) {
            createExcelRow(sheet, rowIdx++, null,
                    String.valueOf(tv.vehicleId()), tv.brand(), tv.modele(), tv.categoryName(),
                    String.valueOf(tv.reservationCount()), tv.totalRevenue().toPlainString());
        }
    }

    private void writeTopCustomersSheet(XSSFWorkbook workbook, XSSFCellStyle headerStyle, CustomerStatsResponse customers) {
        Sheet sheet = workbook.createSheet("Top Customers");
        createExcelRow(sheet, 0, headerStyle, "ID", "Full Name", "Email", "Reservations", "Total Spent (MAD)");
        int rowIdx = 1;
        for (TopCustomerStats tc : customers.topCustomers()) {
            createExcelRow(sheet, rowIdx++, null,
                    String.valueOf(tc.userId()), tc.fullName(), tc.email(),
                    String.valueOf(tc.reservationCount()), tc.totalSpent().toPlainString());
        }
    }

    private void writeOccupancySheet(XSSFWorkbook workbook, XSSFCellStyle headerStyle, OccupancyStatsResponse occupancy) {
        Sheet sheet = workbook.createSheet("Occupancy");
        createExcelRow(sheet, 0, headerStyle, "Vehicle ID", "Vehicle", "Category", "Occupied Days", "Total Days", "Rate (%)");
        int rowIdx = 1;
        for (VehicleOccupancyItem item : occupancy.byVehicle()) {
            createExcelRow(sheet, rowIdx++, null,
                    String.valueOf(item.vehicleId()), item.label(), item.categoryName(),
                    String.valueOf(item.occupiedDays()), String.valueOf(item.totalDays()),
                    String.valueOf(item.occupancyRate()));
        }
    }

    private XSSFCellStyle createHeaderStyle(XSSFWorkbook workbook) {
        XSSFCellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private void createExcelRow(Sheet sheet, int rowIdx, XSSFCellStyle style, String... values) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < values.length; i++) {
            var cell = row.createCell(i);
            cell.setCellValue(values[i] != null ? values[i] : "");
            if (style != null) {
                cell.setCellStyle(style);
            }
        }
    }

    private void addPdfHeader(Table table, String... headers) {
        for (String header : headers) {
            table.addHeaderCell(new Cell().add(new Paragraph(header).setBold()));
        }
    }

    private void addPdfRow(Table table, String... values) {
        for (String value : values) {
            table.addCell(new Cell().add(new Paragraph(value != null ? value : "")));
        }
    }

    private void appendCsvRow(StringBuilder sb, String... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(fields[i]));
        }
        sb.append('\n');
    }

    private String escapeCsv(String raw) {
        if (raw == null) {
            return "\"\"";
        }
        String sanitized = raw;
        if (!sanitized.isEmpty()) {
            char first = sanitized.charAt(0);
            if ((first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r')
                    || (first == '-' && !isNumeric(sanitized))) {
                sanitized = "'" + sanitized;
            }
        }
        return "\"" + sanitized.replace("\"", "\"\"") + "\"";
    }

    private boolean isNumeric(String value) {
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private String normalizeFormat(String format) {
        if (format == null || format.isBlank()) {
            throw new IllegalArgumentException("Le paramètre format est requis (csv, excel, pdf)");
        }
        return format.trim().toLowerCase(Locale.ROOT);
    }

    private String buildFilename(LocalDate from, LocalDate to, String ext) {
        return "locavite-stats-" + from + "-to-" + to + "." + ext;
    }

    private record StatisticsSnapshot(
            RevenueStatsResponse revenue,
            ReservationStatsResponse reservations,
            List<TopVehicleStats> topVehicles,
            CustomerStatsResponse customers,
            OccupancyStatsResponse occupancy,
            SalesStatsResponse sales
    ) {
    }

    public record ExportedReport(byte[] content, MediaType mediaType, String filename) {
    }
}
