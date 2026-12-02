import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Maintenance,
  MaintenanceFilters,
  MaintenancePage,
  MaintenanceRequest,
} from '../models/maintenance.model';

const API_URL = '/api/admin/maintenances';

@Injectable({ providedIn: 'root' })
export class MaintenanceService {
  private readonly http = inject(HttpClient);

  getAll(filters: MaintenanceFilters = {}): Observable<MaintenancePage> {
    let params = new HttpParams().set('page', '0').set('size', '500').set('sort', 'dateDebut,asc');
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    }
    return this.http.get<MaintenancePage>(API_URL, { params });
  }

  create(request: MaintenanceRequest): Observable<Maintenance> {
    return this.http.post<Maintenance>(API_URL, request);
  }

  update(id: number, request: MaintenanceRequest): Observable<Maintenance> {
    return this.http.put<Maintenance>(`${API_URL}/${id}`, request);
  }

  complete(id: number): Observable<Maintenance> {
    return this.http.put<Maintenance>(`${API_URL}/${id}/complete`, {});
  }

  cancel(id: number, maintenance: Maintenance): Observable<Maintenance> {
    return this.update(id, { ...maintenance, statut: 'CANCELLED' });
  }

  uploadDocument(id: number, file: File): Observable<Maintenance> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<Maintenance>(`${API_URL}/${id}/documents`, body);
  }

  getDocumentUrl(id: number, index: number): Observable<{ url: string }> {
    return this.http.get<{ url: string }>(`${API_URL}/${id}/documents/${index}`);
  }
}
