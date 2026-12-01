CREATE TABLE maintenances (
    id BIGSERIAL PRIMARY KEY,
    vehicle_id BIGINT NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL,
    date_debut DATE NOT NULL,
    date_fin DATE,
    kilometrage INTEGER NOT NULL CHECK (kilometrage >= 0),
    cout NUMERIC(12,2) CHECK (cout >= 0),
    garage VARCHAR(255),
    description TEXT,
    statut VARCHAR(30) NOT NULL,
    documents TEXT,
    interval_km INTEGER CHECK (interval_km > 0),
    interval_mois INTEGER CHECK (interval_mois > 0),
    echeance DATE,
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_maintenances_vehicle ON maintenances(vehicle_id, date_debut);
CREATE INDEX idx_maintenances_dates ON maintenances(statut, date_debut, date_fin);
CREATE INDEX idx_maintenances_echeance ON maintenances(echeance);
