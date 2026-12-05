package ma.locavite.reservation.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.locavite.audit.service.AuditLogService;
import ma.locavite.auth.domain.User;
import ma.locavite.reservation.dto.*;
import ma.locavite.reservation.service.PricingAdminService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Pricing Admin", description = "Administration des options tarifaires, remises et simulation de prix")
@SecurityRequirement(name = "BearerAuth")
public class AdminPricingController {

    private final PricingAdminService pricingAdminService;
    private final AuditLogService auditLogService;

    public AdminPricingController(PricingAdminService pricingAdminService, AuditLogService auditLogService) {
        this.pricingAdminService = pricingAdminService;
        this.auditLogService = auditLogService;
    }

    // ==================== OPTIONS ====================

    @GetMapping("/options")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENCE')")
    @Operation(summary = "Lister toutes les options tarifaires")
    public ResponseEntity<List<OptionPriceResponse>> getAllOptions() {
        return ResponseEntity.ok(pricingAdminService.getAllOptions());
    }

    @PostMapping("/options")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Créer une option tarifaire")
    public ResponseEntity<OptionPriceResponse> createOption(
            @Valid @RequestBody OptionPriceRequest request,
            @AuthenticationPrincipal User admin) {
        OptionPriceResponse created = pricingAdminService.createOption(request);
        audit(admin, "PRICING_OPTION_CREATE", "PricingOption", created.id(), null, created);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/options/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modifier une option tarifaire")
    public ResponseEntity<OptionPriceResponse> updateOption(
            @PathVariable Long id,
            @Valid @RequestBody OptionPriceRequest request,
            @AuthenticationPrincipal User admin) {
        OptionPriceResponse previous = pricingAdminService.getAllOptions().stream()
                .filter(option -> option.id().equals(id)).findFirst().orElse(null);
        OptionPriceResponse updated = pricingAdminService.updateOption(id, request);
        audit(admin, "PRICING_OPTION_UPDATE", "PricingOption", id, previous, updated);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/options/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Supprimer une option tarifaire")
    public ResponseEntity<Void> deleteOption(@PathVariable Long id, @AuthenticationPrincipal User admin) {
        OptionPriceResponse previous = pricingAdminService.getAllOptions().stream()
                .filter(option -> option.id().equals(id)).findFirst().orElse(null);
        pricingAdminService.deleteOption(id);
        audit(admin, "PRICING_OPTION_DELETE", "PricingOption", id, previous, null);
        return ResponseEntity.noContent().build();
    }

    // ==================== DISCOUNTS ====================

    @GetMapping("/discounts")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENCE')")
    @Operation(summary = "Lister toutes les remises (longue durée et codes promo)")
    public ResponseEntity<List<DiscountResponse>> getAllDiscounts() {
        return ResponseEntity.ok(pricingAdminService.getAllDiscounts());
    }

    @PostMapping("/discounts")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Créer une remise longue durée ou un code promo")
    public ResponseEntity<DiscountResponse> createDiscount(
            @Valid @RequestBody DiscountRequest request,
            @AuthenticationPrincipal User admin) {
        DiscountResponse created = pricingAdminService.createDiscount(request);
        audit(admin, "PRICING_DISCOUNT_CREATE", "Discount", created.id(), null, created);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/discounts/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modifier une remise existante")
    public ResponseEntity<DiscountResponse> updateDiscount(
            @PathVariable Long id,
            @Valid @RequestBody DiscountRequest request,
            @AuthenticationPrincipal User admin) {
        DiscountResponse previous = pricingAdminService.getAllDiscounts().stream()
                .filter(discount -> discount.id().equals(id)).findFirst().orElse(null);
        DiscountResponse updated = pricingAdminService.updateDiscount(id, request);
        audit(admin, "PRICING_DISCOUNT_UPDATE", "Discount", id, previous, updated);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/discounts/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Supprimer une remise")
    public ResponseEntity<Void> deleteDiscount(@PathVariable Long id, @AuthenticationPrincipal User admin) {
        DiscountResponse previous = pricingAdminService.getAllDiscounts().stream()
                .filter(discount -> discount.id().equals(id)).findFirst().orElse(null);
        pricingAdminService.deleteDiscount(id);
        audit(admin, "PRICING_DISCOUNT_DELETE", "Discount", id, previous, null);
        return ResponseEntity.noContent().build();
    }

    // ==================== SIMULATION ====================

    @PostMapping("/pricing/simulate")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENCE')")
    @Operation(summary = "Simuler le calcul complet d'un prix (saisons, options, remises, code promo, TVA, caution)")
    public ResponseEntity<PricingSimulateResponse> simulatePrice(
            @Valid @RequestBody PricingSimulateRequest request) {
        return ResponseEntity.ok(pricingAdminService.simulatePrice(request));
    }

    private void audit(User admin, String action, String entity, Long entityId,
                       Object oldValue, Object newValue) {
        auditLogService.recordFromCurrentRequest(
                admin != null ? admin.getId() : null,
                action,
                entity,
                entityId != null ? String.valueOf(entityId) : null,
                oldValue,
                newValue,
                Map.of("source", "admin-pricing")
        );
    }
}
