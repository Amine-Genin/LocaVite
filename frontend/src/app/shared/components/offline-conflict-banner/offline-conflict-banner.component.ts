import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule } from '@ngx-translate/core';
import { OfflineSyncService } from '../../../core/services/offline-sync.service';

@Component({
  selector: 'app-offline-conflict-banner',
  standalone: true,
  imports: [MatButtonModule, MatIconModule, TranslateModule],
  template: `
    @if (offlineSync.activeConflict(); as conflict) {
      <div
        class="conflict-overlay"
        role="alertdialog"
        aria-modal="true"
        data-cy="offline-conflict-dialog"
      >
        <div class="conflict-card">
          <div class="conflict-header">
            <mat-icon class="conflict-icon">warning_amber</mat-icon>
            <h3>{{ 'OFFLINE.CONFLICT_TITLE' | translate }}</h3>
          </div>
          <p class="conflict-action">
            <strong>{{ conflict.action.label }}</strong>
          </p>
          <p class="conflict-message">{{ conflict.message }}</p>
          <div class="conflict-actions">
            <button
              type="button"
              mat-stroked-button
              (click)="resolve('keep_server')"
              data-cy="conflict-keep-server"
            >
              {{ 'OFFLINE.CONFLICT_KEEP_SERVER' | translate }}
            </button>
            <button
              type="button"
              mat-flat-button
              color="primary"
              (click)="resolve('keep_local')"
              data-cy="conflict-keep-local"
            >
              {{ 'OFFLINE.CONFLICT_KEEP_LOCAL' | translate }}
            </button>
          </div>
        </div>
      </div>
    }
  `,
  styles: [
    `
      .conflict-overlay {
        position: fixed;
        inset: 0;
        background: rgba(15, 23, 42, 0.45);
        z-index: 1200;
        display: flex;
        align-items: center;
        justify-content: center;
        padding: 16px;
      }

      .conflict-card {
        background: #ffffff;
        border-radius: 14px;
        max-width: 440px;
        width: 100%;
        padding: 20px;
        box-shadow: 0 20px 40px rgba(15, 23, 42, 0.2);
      }

      .conflict-header {
        display: flex;
        align-items: center;
        gap: 10px;
        margin-bottom: 10px;
      }

      .conflict-header h3 {
        margin: 0;
        font-size: 1.05rem;
        color: #0f172a;
      }

      .conflict-icon {
        color: #d97706;
      }

      .conflict-action {
        margin: 0 0 6px;
        font-size: 0.9rem;
        color: #1e293b;
      }

      .conflict-message {
        margin: 0 0 18px;
        font-size: 0.85rem;
        line-height: 1.5;
        color: #475569;
      }

      .conflict-actions {
        display: flex;
        justify-content: flex-end;
        gap: 10px;
        flex-wrap: wrap;
      }
    `,
  ],
})
export class OfflineConflictBannerComponent {
  readonly offlineSync = inject(OfflineSyncService);

  async resolve(choice: 'keep_server' | 'keep_local'): Promise<void> {
    await this.offlineSync.resolveConflict(choice);
  }
}
