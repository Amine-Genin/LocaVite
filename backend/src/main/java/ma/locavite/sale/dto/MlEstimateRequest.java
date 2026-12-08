package ma.locavite.sale.dto;

public record MlEstimateRequest(
        String marque,
        String modele,
        int annee,
        int kilometrage,
        String carburant,
        String transmission,
        String categorie,
        String ville
) {
}
