import { Component, computed, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule } from '@ngx-translate/core';
import { ChartConfiguration } from 'chart.js';
import { BaseChartDirective } from 'ng2-charts';

import { RevenuePeriodPoint } from '../../models/statistics.model';

@Component({
  selector: 'app-revenue-chart',
  standalone: true,
  imports: [CommonModule, MatCardModule, MatIconModule, TranslateModule, BaseChartDirective],
  template: `
    <mat-card class="chart-card" data-cy="revenue-chart-card">
      <mat-card-header>
        <mat-card-title>{{ 'ADMIN_STATS.CHARTS.REVENUE_EVOLUTION' | translate }}</mat-card-title>
      </mat-card-header>
      <mat-card-content>
        @if (hasData()) {
          <div class="chart-canvas-wrapper">
            <canvas
              baseChart
              data-cy="revenue-chart-canvas"
              [type]="'line'"
              [data]="chartData()"
              [options]="chartOptions"
            ></canvas>
          </div>
        } @else {
          <div class="chart-empty">
            <mat-icon>show_chart</mat-icon>
            <span>{{ 'ADMIN_STATS.CHARTS.NO_DATA' | translate }}</span>
          </div>
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: [
    `
      .chart-card {
        height: 100%;
      }
      .chart-canvas-wrapper {
        position: relative;
        height: 290px;
        width: 100%;
      }
      .chart-empty {
        height: 290px;
        display: flex;
        flex-direction: column;
        align-items: center;
        justify-content: center;
        gap: 8px;
        color: #6b7280;
      }
    `,
  ],
})
export class RevenueChartComponent {
  readonly currentSeries = input<RevenuePeriodPoint[]>([]);
  readonly previousYearSeries = input<RevenuePeriodPoint[]>([]);
  readonly currentLabel = input<string>('Année N');
  readonly previousLabel = input<string>('Année N-1');

  readonly hasData = computed(
    () => this.currentSeries().length > 0 || this.previousYearSeries().length > 0,
  );

  readonly chartData = computed<ChartConfiguration<'line'>['data']>(() => {
    const current = this.currentSeries();
    const previous = this.previousYearSeries();
    const maxLen = Math.max(current.length, previous.length);

    const labels: string[] = [];
    const currentValues: number[] = [];
    const previousValues: number[] = [];

    for (let i = 0; i < maxLen; i++) {
      labels.push(current[i]?.period ?? previous[i]?.period ?? `#${i + 1}`);
      currentValues.push(current[i]?.revenue ?? 0);
      previousValues.push(previous[i]?.revenue ?? 0);
    }

    return {
      labels,
      datasets: [
        {
          label: this.currentLabel(),
          data: currentValues,
          borderColor: '#16a36a',
          backgroundColor: 'rgba(22, 163, 106, 0.14)',
          fill: true,
          tension: 0.35,
          pointRadius: 3,
        },
        {
          label: this.previousLabel(),
          data: previousValues,
          borderColor: '#64748b',
          backgroundColor: 'rgba(100, 116, 139, 0.08)',
          borderDash: [5, 5],
          fill: false,
          tension: 0.35,
          pointRadius: 3,
        },
      ],
    };
  });

  readonly chartOptions: ChartConfiguration<'line'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    plugins: {
      legend: {
        display: true,
        position: 'bottom',
      },
    },
    scales: {
      y: {
        beginAtZero: true,
      },
    },
  };
}
