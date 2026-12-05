package ma.locavite.admin.export;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.locavite.auth.domain.User;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/export")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Exports", description = "Exports des rapports administrateur")
@SecurityRequirement(name = "BearerAuth")
public class AdminExportController {

    private final AdminExportService exportService;

    public AdminExportController(AdminExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/{type}")
    @Operation(
            summary = "Exporter un rapport administrateur",
            description = "Retourne directement un fichier jusqu'a 1000 lignes; au-dela, retourne un job asynchrone dont le lien est envoyé par email."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fichier CSV, XLSX ou PDF généré",
                    content = {
                            @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "202", description = "Export volumineux mis en file d'attente",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AdminExportJobResponse.class))),
            @ApiResponse(responseCode = "400", description = "Type, format ou filtre invalide", content = @Content),
            @ApiResponse(responseCode = "403", description = "Accès réservé aux administrateurs", content = @Content)
    })
    public ResponseEntity<?> export(
            @Parameter(description = "fleet, reservations, payments, clients, sales, maintenance ou statistics",
                    in = ParameterIn.PATH, required = true)
            @PathVariable String type,
            @Parameter(description = "csv, excel ou pdf", required = true)
            @RequestParam String format,
            @ParameterObject @ModelAttribute AdminExportFilters filters,
            @AuthenticationPrincipal User admin) {
        AdminExportRequestResult result = exportService.requestExport(type, format, filters, admin);
        if (result.asynchronous()) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(result.job());
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(result.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + result.filename() + "\"")
                .body(result.content());
    }

    @GetMapping("/jobs/{id}")
    @Operation(summary = "Consulter l'état d'un export asynchrone",
            description = "Seul l'administrateur ayant lancé l'export peut consulter son état et son lien de téléchargement.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "État de l'export",
                    content = @Content(schema = @Schema(implementation = AdminExportJobResponse.class))),
            @ApiResponse(responseCode = "403", description = "Accès réservé aux administrateurs", content = @Content),
            @ApiResponse(responseCode = "404", description = "Export introuvable", content = @Content),
            @ApiResponse(responseCode = "410", description = "Le lien de téléchargement a expiré", content = @Content)
    })
    public ResponseEntity<AdminExportJobResponse> getJob(
            @PathVariable Long id,
            @AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(exportService.getJob(id, admin));
    }
}
