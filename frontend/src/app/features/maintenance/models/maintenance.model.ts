export type MaintenanceType =
  'PREVENTIVE' | 'CURATIVE' | 'CONTROLE_TECHNIQUE' | 'VIDANGE' | 'PNEUS' | 'CARROSSERIE';

export type MaintenanceStatus = 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export interface Maintenance {
  id: number;
  vehicleId: number;
  type: MaintenanceType;
  dateDebut: string;
  dateFin?: string | null;
  kilometrage: number;
  cout?: number | null;
  garage?: string | null;
  description?: string | null;
  statut: MaintenanceStatus;
  documents: string[];
  intervalKm?: number | null;
  intervalMois?: number | null;
  echeance?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface MaintenanceRequest {
  vehicleId: number;
  type: MaintenanceType;
  dateDebut: string;
  dateFin?: string | null;
  kilometrage: number;
  cout?: number | null;
  garage?: string | null;
  description?: string | null;
  statut?: MaintenanceStatus;
  documents?: string[];
  intervalKm?: number | null;
  intervalMois?: number | null;
  echeance?: string | null;
}

export interface MaintenanceFilters {
  vehicleId?: number;
  type?: MaintenanceType;
  statut?: MaintenanceStatus;
  dateDebut?: string;
  dateFin?: string;
}

export interface MaintenancePage {
  content: Maintenance[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}

export const MAINTENANCE_TYPE_LABELS: Record<MaintenanceType, string> = {
  PREVENTIVE: 'Préventive',
  CURATIVE: 'Curative',
  CONTROLE_TECHNIQUE: 'Contrôle technique',
  VIDANGE: 'Vidange',
  PNEUS: 'Pneus',
  CARROSSERIE: 'Carrosserie',
};

export const MAINTENANCE_STATUS_LABELS: Record<MaintenanceStatus, string> = {
  PLANNED: 'Planifiée',
  IN_PROGRESS: 'En cours',
  COMPLETED: 'Terminée',
  CANCELLED: 'Annulée',
};
