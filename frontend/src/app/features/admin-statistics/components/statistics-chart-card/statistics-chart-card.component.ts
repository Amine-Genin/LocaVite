import { Component, computed, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslateModule } from '@ngx-translate/core';
import { ChartData, ChartOptions, ChartType } from 'chart.js';
import { BaseChartDirective } from 'ng2-charts';

@Component({
  selector: 'app-statistics-chart-card',
  standalone: true,
  imports: [CommonModule, MatCardModule, MatIconModule, TranslateModule, BaseChartDirective],
  template: `
    <mat-card class="chart-card" [attr.data-cy]="cyId()">
      <mat-card-header>
        <mat-card-title>{{ titleKey() | translate }}</mat-card-title>
      </mat-card-header>
      <mat-card-content>
        @if (hasData()) {
          <div class="chart-canvas-wrapper">
            <canvas
              baseChart
              [attr.data-cy]="cyId() + '-canvas'"
              [type]="chartType()"
              [data]="chartData()"
              [options]="mergedOptions()"
            ></canvas>
          </div>
        } @else {
          <div class="chart-empty">
            <mat-icon>bar_chart</mat-icon>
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
export class StatisticsChartCardComponent {
  readonly titleKey = input.required<string>();
  readonly cyId = input<string>('stats-chart');
  readonly chartType = input<ChartType>('bar');
  readonly chartData = input.required<ChartData>();
  readonly horizontal = input<boolean>(false);
  readonly maxY = input<number | undefined>(undefined);
  readonly showLegend = input<boolean>(true);

  readonly hasData = computed(() => {
    const data = this.chartData();
    return (data.labels?.length ?? 0) > 0 && data.datasets.some((ds) => ds.data.length > 0);
  });

  readonly mergedOptions = computed<ChartOptions>(() => {
    const type = this.chartType();
    const isDoughnut = type === 'doughnut' || type === 'pie';
    const isHorizontal = this.horizontal() && type === 'bar';

    const base: ChartOptions = {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: {
          display: this.showLegend(),
          position: 'bottom',
        },
      },
    };

    if (isDoughnut) {
      return base;
    }

    if (isHorizontal) {
      return {
        ...base,
        indexAxis: 'y',
        scales: {
          x: {
            beginAtZero: true,
          },
        },
      };
    }

    return {
      ...base,
      scales: {
        y: {
          beginAtZero: true,
          ...(this.maxY() !== undefined ? { max: this.maxY() } : {}),
        },
      },
    };
  });
}
