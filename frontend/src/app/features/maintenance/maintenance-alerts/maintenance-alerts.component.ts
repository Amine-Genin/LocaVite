import { CommonModule } from '@angular/common';
import { Component, Input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-maintenance-alerts',
  standalone: true,
  imports: [CommonModule, MatIconModule],
  template: `
    <section class="alerts" aria-label="Alertes maintenance" data-testid="maintenance-alerts">
      <article class="alert upcoming">
        <mat-icon>event_upcoming</mat-icon>
        <div>
          <strong>{{ upcomingCount }}</strong
          ><span>À venir dans 30 jours</span>
        </div>
      </article>
      <article class="alert inspection">
        <mat-icon>fact_check</mat-icon>
        <div>
          <strong>{{ inspectionCount }}</strong
          ><span>Contrôles techniques à échéance</span>
        </div>
      </article>
      <article class="alert overdue">
        <mat-icon>warning_amber</mat-icon>
        <div>
          <strong>{{ overdueCount }}</strong
          ><span>Maintenances en retard</span>
        </div>
      </article>
    </section>
  `,
  styles: [
    `
      .alerts {
        display: grid;
        grid-template-columns: repeat(3, minmax(0, 1fr));
        gap: 14px;
      }
      .alert {
        display: flex;
        align-items: center;
        gap: 12px;
        padding: 16px;
        border: 1px solid #e2e8f0;
        border-radius: 12px;
        background: #fff;
      }
      .alert mat-icon {
        width: 40px;
        height: 40px;
        display: grid;
        place-items: center;
        border-radius: 10px;
      }
      .alert div {
        display: flex;
        flex-direction: column;
        gap: 3px;
      }
      .alert strong {
        color: #142e45;
        font-size: 22px;
      }
      .alert span {
        color: #5f6f7f;
        font-size: 12px;
      }
      .upcoming mat-icon {
        color: #2563eb;
        background: #eff6ff;
      }
      .inspection mat-icon {
        color: #b45309;
        background: #fffbeb;
      }
      .overdue mat-icon {
        color: #b91c1c;
        background: #fef2f2;
      }
      @media (max-width: 700px) {
        .alerts {
          grid-template-columns: 1fr;
        }
      }
    `,
  ],
})
export class MaintenanceAlertsComponent {
  @Input() upcomingCount = 0;
  @Input() inspectionCount = 0;
  @Input() overdueCount = 0;
}
