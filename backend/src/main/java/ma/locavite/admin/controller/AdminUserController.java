package ma.locavite.admin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.locavite.admin.dto.AdminUserResponse;
import ma.locavite.admin.dto.AdminUserUpdateRequest;
import ma.locavite.admin.dto.UserActionLogResponse;
import ma.locavite.admin.service.AdminUserService;
import ma.locavite.document.dto.DocumentResponse;
import ma.locavite.document.dto.VerifyDocumentRequest;
import ma.locavite.user.dto.AssignRolesRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/admin/users")
@Tag(name = "Users", description = "Endpoints d'administration des utilisateurs et attribution des rôles")
@SecurityRequirement(name = "BearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    @Operation(summary = "Lister et filtrer les utilisateurs")
    public ResponseEntity<Page<AdminUserResponse>> getUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) Boolean documentsVerified,
            @RequestParam(required = false) String search,
            Pageable pageable
    ) {
        return ResponseEntity.ok(adminUserService.getUsers(
                role, parseStatus(status), dateFrom, dateTo, documentsVerified, search, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter le détail et les statistiques d'un utilisateur")
    public ResponseEntity<AdminUserResponse> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getUser(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier les informations d'un utilisateur")
    public ResponseEntity<AdminUserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody AdminUserUpdateRequest request
    ) {
        return ResponseEntity.ok(adminUserService.updateUser(id, request));
    }

    @PutMapping("/{id}/roles")
    @Operation(summary = "Modifier les rôles d'un utilisateur")
    public ResponseEntity<AdminUserResponse> assignRoles(
            @PathVariable Long id,
            @Valid @RequestBody AssignRolesRequest request
    ) {
        return ResponseEntity.ok(adminUserService.changeRoles(id, request.getRoles()));
    }

    @PutMapping("/{id}/activate")
    @Operation(summary = "Réactiver un compte utilisateur")
    public ResponseEntity<AdminUserResponse> activate(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.setActive(id, true));
    }

    @PutMapping("/{id}/deactivate")
    @Operation(summary = "Désactiver un compte utilisateur")
    public ResponseEntity<AdminUserResponse> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.setActive(id, false));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer logiquement un utilisateur")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        adminUserService.softDelete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/documents")
    @Operation(summary = "Consulter les documents d'un utilisateur")
    public ResponseEntity<List<DocumentResponse>> getDocuments(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getDocuments(id));
    }

    @PutMapping("/{id}/documents/{docId}/verify")
    @Operation(summary = "Vérifier un document appartenant à l'utilisateur")
    public ResponseEntity<DocumentResponse> verifyDocument(
            @PathVariable Long id,
            @PathVariable Long docId,
            @Valid @RequestBody VerifyDocumentRequest request
    ) {
        return ResponseEntity.ok(adminUserService.verifyDocument(id, docId, request));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Consulter l'historique des actions sur un utilisateur")
    public ResponseEntity<List<UserActionLogResponse>> getActionHistory(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getActionHistory(id));
    }

    private Boolean parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return switch (status.trim().toUpperCase(Locale.ROOT)) {
            case "ACTIVE", "ACTIF", "TRUE" -> true;
            case "INACTIVE", "INACTIF", "FALSE" -> false;
            default -> throw new IllegalArgumentException("Le statut doit être ACTIVE ou INACTIVE");
        };
    }
}
