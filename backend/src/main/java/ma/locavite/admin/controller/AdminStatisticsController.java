package ma.locavite.admin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.locavite.audit.annotation.Auditable;
import ma.locavite.admin.dto.stats.CustomerStatsResponse;
import ma.locavite.admin.dto.stats.OccupancyStatsResponse;
import ma.locavite.admin.dto.stats.ReservationStatsResponse;
import ma.locavite.admin.dto.stats.RevenueStatsResponse;
import ma.locavite.admin.dto.stats.SalesStatsResponse;
import ma.locavite.admin.dto.stats.TopVehicleStats;
import ma.locavite.admin.service.StatisticsExportService;
import ma.locavite.admin.service.StatisticsExportService.ExportedReport;
import ma.locavite.admin.service.StatisticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin/stats")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Statistics", description = "Advanced business analytics and multi-format report exports")
public class AdminStatisticsController {

    private final StatisticsService statisticsService;
    private final StatisticsExportService statisticsExportService;

    public AdminStatisticsController(
            StatisticsService statisticsService,
            StatisticsExportService statisticsExportService) {
        this.statisticsService = statisticsService;
        this.statisticsExportService = statisticsExportService;
    }

    @GetMapping("/revenue")
    @Operation(summary = "Get revenue metrics grouped by day, week, or month with N vs N-1 seasonality")
    public ResponseEntity<RevenueStatsResponse> getRevenueStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "day") String groupBy) {
        return ResponseEntity.ok(statisticsService.getRevenueStats(from, to, groupBy));
    }

    @GetMapping("/reservations")
    @Operation(summary = "Get reservation volume, average duration, cancellation rate, and seasonality")
    public ResponseEntity<ReservationStatsResponse> getReservationStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(statisticsService.getReservationStats(from, to));
    }

    @GetMapping("/vehicles/top")
    @Operation(summary = "Get top performing vehicles ranked by reservations and revenue")
    public ResponseEntity<List<TopVehicleStats>> getTopVehicles(
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(statisticsService.getTopVehicles(limit));
    }

    @GetMapping("/customers/top")
    @Operation(summary = "Get customer KPIs (total, active, new) and top spending customers")
    public ResponseEntity<CustomerStatsResponse> getTopCustomers(
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(statisticsService.getTopCustomers(limit));
    }

    @GetMapping("/occupancy")
    @Operation(summary = "Get global and per-vehicle fleet occupancy rate")
    public ResponseEntity<OccupancyStatsResponse> getOccupancyStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(statisticsService.getOccupancyStats(from, to));
    }

    @GetMapping("/sales")
    @Operation(summary = "Get vehicle sales metrics (count, average price, average time to sell, seasonality)")
    public ResponseEntity<SalesStatsResponse> getSalesStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(statisticsService.getSalesStats(from, to));
    }

    @GetMapping("/export")
    @Auditable(action = "ADMIN_STATISTICS_EXPORT", entity = "Statistics", captureResult = true)
    @Operation(summary = "Export statistics report in CSV, Excel (XLSX), or PDF format")
    public ResponseEntity<byte[]> exportStats(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        ExportedReport report = statisticsExportService.exportReport(format, from, to);
        return ResponseEntity.ok()
                .contentType(report.mediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(report.filename()).build().toString())
                .body(report.content());
    }
}
