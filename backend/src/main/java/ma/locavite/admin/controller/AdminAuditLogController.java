package ma.locavite.admin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.locavite.admin.dto.AdminAuditLogResponse;
import ma.locavite.admin.dto.AuditAnonymizationResponse;
import ma.locavite.admin.service.AdminAuditLogService;
import ma.locavite.audit.service.AuditLogFilters;
import ma.locavite.auth.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Audit Logs", description = "Consultation et export sécurisé de la piste d'audit")
@SecurityRequirement(name = "BearerAuth")
public class AdminAuditLogController {
    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv; charset=UTF-8");

    private final AdminAuditLogService auditLogService;

    public AdminAuditLogController(AdminAuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @Operation(summary = "Lister les journaux d'audit", description = "Filtres disponibles : utilisateur, action, entité, identifiant et période.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Journaux d'audit paginés"),
            @ApiResponse(responseCode = "400", description = "Période invalide", content = @Content),
            @ApiResponse(responseCode = "401", description = "Authentification requise", content = @Content),
            @ApiResponse(responseCode = "403", description = "Accès réservé aux administrateurs", content = @Content)
    })
    public ResponseEntity<Page<AdminAuditLogResponse>> list(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entity,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @Parameter(description = "Paramètres de pagination (page, size, sort)", required = false)
            @PageableDefault(size = 50, sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        AuditLogFilters filters = new AuditLogFilters(userId, action, entity, entityId, from, to);
        return ResponseEntity.ok(auditLogService.findLogs(filters, pageable));
    }

    @GetMapping("/export.csv")
    @Operation(summary = "Exporter les journaux d'audit en CSV", description = "Applique les mêmes filtres que la liste et protège les cellules contre les formules CSV.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fichier CSV généré"),
            @ApiResponse(responseCode = "400", description = "Période invalide", content = @Content),
            @ApiResponse(responseCode = "403", description = "Accès réservé aux administrateurs", content = @Content)
    })
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entity,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @AuthenticationPrincipal User admin) {
        AuditLogFilters filters = new AuditLogFilters(userId, action, entity, entityId, from, to);
        byte[] content = auditLogService.exportCsv(filters, admin.getId());
        String filename = "admin_audit_logs_" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .contentType(CSV_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(content);
    }

    @PostMapping("/anonymize/{userId}")
    @Operation(summary = "Anonymiser les données d'audit d'un utilisateur", description = "Efface les données personnelles et snapshots associés tout en conservant la trace d'audit.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Anonymisation effectuée"),
            @ApiResponse(responseCode = "403", description = "Accès réservé aux administrateurs", content = @Content)
    })
    public ResponseEntity<AuditAnonymizationResponse> anonymizeUser(
            @Parameter(description = "Identifiant de l'utilisateur concerné", required = true)
            @PathVariable Long userId,
            @AuthenticationPrincipal User admin) {
        int anonymizedRecords = auditLogService.anonymizeUser(userId, admin.getId());
        return ResponseEntity.ok(new AuditAnonymizationResponse(anonymizedRecords));
    }
}
