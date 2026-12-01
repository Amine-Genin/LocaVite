import { CommonModule } from '@angular/common';
import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatIconModule } from '@angular/material/icon';
import {
  Maintenance,
  MaintenanceRequest,
  MaintenanceStatus,
  MaintenanceType,
  MAINTENANCE_STATUS_LABELS,
  MAINTENANCE_TYPE_LABELS,
} from '../models/maintenance.model';
import { FleetVehicle } from '../../vehicles/services/fleet.service';

export interface MaintenanceFormResult {
  request: MaintenanceRequest;
  files: File[];
}

export interface MaintenanceFormData {
  maintenance?: Maintenance;
  vehicles: FleetVehicle[];
}

@Component({
  selector: 'app-maintenance-form-modal',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatDialogModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatIconModule,
  ],
  templateUrl: './maintenance-form-modal.component.html',
  styleUrl: './maintenance-form-modal.component.scss',
})
export class MaintenanceFormModalComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(MatDialogRef<MaintenanceFormModalComponent>);
  readonly data = inject<MaintenanceFormData>(MAT_DIALOG_DATA);
  readonly maintenance = this.data.maintenance;
  readonly typeLabels = MAINTENANCE_TYPE_LABELS;
  readonly statusLabels = MAINTENANCE_STATUS_LABELS;
  readonly types = Object.keys(MAINTENANCE_TYPE_LABELS) as MaintenanceType[];
  readonly statuses = Object.keys(MAINTENANCE_STATUS_LABELS) as MaintenanceStatus[];
  files: File[] = [];

  readonly form = this.fb.group({
    vehicleId: [this.maintenance?.vehicleId ?? null, Validators.required],
    type: [this.maintenance?.type ?? ('PREVENTIVE' as MaintenanceType), Validators.required],
    dateDebut: [this.maintenance?.dateDebut ?? '', Validators.required],
    dateFin: [this.maintenance?.dateFin ?? ''],
    kilometrage: [this.maintenance?.kilometrage ?? 0, [Validators.required, Validators.min(0)]],
    cout: [this.maintenance?.cout ?? null, Validators.min(0)],
    garage: [this.maintenance?.garage ?? ''],
    description: [this.maintenance?.description ?? ''],
    statut: [this.maintenance?.statut ?? ('PLANNED' as MaintenanceStatus), Validators.required],
    intervalKm: [this.maintenance?.intervalKm ?? null, Validators.min(1)],
    intervalMois: [this.maintenance?.intervalMois ?? null, Validators.min(1)],
    echeance: [this.maintenance?.echeance ?? ''],
  });

  onFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const selected = Array.from(input.files ?? []);
    const allowed = selected.filter(
      (file) =>
        ['application/pdf', 'image/jpeg', 'image/png'].includes(file.type) &&
        file.size <= 8 * 1024 * 1024,
    );
    if (allowed.length !== selected.length) {
      input.setCustomValidity('Formats autorisés : PDF, JPG et PNG, 8 Mo maximum par fichier.');
      input.reportValidity();
      input.setCustomValidity('');
    }
    this.files = [...this.files, ...allowed];
    input.value = '';
  }

  removeFile(index: number): void {
    this.files = this.files.filter((_, fileIndex) => fileIndex !== index);
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.dialogRef.close({
      request: {
        vehicleId: Number(value.vehicleId),
        type: value.type as MaintenanceType,
        dateDebut: value.dateDebut!,
        dateFin: value.dateFin || null,
        kilometrage: Number(value.kilometrage),
        cout: value.cout == null ? null : Number(value.cout),
        garage: value.garage || null,
        description: value.description || null,
        statut: value.statut as MaintenanceStatus,
        documents: this.maintenance?.documents ?? [],
        intervalKm: value.intervalKm ? Number(value.intervalKm) : null,
        intervalMois: value.intervalMois ? Number(value.intervalMois) : null,
        echeance: value.echeance || null,
      },
      files: this.files,
    } satisfies MaintenanceFormResult);
  }
}
