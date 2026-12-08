-- Migration V40 : Index composites de performance identifiés pour les endpoints critiques (charge)

-- Recherche publique de véhicules (statut + ville + tri par prix_jour)
CREATE INDEX IF NOT EXISTS idx_vehicles_statut_ville_prix
    ON vehicles (statut, ville, prix_jour);

-- Contrôle rapide de chevauchement lors de la création de réservation (POST /api/reservations)
CREATE INDEX IF NOT EXISTS idx_reservations_vehicle_statut_dates
    ON reservations (vehicle_id, statut, date_debut, date_fin);

-- Calcul rapide du montant déjà payé (POST /api/payments/cmi/initiate)
CREATE INDEX IF NOT EXISTS idx_payments_reservation_statut
    ON payments (reservation_id, statut);

-- Vérification rapide des documents validés (CIN / PERMIS) avant réservation
CREATE INDEX IF NOT EXISTS idx_documents_user_type_status
    ON documents (user_id, type, status);
