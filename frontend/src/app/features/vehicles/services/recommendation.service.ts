import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';

import { Vehicle, VehicleFilter } from '../models/vehicle.model';

@Injectable({ providedIn: 'root' })
export class RecommendationService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/recommendations';

  getRecommendedVehicles(limit = 5): Observable<Vehicle[]> {
    const params = new HttpParams().set('limit', limit);
    return this.http.get<Vehicle[]>(`${this.apiUrl}/vehicles`, { params });
  }

  getSimilarVehicles(vehicleId: number, limit = 3): Observable<Vehicle[]> {
    const params = new HttpParams().set('limit', limit);
    return this.http.get<Vehicle[]>(`${this.apiUrl}/similar/${vehicleId}`, { params });
  }

  setFavorite(vehicleId: number, favorite: boolean): Observable<void> {
    const params = new HttpParams().set('favorite', favorite);
    return this.http.put<void>(`${this.apiUrl}/favorites/${vehicleId}`, {}, { params });
  }

  recordSearch(filter: Partial<VehicleFilter>): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/searches`, {
      categoryId: filter.categoryId,
      brandId: filter.brandId,
      category: filter.categorie,
      brand: filter.marque,
      city: filter.ville,
      priceMin: filter.prixMin,
      priceMax: filter.prixMax,
    });
  }
}
