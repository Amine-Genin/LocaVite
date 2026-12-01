import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';

import { SaleListing } from '../models/sale-listing.model';
import { SaleListingService } from '../services/sale-listing.service';

@Component({
  selector: 'app-admin-sale-list-placeholder',
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    MatPaginatorModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
  ],
  template: `
    <main class="admin-sale-page" data-cy="admin-sale-page">
      <header>
        <h1>Gestion des annonces de vente</h1>
        <a mat-raised-button color="primary" routerLink="/admin/sale/new" data-cy="add-sale-button">
          <mat-icon>add</mat-icon>
          Publier une annonce
        </a>
      </header>
      @if (loading()) {
        <div class="state"><mat-progress-spinner mode="indeterminate" diameter="42"></mat-progress-spinner></div>
      } @else if (error()) {
        <p class="error" role="alert">Impossible de charger les annonces.</p>
      } @else if (listings().length === 0) {
        <p class="empty">Aucune annonce de vente créée.</p>
      } @else {
        <div class="listing-grid">
          @for (listing of listings(); track listing.id) {
            <article class="listing-card">
              <img [src]="listing.photoUrl || 'assets/images/vehicle-placeholder.svg'" [alt]="listing.marque + ' ' + listing.modele" />
              <div class="listing-content">
                <div class="listing-title">
                  <strong>{{ listing.marque }} {{ listing.modele }}</strong>
                  <span>{{ listing.statut || 'DRAFT' }}</span>
                </div>
                <p>{{ listing.annee }} · {{ listing.ville }} · {{ listing.prixVente | number }} MAD</p>
                <div class="actions">
                  <a mat-button [routerLink]="['/sale', listing.id]" target="_blank">Voir</a>
                  @if (listing.statut !== 'PUBLISHED') {
                    <button mat-button color="primary" type="button" (click)="publish(listing)">Publier</button>
                  }
                  @if (listing.statut !== 'SOLD') {
                    <button mat-button type="button" (click)="markSold(listing)">Marquer vendu</button>
                  }
                  <button mat-button color="warn" type="button" (click)="remove(listing)">Supprimer</button>
                </div>
              </div>
            </article>
          }
        </div>
        <mat-paginator
          [length]="totalElements()"
          [pageIndex]="pageIndex"
          [pageSize]="pageSize"
          [pageSizeOptions]="[10, 20, 50]"
          (page)="onPageChange($event)">
        </mat-paginator>
      }
    </main>
  `,
  styles: [
    `
      .admin-sale-page { max-width: 1200px; margin: 2rem auto; padding: 0 1rem; }
      header { display: flex; align-items: center; justify-content: space-between; gap: 1rem; }
      h1 { margin: 0; }
      .state { display: grid; place-items: center; min-height: 240px; }
      .empty, .error { margin-top: 2rem; color: #64748b; }
      .error { color: #b91c1c; }
      .listing-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 1rem; margin-top: 2rem; }
      .listing-card { overflow: hidden; border: 1px solid #e2e8f0; border-radius: 12px; background: #fff; }
      .listing-card img { width: 100%; height: 180px; object-fit: cover; background: #eef2ff; }
      .listing-content { padding: 1rem; }
      .listing-title { display: flex; justify-content: space-between; gap: 8px; }
      .listing-title span { color: #64748b; font-size: 12px; }
      .listing-content p { color: #64748b; }
      .actions { display: flex; flex-wrap: wrap; }
    `,
  ],
})
export class AdminSaleListPlaceholderComponent implements OnInit {
  private readonly service = inject(SaleListingService);
  private readonly snackBar = inject(MatSnackBar);

  readonly listings = signal<SaleListing[]>([]);
  readonly totalElements = signal(0);
  readonly loading = signal(true);
  readonly error = signal(false);
  pageIndex = 0;
  pageSize = 20;

  ngOnInit(): void {
    this.load();
  }

  onPageChange(event: PageEvent): void {
    this.pageIndex = event.pageIndex;
    this.pageSize = event.pageSize;
    this.load();
  }

  publish(listing: SaleListing): void {
    this.service.publish(listing.id).subscribe({
      next: () => this.afterUpdate('Annonce publiée'),
      error: () => this.snackBar.open('Impossible de publier l’annonce', 'Fermer', { duration: 3000 }),
    });
  }

  markSold(listing: SaleListing): void {
    this.service.markSold(listing.id).subscribe({
      next: () => this.afterUpdate('Annonce marquée comme vendue'),
      error: () => this.snackBar.open('Impossible de mettre à jour l’annonce', 'Fermer', { duration: 3000 }),
    });
  }

  remove(listing: SaleListing): void {
    if (!window.confirm(`Supprimer l’annonce ${listing.marque} ${listing.modele} ?`)) return;
    this.service.delete(listing.id).subscribe({
      next: () => this.afterUpdate('Annonce supprimée'),
      error: () => this.snackBar.open('Impossible de supprimer l’annonce', 'Fermer', { duration: 3000 }),
    });
  }

  private load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.service.getAdminPage(this.pageIndex, this.pageSize).subscribe({
      next: (page) => {
        this.listings.set(page.content);
        this.totalElements.set(page.totalElements);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  private afterUpdate(message: string): void {
    this.snackBar.open(message, 'Fermer', { duration: 3000 });
    this.load();
  }
}
