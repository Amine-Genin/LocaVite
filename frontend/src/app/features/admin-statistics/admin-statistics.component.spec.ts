import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpResponse } from '@angular/common/http';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { provideCharts, withDefaultRegisterables } from 'ng2-charts';
import { of, throwError } from 'rxjs';

import { AdminStatisticsComponent } from './admin-statistics.component';
import { StatisticsDashboardData } from './models/statistics.model';
import { StatisticsService } from './services/statistics.service';

describe('AdminStatisticsComponent', () => {
  let component: AdminStatisticsComponent;
  let fixture: ComponentFixture<AdminStatisticsComponent>;
  let statsServiceMock: jasmine.SpyObj<StatisticsService>;

  const createDashboard = (revenueTotal = 25000): StatisticsDashboardData => ({
    from: '2026-05-01',
    to: '2026-05-30',
    groupBy: 'day',
    revenue: {
      from: '2026-05-01',
      to: '2026-05-30',
      groupBy: 'day',
      totalRevenue: revenueTotal,
      transactionCount: 8,
      timeline: [
        { period: '2026-05-05', revenue: revenueTotal * 0.4, paymentCount: 3 },
        { period: '2026-05-20', revenue: revenueTotal * 0.6, paymentCount: 5 },
      ],
      byVehicle: [
        {
          vehicleId: 1,
          label: 'Toyota RAV4 (2024)',
          categoryName: 'SUV',
          revenue: revenueTotal,
          reservationCount: 8,
        },
      ],
      byCategory: [{ categoryId: 1, categoryName: 'SUV', revenue: revenueTotal, reservationCount: 8 }],
      seasonality: {
        currentValue: revenueTotal,
        previousYearValue: 20000,
        changeAmount: revenueTotal - 20000,
        changePercentage: 25,
      },
    },
    previousYearRevenue: {
      from: '2025-05-01',
      to: '2025-05-30',
      groupBy: 'day',
      totalRevenue: 20000,
      transactionCount: 6,
      timeline: [
        { period: '2025-05-05', revenue: 8000, paymentCount: 2 },
        { period: '2025-05-20', revenue: 12000, paymentCount: 4 },
      ],
      byVehicle: [],
      byCategory: [],
      seasonality: { currentValue: 20000, previousYearValue: 18000, changeAmount: 2000, changePercentage: 11.1 },
    },
    monthlyRevenue: {
      from: '2025-05-30',
      to: '2026-05-30',
      groupBy: 'month',
      totalRevenue: 120000,
      transactionCount: 40,
      timeline: [
        { period: '2026-04', revenue: 50000, paymentCount: 15 },
        { period: '2026-05', revenue: 70000, paymentCount: 25 },
      ],
      byVehicle: [],
      byCategory: [],
      seasonality: { currentValue: 120000, previousYearValue: 95000, changeAmount: 25000, changePercentage: 26.3 },
    },
    monthlyPreviousYearRevenue: {
      from: '2024-05-30',
      to: '2025-05-30',
      groupBy: 'month',
      totalRevenue: 95000,
      transactionCount: 30,
      timeline: [
        { period: '2025-04', revenue: 40000, paymentCount: 12 },
        { period: '2025-05', revenue: 55000, paymentCount: 18 },
      ],
      byVehicle: [],
      byCategory: [],
      seasonality: { currentValue: 95000, previousYearValue: 80000, changeAmount: 15000, changePercentage: 18.7 },
    },
    reservations: {
      from: '2026-05-01',
      to: '2026-05-30',
      totalCount: 10,
      cancelledCount: 1,
      cancellationRate: 10,
      averageDurationDays: 4.2,
      byStatus: { PENDING: 1, CONFIRMED: 3, ACTIVE: 2, COMPLETED: 3, CANCELLED: 1 },
      seasonality: { currentValue: 10, previousYearValue: 8, changeAmount: 2, changePercentage: 25 },
    },
    topVehicles: [
      {
        vehicleId: 1,
        brand: 'Toyota',
        modele: 'RAV4',
        annee: 2024,
        categoryName: 'SUV',
        ville: 'Casablanca',
        reservationCount: 8,
        totalRevenue: revenueTotal,
      },
    ],
    customers: {
      limit: 5,
      totalCustomers: 40,
      activeCustomers: 18,
      newCustomersLast30Days: 6,
      topCustomers: [
        {
          userId: 5,
          fullName: 'Sara Alami',
          email: 'sara@locavite.ma',
          reservationCount: 4,
          totalSpent: 12000,
        },
      ],
    },
    occupancy: {
      from: '2026-05-01',
      to: '2026-05-30',
      periodDays: 30,
      vehicleCount: 5,
      globalOccupancyRate: 64.5,
      byVehicle: [
        {
          vehicleId: 1,
          label: 'Toyota RAV4 (2024)',
          categoryName: 'SUV',
          occupiedDays: 20,
          totalDays: 30,
          occupancyRate: 66.67,
        },
      ],
      seasonality: { currentValue: 64.5, previousYearValue: 50, changeAmount: 14.5, changePercentage: 29 },
    },
    sales: {
      from: '2026-05-01',
      to: '2026-05-30',
      totalListings: 6,
      activeListings: 4,
      soldCount: 2,
      totalSalesRevenue: 460000,
      averageSaleAmount: 230000,
      averageTimeToSellDays: 11.5,
      seasonality: {
        currentValue: 460000,
        previousYearValue: 320000,
        changeAmount: 140000,
        changePercentage: 43.75,
      },
    },
  });

  beforeEach(async () => {
    statsServiceMock = jasmine.createSpyObj('StatisticsService', [
      'loadDashboard',
      'requestBackendExport',
      'exportCsv',
      'exportExcel',
      'exportPdf',
    ]);
    statsServiceMock.loadDashboard.and.returnValue(of(createDashboard()));
    statsServiceMock.requestBackendExport.and.returnValue(
      of(new HttpResponse({ status: 200, body: new Blob(['export']) })),
    );
    statsServiceMock.exportCsv.and.returnValue('csv');
    statsServiceMock.exportExcel.and.resolveTo();
    statsServiceMock.exportPdf.and.resolveTo();

    await TestBed.configureTestingModule({
      imports: [AdminStatisticsComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        provideCharts(withDefaultRegisterables()),
        { provide: StatisticsService, useValue: statsServiceMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AdminStatisticsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should render KPI cards, 7 charts and 2 detail tables', () => {
    expect(component).toBeTruthy();
    const compiled = fixture.nativeElement as HTMLElement;

    expect(compiled.querySelectorAll('canvas').length).toBe(7);
    expect(compiled.querySelector('[data-cy="revenue-by-vehicle-table"]')).toBeTruthy();
    expect(compiled.querySelector('[data-cy="reservations-by-category-table"]')).toBeTruthy();
    expect(compiled.querySelector('[data-cy="kpi-revenue"]')?.textContent).toContain('25');
  });

  it('should refresh charts when period or groupBy changes', () => {
    statsServiceMock.loadDashboard.calls.reset();
    statsServiceMock.loadDashboard.and.returnValue(of(createDashboard(40000)));

    component.onPeriodChange('7d');
    fixture.detectChanges();

    expect(statsServiceMock.loadDashboard).toHaveBeenCalledTimes(1);
    expect(component.selectedPeriod()).toBe('7d');
    expect(component.dashboard()?.revenue.totalRevenue).toBe(40000);

    component.onGroupByChange('month');
    fixture.detectChanges();

    expect(statsServiceMock.loadDashboard).toHaveBeenCalledTimes(2);
    expect(component.selectedGroupBy()).toBe('month');
  });

  it('should apply custom date range when valid', () => {
    statsServiceMock.loadDashboard.calls.reset();
    component.customRangeForm.setValue({
      start: new Date('2026-04-01T00:00:00'),
      end: new Date('2026-04-15T00:00:00'),
    });

    component.applyCustomRange();
    expect(component.selectedPeriod()).toBe('custom');
    expect(statsServiceMock.loadDashboard).toHaveBeenCalledWith('2026-04-01', '2026-04-15', 'day', 5);
  });

  it('should request CSV, Excel and PDF exports from the backend', () => {
    const printSpy = spyOn(window, 'print');

    component.exportData('csv');
    component.exportData('excel');
    component.exportData('pdf');

    expect(statsServiceMock.requestBackendExport).toHaveBeenCalledTimes(3);
    expect(statsServiceMock.requestBackendExport).toHaveBeenCalledWith(
      'csv',
      component.currentRange().from,
      component.currentRange().to,
    );
    expect(statsServiceMock.requestBackendExport).toHaveBeenCalledWith(
      'excel',
      component.currentRange().from,
      component.currentRange().to,
    );
    expect(statsServiceMock.requestBackendExport).toHaveBeenCalledWith(
      'pdf',
      component.currentRange().from,
      component.currentRange().to,
    );

    component.printReport();
    expect(printSpy).toHaveBeenCalled();
  });

  it('should accept queued exports and leave delivery to the completion email', () => {
    statsServiceMock.requestBackendExport.and.returnValue(
      of(new HttpResponse({ status: 202, body: new Blob(['{"status":"PENDING"}']) })),
    );

    component.exportData('csv');

    expect(component.exporting()).toBeFalse();
  });

  it('should display error state if loading fails', () => {
    statsServiceMock.loadDashboard.and.returnValue(throwError(() => new Error('HTTP 500')));
    component.loadStatistics();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('[data-cy="stats-error"]')).toBeTruthy();
  });
});
