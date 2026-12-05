package ma.locavite.admin.export;

import java.math.BigDecimal;

public record AdminExportFilters(
        String statut,
        String categorie,
        String ville,
        Long userId,
        Long vehicleId,
        String code,
        String dateDebut,
        String dateFin,
        Long reservationId,
        String methode,
        String reference,
        String search,
        String role,
        String status,
        String documentStatus,
        boolean includeDeleted,
        String type,
        String etat,
        BigDecimal prixMin,
        BigDecimal prixMax,
        Integer kilometrageMax,
        Long agenceId,
        String from,
        String to
) {
    public static AdminExportFilters empty() {
        return new AdminExportFilters(
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, false, null, null, null, null, null, null, null, null
        );
    }
}
