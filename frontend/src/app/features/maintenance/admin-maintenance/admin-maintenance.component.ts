import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { concatMap, forkJoin, from, of, toArray } from 'rxjs';
import { FleetService, FleetVehicle } from '../../vehicles/services/fleet.service';
import {
  Maintenance,
  MaintenanceStatus,
  MaintenanceType,
  MAINTENANCE_STATUS_LABELS,
  MAINTENANCE_TYPE_LABELS,
} from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';
import {
  MaintenanceFormModalComponent,
  MaintenanceFormResult,
} from '../maintenance-form-modal/maintenance-form-modal.component';
import { MaintenanceAlertsComponent } from '../maintenance-alerts/maintenance-alerts.component';
import { MaintenanceCalendarComponent } from '../maintenance-calendar/maintenance-calendar.component';

type MaintenanceView = 'table' | 'calendar';

@Component({
  selector: 'app-admin-maintenance',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
    MatSelectModule,
    MatSnackBarModule,
    MatTableModule,
    MaintenanceAlertsComponent,
    MaintenanceCalendarComponent,
  ],
  templateUrl: './admin-maintenance.component.html',
  styleUrl: './admin-maintenance.component.scss',
})
export class AdminMaintenanceComponent implements OnInit {
  private readonly maintenanceService = inject(MaintenanceService);
  private readonly fleetService = inject(FleetService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);

  readonly maintenances = signal<Maintenance[]>([]);
  readonly vehicles = signal<FleetVehicle[]>([]);
  readonly loading = signal(true);
  readonly error = signal(false);
  readonly view = signal<MaintenanceView>('table');
  readonly statusFilter = signal<MaintenanceStatus | ''>('');
  readonly typeFilter = signal<MaintenanceType | ''>('');
  readonly vehicleFilter = signal<number | ''>('');
  readonly startFilter = signal('');
  readonly endFilter = signal('');
  readonly columns = ['vehicle', 'type', 'dates', 'cost', 'status', 'actions'];
  readonly typeLabels = MAINTENANCE_TYPE_LABELS;
  readonly statusLabels = MAINTENANCE_STATUS_LABELS;
  readonly types = Object.keys(MAINTENANCE_TYPE_LABELS) as MaintenanceType[];
  readonly statuses = Object.keys(MAINTENANCE_STATUS_LABELS) as MaintenanceStatus[];

  readonly vehicleNames = computed(
    () =>
      Object.fromEntries(
        this.vehicles().map((vehicle) => [
          vehicle.id,
          `${vehicle.marque} ${vehicle.modele} · ${vehicle.matricule}`,
        ]),
      ) as Record<number, string>,
  );

  readonly filteredMaintenances = computed(() =>
    this.maintenances().filter((maintenance) => {
      if (this.statusFilter() && maintenance.statut !== this.statusFilter()) return false;
      if (this.typeFilter() && maintenance.type !== this.typeFilter()) return false;
      if (this.vehicleFilter() && maintenance.vehicleId !== Number(this.vehicleFilter()))
        return false;
      if (this.startFilter() && (maintenance.dateFin || maintenance.dateDebut) < this.startFilter())
        return false;
      if (this.endFilter() && maintenance.dateDebut > this.endFilter()) return false;
      return true;
    }),
  );

  readonly alerts = computed(() => {
    const today = this.todayIso();
    const horizon = this.addDays(today, 30);
    const active = this.maintenances().filter(
      (item) => item.statut === 'PLANNED' || item.statut === 'IN_PROGRESS',
    );
    return {
      upcoming: active.filter((item) => {
        const due = item.echeance || item.dateDebut;
        return due >= today && due <= horizon;
      }).length,
      inspections: active.filter(
        (item) =>
          item.type === 'CONTROLE_TECHNIQUE' &&
          (item.echeance || item.dateDebut) >= today &&
          (item.echeance || item.dateDebut) <= horizon,
      ).length,
      overdue: active.filter((item) => (item.echeance || item.dateDebut) < today).length,
    };
  });

  readonly monthlyCost = computed(() => {
    const month = this.todayIso().slice(0, 7);
    return this.maintenances()
      .filter((item) => item.dateDebut.slice(0, 7) === month)
      .reduce((sum, item) => sum + (item.cout ?? 0), 0);
  });

  readonly costsByVehicle = computed(() => {
    const month = this.todayIso().slice(0, 7);
    const totals = new Map<number, number>();
    this.maintenances()
      .filter((item) => item.dateDebut.slice(0, 7) === month)
      .forEach((item) =>
        totals.set(item.vehicleId, (totals.get(item.vehicleId) ?? 0) + (item.cout ?? 0)),
      );
    return [...totals.entries()]
      .map(([vehicleId, cost]) => ({
        vehicleId,
        cost,
        vehicle: this.vehicleNames()[vehicleId] ?? `Véhicule #${vehicleId}`,
      }))
      .sort((a, b) => b.cost - a.cost);
  });

  ngOnInit(): void {
    this.loadAll();
  }

  loadAll(): void {
    this.loading.set(true);
    this.error.set(false);
    forkJoin({
      maintenancePage: this.maintenanceService.getAll(),
      vehicles: this.fleetService.getAll(),
    }).subscribe({
      next: ({ maintenancePage, vehicles }) => {
        this.maintenances.set(maintenancePage.content ?? []);
        this.vehicles.set(vehicles ?? []);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
        this.snackBar.open('Impossible de charger les maintenances.', 'Fermer', { duration: 3500 });
      },
    });
  }

  clearFilters(): void {
    this.statusFilter.set('');
    this.typeFilter.set('');
    this.vehicleFilter.set('');
    this.startFilter.set('');
    this.endFilter.set('');
  }

  openForm(maintenance?: Maintenance): void {
    const ref = this.dialog.open(MaintenanceFormModalComponent, {
      data: { maintenance, vehicles: this.vehicles() },
      width: '760px',
      maxWidth: '95vw',
    });
    ref.afterClosed().subscribe((result: MaintenanceFormResult | undefined) => {
      if (!result) return;
      const request$ = maintenance
        ? this.maintenanceService.update(maintenance.id, result.request)
        : this.maintenanceService.create(result.request);
      request$.subscribe({
        next: (saved) => this.uploadAndRefresh(saved, result.files),
        error: () =>
          this.snackBar.open('Enregistrement de la maintenance impossible.', 'Fermer', {
            duration: 4000,
          }),
      });
    });
  }

  complete(maintenance: Maintenance): void {
    this.maintenanceService.complete(maintenance.id).subscribe({
      next: () => {
        this.snackBar.open('Maintenance terminée.', 'OK', { duration: 2500 });
        this.loadAll();
      },
      error: () =>
        this.snackBar.open('Impossible de terminer cette maintenance.', 'Fermer', {
          duration: 3500,
        }),
    });
  }

  cancel(maintenance: Maintenance): void {
    if (!window.confirm('Annuler cette maintenance ?')) return;
    this.maintenanceService.cancel(maintenance.id, maintenance).subscribe({
      next: () => {
        this.snackBar.open('Maintenance annulée.', 'OK', { duration: 2500 });
        this.loadAll();
      },
      error: () =>
        this.snackBar.open('Impossible d’annuler cette maintenance.', 'Fermer', { duration: 3500 }),
    });
  }

  viewDocument(maintenance: Maintenance, index: number): void {
    this.maintenanceService.getDocumentUrl(maintenance.id, index).subscribe({
      next: ({ url }) => window.open(url, '_blank', 'noopener'),
      error: () =>
        this.snackBar.open('Impossible d’ouvrir ce document.', 'Fermer', { duration: 3500 }),
    });
  }

  vehicleName(vehicleId: number): string {
    return this.vehicleNames()[vehicleId] ?? `Véhicule #${vehicleId}`;
  }

  typeLabel(type: MaintenanceType): string {
    return this.typeLabels[type];
  }

  statusLabel(status: MaintenanceStatus): string {
    return this.statusLabels[status];
  }

  setView(mode: MaintenanceView): void {
    this.view.set(mode);
  }

  private uploadAndRefresh(maintenance: Maintenance, files: File[]): void {
    const uploads$ = files.length
      ? from(files).pipe(
          concatMap((file) => this.maintenanceService.uploadDocument(maintenance.id, file)),
          toArray(),
        )
      : of([]);
    uploads$.subscribe({
      next: () => {
        this.snackBar.open('Maintenance enregistrée.', 'OK', { duration: 2500 });
        this.loadAll();
      },
      error: () => {
        this.snackBar.open(
          'Maintenance enregistrée, mais un document n’a pas pu être téléversé.',
          'Fermer',
          { duration: 4500 },
        );
        this.loadAll();
      },
    });
  }

  private todayIso(): string {
    const today = new Date();
    return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
  }

  private addDays(iso: string, days: number): string {
    const date = new Date(`${iso}T00:00:00`);
    date.setDate(date.getDate() + days);
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }
}
