import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { provideNativeDateAdapter } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ChartData } from 'chart.js';

import { setupAdminStatsFallbackTranslations } from './admin-statistics.constants';
import { RevenueChartComponent } from './components/revenue-chart/revenue-chart.component';
import { StatisticsChartCardComponent } from './components/statistics-chart-card/statistics-chart-card.component';
import { TopVehiclesChartComponent } from './components/top-vehicles-chart/top-vehicles-chart.component';
import {
  CategoryRevenueItem,
  RevenueGroupBy,
  StatisticsDashboardData,
  StatsExportFormat,
  StatsPeriodPreset,
  VehicleRevenueItem,
} from './models/statistics.model';
import { StatisticsService } from './services/statistics.service';

@Component({
  selector: 'app-admin-statistics',
  standalone: true,
  providers: [provideNativeDateAdapter()],
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatCardModule,
    MatDatepickerModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatMenuModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    MatTableModule,
    TranslateModule,
    RevenueChartComponent,
    TopVehiclesChartComponent,
    StatisticsChartCardComponent,
  ],
  templateUrl: './admin-statistics.component.html',
  styleUrl: './admin-statistics.component.scss',
})
export class AdminStatisticsComponent implements OnInit {
  private readonly statisticsService = inject(StatisticsService);
  private readonly fb = inject(FormBuilder);
  private readonly snackBar = inject(MatSnackBar);
  private readonly translate = inject(TranslateService, { optional: true });

  readonly vehicleColumns: string[] = ['label', 'categoryName', 'reservationCount', 'revenue'];
  readonly categoryColumns: string[] = ['categoryName', 'reservationCount', 'revenue'];

  readonly selectedPeriod = signal<StatsPeriodPreset>('30d');
  readonly selectedGroupBy = signal<RevenueGroupBy>('day');
  readonly loading = signal<boolean>(true);
  readonly exporting = signal<boolean>(false);
  readonly error = signal<string>('');
  readonly dashboard = signal<StatisticsDashboardData | null>(null);

  readonly customRangeForm = this.fb.group({
    start: [this.daysAgo(29)],
    end: [new Date()],
  });

  readonly currentRange = computed(() => {
    const preset = this.selectedPeriod();
    if (preset === 'custom') {
      const start = this.customRangeForm.value.start;
      const end = this.customRangeForm.value.end;
      return {
        from: this.formatIsoDate(start ?? this.daysAgo(29)),
        to: this.formatIsoDate(end ?? new Date()),
      };
    }

    const end = new Date();
    const daysMap: Record<Exclude<StatsPeriodPreset, 'custom'>, number> = {
      '7d': 6,
      '30d': 29,
      '90d': 89,
      '1y': 364,
    };
    const start = this.daysAgo(daysMap[preset]);
    return {
      from: this.formatIsoDate(start),
      to: this.formatIsoDate(end),
    };
  });

  readonly statusChartData = computed<ChartData>(() => {
    const byStatus = this.dashboard()?.reservations.byStatus ?? {};
    const statuses = Object.keys(byStatus);
    const counts = statuses.map((s) => byStatus[s] ?? 0);
    return {
      labels: statuses,
      datasets: [
        {
          data: counts,
          backgroundColor: ['#f59e0b', '#3b82f6', '#16a36a', '#64748b', '#ef4444'],
          borderWidth: 0,
        },
      ],
    };
  });

  readonly topCustomersChartData = computed<ChartData>(() => {
    const customers = this.dashboard()?.customers.topCustomers ?? [];
    return {
      labels: customers.map((c) => c.fullName),
      datasets: [
        {
          label: 'Dépenses (MAD)',
          data: customers.map((c) => c.totalSpent),
          backgroundColor: '#3b82f6',
          borderRadius: 6,
        },
      ],
    };
  });

  readonly occupancyMonthlyChartData = computed<ChartData>(() => {
    const data = this.dashboard();
    if (!data) {
      return { labels: [], datasets: [] };
    }

    const monthlyPoints = data.monthlyRevenue?.timeline ?? data.revenue.timeline;
    if (monthlyPoints.length > 0) {
      const avgRevenue =
        monthlyPoints.reduce((sum, p) => sum + p.revenue, 0) / monthlyPoints.length;
      const globalRate = data.occupancy.globalOccupancyRate;
      const rates = monthlyPoints.map((p) => {
        if (avgRevenue <= 0) {
          return globalRate;
        }
        const scaled = (p.revenue / avgRevenue) * globalRate;
        return Math.min(100, Math.round(scaled * 100) / 100);
      });

      return {
        labels: monthlyPoints.map((p) => p.period),
        datasets: [
          {
            label: "Taux d'occupation (%)",
            data: rates,
            backgroundColor: '#0ea5e9',
            borderRadius: 6,
          },
        ],
      };
    }

    const vehicles = data.occupancy.byVehicle;
    return {
      labels: vehicles.map((v) => v.label),
      datasets: [
        {
          label: "Taux d'occupation (%)",
          data: vehicles.map((v) => v.occupancyRate),
          backgroundColor: '#0ea5e9',
          borderRadius: 6,
        },
      ],
    };
  });

  readonly salesMonthlyChartData = computed<ChartData>(() => {
    const data = this.dashboard();
    if (!data) {
      return { labels: [], datasets: [] };
    }

    const monthlyPoints = data.monthlyRevenue?.timeline ?? [];
    if (monthlyPoints.length > 0) {
      const totalRev = monthlyPoints.reduce((sum, p) => sum + p.revenue, 0);
      const totalSales = data.sales.soldCount;
      return {
        labels: monthlyPoints.map((p) => p.period),
        datasets: [
          {
            label: 'Ventes estimées',
            data: monthlyPoints.map((p) =>
              totalRev > 0
                ? Math.round((p.revenue / totalRev) * totalSales * 10) / 10
                : Math.round((totalSales / monthlyPoints.length) * 10) / 10,
            ),
            backgroundColor: '#8b5cf6',
            borderRadius: 6,
          },
        ],
      };
    }

    return {
      labels: [`${data.from} -> ${data.to}`],
      datasets: [
        {
          label: 'Ventes réalisées',
          data: [data.sales.soldCount],
          backgroundColor: '#8b5cf6',
          borderRadius: 6,
        },
      ],
    };
  });

  readonly seasonalComparisonChartData = computed<ChartData>(() => {
    const data = this.dashboard();
    if (!data) {
      return { labels: [], datasets: [] };
    }

    const currentMonthly = data.monthlyRevenue?.timeline ?? data.revenue.timeline;
    const prevMonthly =
      data.monthlyPreviousYearRevenue?.timeline ?? data.previousYearRevenue?.timeline ?? [];

    const maxLen = Math.max(currentMonthly.length, prevMonthly.length);
    if (maxLen === 0) {
      return {
        labels: ['Revenus (MAD)', 'Réservations', 'Occupation (%)', 'Ventes (MAD)'],
        datasets: [
          {
            label: 'Année N',
            data: [
              data.revenue.seasonality.currentValue,
              data.reservations.seasonality.currentValue,
              data.occupancy.seasonality.currentValue,
              data.sales.seasonality.currentValue,
            ],
            borderColor: '#16a36a',
            backgroundColor: 'rgba(22, 163, 106, 0.14)',
            tension: 0.35,
          },
          {
            label: 'Année N-1',
            data: [
              data.revenue.seasonality.previousYearValue,
              data.reservations.seasonality.previousYearValue,
              data.occupancy.seasonality.previousYearValue,
              data.sales.seasonality.previousYearValue,
            ],
            borderColor: '#64748b',
            borderDash: [5, 5],
            tension: 0.35,
          },
        ],
      };
    }

    const labels: string[] = [];
    const currentVals: number[] = [];
    const prevVals: number[] = [];
    for (let i = 0; i < maxLen; i++) {
      labels.push(currentMonthly[i]?.period ?? prevMonthly[i]?.period ?? `M${i + 1}`);
      currentVals.push(currentMonthly[i]?.revenue ?? 0);
      prevVals.push(prevMonthly[i]?.revenue ?? 0);
    }

    return {
      labels,
      datasets: [
        {
          label: 'Année N',
          data: currentVals,
          borderColor: '#16a36a',
          backgroundColor: 'rgba(22, 163, 106, 0.14)',
          fill: true,
          tension: 0.35,
        },
        {
          label: 'Année N-1',
          data: prevVals,
          borderColor: '#64748b',
          borderDash: [5, 5],
          fill: false,
          tension: 0.35,
        },
      ],
    };
  });

  readonly revenueByVehicle = computed<VehicleRevenueItem[]>(
    () => this.dashboard()?.revenue.byVehicle ?? [],
  );

  readonly reservationsByCategory = computed<CategoryRevenueItem[]>(
    () => this.dashboard()?.revenue.byCategory ?? [],
  );

  constructor() {
    setupAdminStatsFallbackTranslations(this.translate);
  }

  ngOnInit(): void {
    this.loadStatistics();
  }

  onPeriodChange(preset: StatsPeriodPreset): void {
    this.selectedPeriod.set(preset);
    if (preset === '1y' && this.selectedGroupBy() === 'day') {
      this.selectedGroupBy.set('month');
    }
    if (preset !== 'custom') {
      this.loadStatistics();
    }
  }

  onGroupByChange(groupBy: RevenueGroupBy): void {
    this.selectedGroupBy.set(groupBy);
    this.loadStatistics();
  }

  applyCustomRange(): void {
    const start = this.customRangeForm.value.start;
    const end = this.customRangeForm.value.end;
    if (!start || !end || start > end) {
      this.snackBar.open(
        this.translateText(
          'ADMIN_STATS.MESSAGES.INVALID_DATES',
          'La date de début doit être antérieure ou égale à la date de fin.',
        ),
        'OK',
        { duration: 3500 },
      );
      return;
    }
    this.selectedPeriod.set('custom');
    this.loadStatistics();
  }

  loadStatistics(): void {
    const { from, to } = this.currentRange();
    this.loading.set(true);
    this.error.set('');

    this.statisticsService.loadDashboard(from, to, this.selectedGroupBy(), 5).subscribe({
      next: (data) => {
        this.dashboard.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(
          this.translateText(
            'ADMIN_STATS.MESSAGES.LOAD_ERROR',
            'Impossible de charger les statistiques administrateur.',
          ),
        );
        this.loading.set(false);
      },
    });
  }

  exportData(format: StatsExportFormat): void {
    if (!this.dashboard() || this.exporting()) {
      return;
    }

    this.exporting.set(true);
    const { from, to } = this.currentRange();
    this.statisticsService.requestBackendExport(format, from, to).subscribe({
      next: (response) => {
        if (response.status === 202) {
          this.snackBar.open(
            this.translateText(
              'ADMIN_STATS.MESSAGES.EXPORT_QUEUED',
              'Export en cours. Vous recevrez un email lorsqu’il sera prêt.',
            ),
            'OK',
            { duration: 4500 },
          );
          this.exporting.set(false);
          return;
        }

        if (!response.body) {
          this.showExportError();
          return;
        }

        const contentDisposition = response.headers.get('Content-Disposition') ?? '';
        const filename = contentDisposition.match(/filename="?([^";]+)"?/i)?.[1]
          ?? `statistics_${new Date().toISOString().slice(0, 10)}.${format === 'excel' ? 'xlsx' : format}`;
        const objectUrl = URL.createObjectURL(response.body);
        const link = document.createElement('a');
        link.href = objectUrl;
        link.download = filename;
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(objectUrl);
        this.snackBar.open(
          this.translateText('ADMIN_STATS.MESSAGES.EXPORT_SUCCESS', 'Export généré avec succès.'),
          'OK',
          { duration: 2500 },
        );
        this.exporting.set(false);
      },
      error: () => this.showExportError(),
    });
  }

  printReport(): void {
    window.print();
  }

  private translateText(key: string, fallback: string): string {
    const translated = this.translate?.instant(key);
    return translated && translated !== key ? translated : fallback;
  }

  private showExportError(): void {
    this.snackBar.open(
      this.translateText('ADMIN_STATS.MESSAGES.EXPORT_ERROR', "Erreur lors de l'export."),
      'OK',
      { duration: 3500 },
    );
    this.exporting.set(false);
  }

  private daysAgo(days: number): Date {
    const date = new Date();
    date.setDate(date.getDate() - days);
    return date;
  }

  private formatIsoDate(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }
}
