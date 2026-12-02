import { Component, computed, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule } from '@ngx-translate/core';
import { ChartConfiguration } from 'chart.js';
import { BaseChartDirective } from 'ng2-charts';

import { TopVehicleStats } from '../../models/statistics.model';

@Component({
  selector: 'app-top-vehicles-chart',
  standalone: true,
  imports: [CommonModule, MatCardModule, MatIconModule, TranslateModule, BaseChartDirective],
  template: `
    <mat-card class="chart-card" data-cy="top-vehicles-chart-card">
      <mat-card-header>
        <mat-card-title>{{ 'ADMIN_STATS.CHARTS.TOP_VEHICLES' | translate }}</mat-card-title>
      </mat-card-header>
      <mat-card-content>
        @if (vehicles().length > 0) {
          <div class="chart-canvas-wrapper">
            <canvas
              baseChart
              data-cy="top-vehicles-chart-canvas"
              [type]="'bar'"
              [data]="chartData()"
              [options]="chartOptions"
            ></canvas>
          </div>
        } @else {
          <div class="chart-empty">
            <mat-icon>directions_car</mat-icon>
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
export class TopVehiclesChartComponent {
  readonly vehicles = input<TopVehicleStats[]>([]);

  readonly chartData = computed<ChartConfiguration<'bar'>['data']>(() => {
    const items = this.vehicles();
    return {
      labels: items.map((v) => `${v.brand} ${v.modele}`),
      datasets: [
        {
          label: 'Réservations',
          data: items.map((v) => v.reservationCount),
          backgroundColor: '#16a36a',
          borderRadius: 6,
        },
      ],
    };
  });

  readonly chartOptions: ChartConfiguration<'bar'>['options'] = {
    indexAxis: 'y',
    responsive: true,
    maintainAspectRatio: false,
    plugins: {
      legend: {
        display: false,
      },
    },
    scales: {
      x: {
        beginAtZero: true,
      },
    },
  };
}
