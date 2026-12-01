import { CommonModule } from '@angular/common';
import { Component, computed, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Maintenance, MAINTENANCE_TYPE_LABELS } from '../models/maintenance.model';

interface CalendarDay {
  date: Date;
  iso: string;
  inMonth: boolean;
  events: Maintenance[];
}

@Component({
  selector: 'app-maintenance-calendar',
  standalone: true,
  imports: [CommonModule, MatButtonModule, MatIconModule],
  template: `
    <section class="calendar" data-testid="maintenance-calendar">
      <header class="calendar-header">
        <button mat-icon-button type="button" aria-label="Mois précédent" (click)="shiftMonth(-1)">
          <mat-icon>chevron_left</mat-icon>
        </button>
        <h2>{{ monthLabel() }}</h2>
        <button mat-icon-button type="button" aria-label="Mois suivant" (click)="shiftMonth(1)">
          <mat-icon>chevron_right</mat-icon>
        </button>
      </header>
      <div class="grid">
        @for (name of weekdays; track name) {
          <div class="weekday">{{ name }}</div>
        }
        @for (day of days(); track day.iso) {
          <article class="day" [class.outside]="!day.inMonth" [attr.data-date]="day.iso">
            <span class="day-number">{{ day.date.getDate() }}</span>
            <div class="events">
              @for (event of day.events; track event.id) {
                <span class="event" [title]="eventTitle(event)">
                  {{ eventTitle(event) }}
                </span>
              }
            </div>
          </article>
        }
      </div>
    </section>
  `,
  styleUrl: './maintenance-calendar.component.scss',
})
export class MaintenanceCalendarComponent {
  readonly maintenances = input<Maintenance[]>([]);
  readonly vehicleNames = input<Record<number, string>>({});

  readonly weekdays = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim'];
  readonly visibleMonth = signal(new Date(new Date().getFullYear(), new Date().getMonth(), 1));

  readonly monthLabel = computed(() =>
    new Intl.DateTimeFormat('fr-FR', { month: 'long', year: 'numeric' }).format(
      this.visibleMonth(),
    ),
  );
  readonly days = computed<CalendarDay[]>(() => {
    const month = this.visibleMonth();
    const first = new Date(month.getFullYear(), month.getMonth(), 1);
    const mondayOffset = (first.getDay() + 6) % 7;
    const start = new Date(first);
    start.setDate(first.getDate() - mondayOffset);
    return Array.from({ length: 42 }, (_, index) => {
      const date = new Date(start);
      date.setDate(start.getDate() + index);
      const iso = this.toIso(date);
      const events = this.maintenances().filter((maintenance) => {
        if (maintenance.statut === 'CANCELLED') return false;
        const end = maintenance.dateFin || maintenance.dateDebut;
        return maintenance.dateDebut <= iso && end >= iso;
      });
      return { date, iso, inMonth: date.getMonth() === month.getMonth(), events };
    });
  });

  shiftMonth(delta: number): void {
    this.visibleMonth.update((month) => new Date(month.getFullYear(), month.getMonth() + delta, 1));
  }

  eventTitle(maintenance: Maintenance): string {
    const vehicle =
      this.vehicleNames()[maintenance.vehicleId] ?? `Véhicule #${maintenance.vehicleId}`;
    return `${vehicle} · ${MAINTENANCE_TYPE_LABELS[maintenance.type]}`;
  }

  private toIso(date: Date): string {
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }
}
