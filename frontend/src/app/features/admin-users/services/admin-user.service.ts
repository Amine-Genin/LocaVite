import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';

import {
  AdminUser,
  AdminUserDocument,
  AdminUserFilterParams,
  AdminUserPageMetadata,
  AdminUserPageResponse,
  AdminUserStats,
  AuditLogEntry,
  DocumentStatusSummary,
} from '../models/admin-user.model';

const ADMIN_USERS_URL = '/api/admin/users';
const ADMIN_DOCUMENTS_URL = '/api/admin/documents';

interface RawAdminUserPage {
  content?: Partial<AdminUser>[];
  page?: Partial<AdminUserPageMetadata>;
  totalElements?: number;
  totalPages?: number;
  size?: number;
  number?: number;
}

@Injectable({ providedIn: 'root' })
export class AdminUserService {
  private readonly http = inject(HttpClient);

  getUsers(filter: AdminUserFilterParams = {}): Observable<AdminUserPageResponse> {
    let params = new HttpParams();
    const entries = Object.entries(filter) as [keyof AdminUserFilterParams, unknown][];
    for (const [key, value] of entries) {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    }

    return this.http.get<RawAdminUserPage>(ADMIN_USERS_URL, { params }).pipe(
      map((res) => {
        const content = (res?.content ?? []).map((u) => this.normalizeUser(u));
        const size = res?.page?.size ?? res?.size ?? filter.size ?? 10;
        const number = res?.page?.number ?? res?.number ?? filter.page ?? 0;
        const totalElements = res?.page?.totalElements ?? res?.totalElements ?? content.length;
        const totalPages =
          res?.page?.totalPages ??
          res?.totalPages ??
          (size > 0 ? Math.ceil(totalElements / size) : 0);

        return {
          content,
          page: { size, number, totalElements, totalPages },
          totalElements,
          totalPages,
          size,
          number,
        };
      }),
    );
  }

  getStats(): Observable<AdminUserStats> {
    return this.http.get<AdminUserStats>(`${ADMIN_USERS_URL}/stats`);
  }

  getUserById(id: number): Observable<AdminUser> {
    return this.http
      .get<Partial<AdminUser>>(`${ADMIN_USERS_URL}/${id}`)
      .pipe(map((u) => this.normalizeUser(u)));
  }

  assignRoles(id: number, roles: string[]): Observable<AdminUser> {
    return this.http
      .put<Partial<AdminUser>>(`${ADMIN_USERS_URL}/${id}/roles`, { roles })
      .pipe(map((u) => this.normalizeUser(u)));
  }

  updateStatus(id: number, active: boolean): Observable<AdminUser> {
    return this.http
      .patch<Partial<AdminUser>>(`${ADMIN_USERS_URL}/${id}/status`, { active })
      .pipe(map((u) => this.normalizeUser(u)));
  }

  deleteUser(id: number): Observable<void> {
    return this.http.delete<void>(`${ADMIN_USERS_URL}/${id}`);
  }

  getUserDocuments(id: number): Observable<AdminUserDocument[]> {
    return this.http.get<AdminUserDocument[]>(`${ADMIN_USERS_URL}/${id}/documents`);
  }

  getDocument(documentId: number): Observable<AdminUserDocument> {
    return this.http.get<AdminUserDocument>(`${ADMIN_DOCUMENTS_URL}/${documentId}`);
  }

  verifyDocument(documentId: number, status: 'VALIDATED' | 'REJECTED'): Observable<AdminUserDocument> {
    return this.http.put<AdminUserDocument>(`${ADMIN_DOCUMENTS_URL}/${documentId}/verify`, {
      status,
    });
  }

  getUserAuditHistory(id: number): Observable<AuditLogEntry[]> {
    return this.http.get<AuditLogEntry[]>(`${ADMIN_USERS_URL}/${id}/audit`);
  }

  private normalizeUser(raw: Partial<AdminUser>): AdminUser {
    const documents = Array.isArray(raw.documents) ? raw.documents : [];
    return {
      id: raw.id ?? 0,
      nom: raw.nom ?? '',
      prenom: raw.prenom ?? '',
      email: raw.email ?? '',
      telephone: raw.telephone ?? '',
      roles: Array.isArray(raw.roles) ? raw.roles : [],
      active: raw.active ?? true,
      deleted: raw.deleted ?? false,
      createdAt: raw.createdAt ?? '',
      deletedAt: raw.deletedAt ?? null,
      documents,
      documentStatusSummary:
        raw.documentStatusSummary ?? this.computeDocSummary(documents),
    };
  }

  private computeDocSummary(docs: AdminUserDocument[]): DocumentStatusSummary {
    if (!docs.length) return 'NONE';
    if (docs.some((d) => d.status === 'PENDING')) return 'PENDING';
    if (docs.some((d) => d.status === 'REJECTED')) return 'REJECTED';
    return 'VALIDATED';
  }
}
