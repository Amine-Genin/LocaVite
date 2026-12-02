import { Component, Inject, Optional, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { AdminUser } from '../models/admin-user.model';
import { setupAdminUsersFallbackTranslations } from '../admin-users.constants';

export interface ConfirmDeleteModalData {
  user: AdminUser;
}

@Component({
  selector: 'app-confirm-delete-modal',
  standalone: true,
  imports: [CommonModule, MatDialogModule, MatButtonModule, MatIconModule, TranslateModule],
  template: `
    <div class="confirm-dialog" data-testid="confirm-delete-modal" data-cy="confirm-delete-modal">
      <h2 mat-dialog-title class="modal-title">
        <mat-icon color="warn">delete_forever</mat-icon>
        <span>{{ 'ADMIN_USERS.MODALS.CONFIRM_DELETE_TITLE' | translate }}</span>
      </h2>
      <mat-dialog-content>
        <p>
          {{
            'ADMIN_USERS.MODALS.CONFIRM_DELETE_MSG'
              | translate: { name: fullName }
          }}
        </p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" (click)="dialogRef?.close(false)" data-cy="btn-cancel-delete">
          {{ 'ADMIN_USERS.MODALS.CANCEL' | translate }}
        </button>
        <button
          mat-flat-button
          color="warn"
          type="button"
          (click)="dialogRef?.close(true)"
          data-testid="btn-confirm-delete"
          data-cy="btn-confirm-delete"
        >
          {{ 'ADMIN_USERS.MODALS.CONFIRM_DELETE_BTN' | translate }}
        </button>
      </mat-dialog-actions>
    </div>
  `,
  styles: [
    `
      .confirm-dialog {
        min-width: 320px;
        max-width: 440px;
      }
      .modal-title {
        display: flex;
        align-items: center;
        gap: 8px;
      }
    `,
  ],
})
export class ConfirmDeleteModalComponent {
  private readonly translate = inject(TranslateService, { optional: true });

  constructor(
    @Optional() public readonly dialogRef?: MatDialogRef<ConfirmDeleteModalComponent, boolean>,
    @Optional() @Inject(MAT_DIALOG_DATA) public readonly data?: ConfirmDeleteModalData,
  ) {
    setupAdminUsersFallbackTranslations(this.translate);
  }

  get fullName(): string {
    const u = this.data?.user;
    return u ? `${u.prenom} ${u.nom}`.trim() || u.email : '';
  }
}
