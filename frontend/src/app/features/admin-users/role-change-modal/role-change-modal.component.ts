import { Component, Inject, Optional, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { MatChipsModule } from '@angular/material/chips';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { AdminRole, AdminUser } from '../models/admin-user.model';
import { setupAdminUsersFallbackTranslations } from '../admin-users.constants';

export interface RoleChangeModalData {
  user: AdminUser;
}

export interface RoleChangeModalResult {
  roles: AdminRole[];
}

const ALL_ROLES: { value: AdminRole; label: string; desc: string }[] = [
  { value: 'CLIENT', label: 'CLIENT', desc: 'Accès client : réservations, paiements et achats' },
  { value: 'AGENCE', label: 'AGENCE', desc: 'Gestion de flotte, annonces et réservations agence' },
  { value: 'ADMIN', label: 'ADMIN', desc: 'Accès complet à l’administration de la plateforme' },
];

@Component({
  selector: 'app-role-change-modal',
  standalone: true,
  imports: [
    CommonModule,
    MatDialogModule,
    MatButtonModule,
    MatCheckboxModule,
    MatIconModule,
    MatChipsModule,
    TranslateModule,
  ],
  template: `
    <div class="role-modal" data-testid="role-change-modal" data-cy="role-change-modal">
      <h2 mat-dialog-title class="modal-title">
        <mat-icon color="primary">admin_panel_settings</mat-icon>
        <span>{{ 'ADMIN_USERS.MODALS.ROLE_TITLE' | translate }}</span>
      </h2>

      <mat-dialog-content class="modal-content">
        @if (user) {
          <div class="user-banner">
            <div class="avatar">{{ initials }}</div>
            <div>
              <div class="user-name">{{ user.prenom }} {{ user.nom }}</div>
              <div class="user-email">{{ user.email }}</div>
            </div>
          </div>
        }

        <p class="subtitle">{{ 'ADMIN_USERS.MODALS.ROLE_SUBTITLE' | translate }}</p>

        <div class="roles-list">
          @for (role of availableRoles; track role.value) {
            <div
              class="role-option"
              [class.selected]="isSelected(role.value)"
              [attr.data-cy]="'role-option-' + role.value"
            >
              <mat-checkbox
                [checked]="isSelected(role.value)"
                (change)="toggleRole(role.value, $event.checked)"
                [attr.data-testid]="'role-checkbox-' + role.value"
              >
                <div class="role-info">
                  <span class="role-name">{{ role.label }}</span>
                  <span class="role-desc">{{ role.desc }}</span>
                </div>
              </mat-checkbox>
            </div>
          }
        </div>

        @if (selectedRoles().length === 0) {
          <div class="error-hint" data-testid="role-required-error">
            <mat-icon>warning</mat-icon>
            <span>{{ 'ADMIN_USERS.MODALS.ROLE_REQUIRED' | translate }}</span>
          </div>
        }
      </mat-dialog-content>

      <mat-dialog-actions align="end">
        <button
          mat-button
          type="button"
          (click)="onCancel()"
          data-testid="btn-cancel-role"
          data-cy="btn-cancel-role"
        >
          {{ 'ADMIN_USERS.MODALS.CANCEL' | translate }}
        </button>
        <button
          mat-flat-button
          color="primary"
          type="button"
          [disabled]="selectedRoles().length === 0"
          (click)="onSave()"
          data-testid="btn-save-role"
          data-cy="btn-save-role"
        >
          {{ 'ADMIN_USERS.MODALS.SAVE' | translate }}
        </button>
      </mat-dialog-actions>
    </div>
  `,
  styles: [
    `
      .role-modal {
        min-width: 340px;
        max-width: 480px;
      }
      .modal-title {
        display: flex;
        align-items: center;
        gap: 10px;
        margin: 0;
        font-size: 1.25rem;
        font-weight: 700;
      }
      .user-banner {
        display: flex;
        align-items: center;
        gap: 12px;
        padding: 12px;
        border-radius: 10px;
        background: #f8fafc;
        border: 1px solid #e2e8f0;
        margin-bottom: 14px;
      }
      .avatar {
        width: 42px;
        height: 42px;
        border-radius: 50%;
        background: var(--c-navy, #142e45);
        color: #ffffff;
        display: flex;
        align-items: center;
        justify-content: center;
        font-weight: 700;
        font-size: 15px;
      }
      .user-name {
        font-weight: 600;
        color: #0f172a;
      }
      .user-email {
        font-size: 13px;
        color: #64748b;
      }
      .subtitle {
        margin: 0 0 12px;
        font-size: 14px;
        color: #475569;
      }
      .roles-list {
        display: flex;
        flex-direction: column;
        gap: 10px;
      }
      .role-option {
        display: block;
        padding: 10px 12px;
        border: 1px solid #e2e8f0;
        border-radius: 10px;
        cursor: pointer;
        transition: border-color 0.15s ease, background 0.15s ease;

        &.selected {
          border-color: var(--c-primary, #b4532a);
          background: rgba(180, 83, 42, 0.05);
        }
      }
      .role-info {
        display: flex;
        flex-direction: column;
      }
      .role-name {
        font-weight: 600;
        font-size: 14px;
        color: #0f172a;
      }
      .role-desc {
        font-size: 12px;
        color: #64748b;
      }
      .error-hint {
        display: flex;
        align-items: center;
        gap: 6px;
        margin-top: 12px;
        color: #b91c1c;
        font-size: 13px;
        font-weight: 500;
      }
    `,
  ],
})
export class RoleChangeModalComponent {
  private readonly translate = inject(TranslateService, { optional: true });
  readonly availableRoles = ALL_ROLES;
  readonly selectedRoles = signal<AdminRole[]>([]);
  readonly user?: AdminUser;

  constructor(
    @Optional() public readonly dialogRef?: MatDialogRef<RoleChangeModalComponent, RoleChangeModalResult>,
    @Optional() @Inject(MAT_DIALOG_DATA) public readonly data?: RoleChangeModalData,
  ) {
    setupAdminUsersFallbackTranslations(this.translate);
    this.user = data?.user;
    if (this.user?.roles?.length) {
      const normalized = this.user.roles
        .map((r) => r.replace(/^ROLE_/, '').toUpperCase())
        .filter((r): r is AdminRole => r === 'CLIENT' || r === 'AGENCE' || r === 'ADMIN');
      this.selectedRoles.set(normalized);
    }
  }

  get initials(): string {
    const f = (this.user?.prenom || '').trim().charAt(0);
    const l = (this.user?.nom || '').trim().charAt(0);
    return `${f}${l}`.toUpperCase() || '?';
  }

  isSelected(role: AdminRole): boolean {
    return this.selectedRoles().includes(role);
  }

  toggleRole(role: AdminRole, checked: boolean): void {
    this.selectedRoles.update((current) => {
      if (checked) {
        return current.includes(role) ? current : [...current, role];
      }
      return current.filter((r) => r !== role);
    });
  }

  onCancel(): void {
    this.dialogRef?.close();
  }

  onSave(): void {
    const roles = this.selectedRoles();
    if (!roles.length) return;
    this.dialogRef?.close({ roles });
  }
}
