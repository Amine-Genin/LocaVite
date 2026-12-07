import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule } from '@ngx-translate/core';
import { PushNotificationService } from '../../../core/services/push-notification.service';

@Component({
  selector: 'app-push-permission-prompt',
  standalone: true,
  imports: [MatButtonModule, MatIconModule, TranslateModule],
  template: `
    @if (pushService.canPrompt()) {
      <div
        class="push-prompt-card"
        role="dialog"
        aria-live="polite"
        data-cy="push-permission-prompt"
      >
        <div class="push-prompt-header">
          <mat-icon class="push-icon">notifications_active</mat-icon>
          <div class="push-text">
            <h4>{{ 'PUSH.PROMPT_TITLE' | translate }}</h4>
            <p>{{ 'PUSH.PROMPT_BODY' | translate }}</p>
          </div>
          <button
            type="button"
            class="close-btn"
            (click)="pushService.dismissPrompt()"
            [attr.aria-label]="'PUSH.DISMISS' | translate"
          >
            <mat-icon>close</mat-icon>
          </button>
        </div>
        <div class="push-prompt-actions">
          <button
            type="button"
            mat-flat-button
            color="primary"
            (click)="onEnable()"
            data-cy="push-enable-btn"
          >
            {{ 'PUSH.ENABLE_BTN' | translate }}
          </button>
          <button
            type="button"
            mat-stroked-button
            (click)="onOptOut()"
            data-cy="push-optout-btn"
          >
            {{ 'PUSH.OPT_OUT_BTN' | translate }}
          </button>
        </div>
      </div>
    }
  `,
  styles: [
    `
      .push-prompt-card {
        position: fixed;
        bottom: 24px;
        left: 24px;
        z-index: 1050;
        width: min(360px, calc(100vw - 32px));
        background: #ffffff;
        border: 1px solid #e2e8f0;
        border-radius: 14px;
        box-shadow: 0 12px 32px rgba(15, 23, 42, 0.16);
        padding: 16px;
      }

      .push-prompt-header {
        display: flex;
        align-items: flex-start;
        gap: 12px;
      }

      .push-icon {
        color: var(--c-primary, #3f51b5);
        flex-shrink: 0;
        margin-top: 2px;
      }

      .push-text {
        flex: 1;
      }

      .push-text h4 {
        margin: 0 0 4px;
        font-size: 0.95rem;
        font-weight: 600;
        color: #0f172a;
      }

      .push-text p {
        margin: 0;
        font-size: 0.84rem;
        line-height: 1.4;
        color: #475569;
      }

      .close-btn {
        background: transparent;
        border: none;
        cursor: pointer;
        color: #64748b;
        padding: 2px;
        display: inline-flex;
      }

      .push-prompt-actions {
        display: flex;
        gap: 8px;
        margin-top: 12px;
        justify-content: flex-end;
      }
    `,
  ],
})
export class PushPermissionPromptComponent {
  readonly pushService = inject(PushNotificationService);

  async onEnable(): Promise<void> {
    await this.pushService.requestPermissionAndSubscribe();
  }

  async onOptOut(): Promise<void> {
    await this.pushService.optOutNotifications();
  }
}
