package ma.locavite.admin.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.locavite.admin.dto.AdminUserResponse;
import ma.locavite.admin.dto.AdminUserStatsResponse;
import ma.locavite.admin.dto.AuditLogResponse;
import ma.locavite.admin.dto.UpdateUserStatusRequest;
import ma.locavite.admin.service.AdminUserService;
import ma.locavite.auth.dto.UserResponse;
import ma.locavite.document.dto.DocumentResponse;
import ma.locavite.user.dto.AssignRolesRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@Tag(name = "Users", description = "Endpoints d'administration des utilisateurs, rôles, statuts, documents et audit")
@SecurityRequirement(name = "BearerAuth")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lister les utilisateurs (ADMIN)", description = "Retourne la liste paginée et filtrée des utilisateurs sans exposer les mots de passe.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste paginée des utilisateurs récupérée"),
            @ApiResponse(responseCode = "401", description = "Non authentifié", content = @Content),
            @ApiResponse(responseCode = "403", description = "Accès interdit (rôle ADMIN requis)", content = @Content)
    })
    public ResponseEntity<Page<AdminUserResponse>> getUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String documentStatus,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @Parameter(description = "Paramètres de pagination (page, size, sort)") Pageable pageable) {
        return ResponseEntity.ok(
                adminUserService.searchUsers(search, role, status, documentStatus, includeDeleted, pageable));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Statistiques utilisateurs (ADMIN)", description = "Retourne les compteurs globaux par rôle et documents en attente de vérification.")
    public ResponseEntity<AdminUserStatsResponse> getStats() {
        return ResponseEntity.ok(adminUserService.getStats());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Détail d'un utilisateur (ADMIN)", description = "Retourne le profil complet d'un utilisateur avec ses documents.")
    public ResponseEntity<AdminUserResponse> getUserById(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getUserById(id));
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Attribuer des rôles à un utilisateur (ADMIN)", description = "Modifie l'ensemble des rôles attribués à un utilisateur (CLIENT, AGENCE, ADMIN). Un administrateur ne peut pas se retirer lui-même le rôle ADMIN.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rôles mis à jour avec succès",
                    content = @Content(schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "400", description = "Rôle invalide ou tentative d'auto-rétrogradation de l'administrateur", content = @Content),
            @ApiResponse(responseCode = "401", description = "Non authentifié", content = @Content),
            @ApiResponse(responseCode = "403", description = "Accès interdit (rôle ADMIN requis)", content = @Content),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable", content = @Content)
    })
    public ResponseEntity<UserResponse> assignRoles(
            @Parameter(description = "Identifiant de l'utilisateur cible", required = true) @PathVariable Long id,
            @Valid @RequestBody AssignRolesRequest request) {
        return ResponseEntity.ok(adminUserService.assignRoles(id, request.getRoles()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activer ou désactiver un utilisateur (ADMIN)")
    public ResponseEntity<AdminUserResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return ResponseEntity.ok(adminUserService.updateUserStatus(id, Boolean.TRUE.equals(request.active())));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activer ou désactiver un utilisateur via PUT (ADMIN)")
    public ResponseEntity<AdminUserResponse> updateStatusPut(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return ResponseEntity.ok(adminUserService.updateUserStatus(id, Boolean.TRUE.equals(request.active())));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Supprimer logiquement un utilisateur (ADMIN)")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        adminUserService.softDeleteUser(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/documents")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lister les documents d'un utilisateur (ADMIN)")
    public ResponseEntity<List<DocumentResponse>> getUserDocuments(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getUserDocuments(id));
    }

    @GetMapping("/{id}/audit")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Historique d'audit d'un utilisateur (ADMIN)")
    public ResponseEntity<List<AuditLogResponse>> getUserAuditHistory(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getUserAuditHistory(id));
    }
}
