export type AdminRole = 'CLIENT' | 'AGENCE' | 'ADMIN';
export type DocumentStatusType = 'PENDING' | 'VALIDATED' | 'REJECTED';
export type DocumentTypeValue = 'PERMIS' | 'CIN' | 'PASSEPORT';
export type DocumentStatusSummary = 'NONE' | 'PENDING' | 'VALIDATED' | 'REJECTED';

export interface AdminUserDocument {
  id: number;
  userId?: number;
  type: DocumentTypeValue | string;
  path?: string;
  status: DocumentStatusType;
  url?: string | null;
  uploadedAt?: string;
  verifiedAt?: string | null;
  verifiedBy?: number | null;
}

export interface AdminUser {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
  roles: string[];
  active: boolean;
  deleted: boolean;
  createdAt: string;
  deletedAt?: string | null;
  documents: AdminUserDocument[];
  documentStatusSummary: DocumentStatusSummary;
}

export interface AdminUserPageMetadata {
  size: number;
  number: number;
  totalElements: number;
  totalPages: number;
}

export interface AdminUserPageResponse {
  content: AdminUser[];
  page?: AdminUserPageMetadata;
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}

export interface AdminUserFilterParams {
  search?: string;
  role?: AdminRole | '';
  status?: 'ACTIVE' | 'INACTIVE' | '';
  documentStatus?: DocumentStatusSummary | '';
  includeDeleted?: boolean;
  page?: number;
  size?: number;
  sort?: string;
}

export interface AdminUserStats {
  totalUsers: number;
  activeUsers: number;
  inactiveUsers: number;
  clientsCount: number;
  agencesCount: number;
  adminsCount: number;
  pendingVerificationCount: number;
}

export interface AuditLogEntry {
  id: number;
  userId?: number | null;
  action: string;
  entity: string;
  entityId?: string | null;
  ip?: string | null;
  userAgent?: string | null;
  timestamp: string;
  details: string;
}
