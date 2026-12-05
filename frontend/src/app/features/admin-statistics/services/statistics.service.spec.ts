import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { StatisticsService } from './statistics.service';
import {
  CustomerStatsResponse,
  OccupancyStatsResponse,
  ReservationStatsResponse,
  RevenueStatsResponse,
  SalesStatsResponse,
  StatisticsDashboardData,
  TopVehicleStats,
} from '../models/statistics.model';

describe('StatisticsService', () => {
  let service: StatisticsService;
  let httpMock: HttpTestingController;

  const mockRevenue: RevenueStatsResponse = {
    from: '2026-01-01',
    to: '2026-01-31',
    groupBy: 'day',
    totalRevenue: 15000,
    transactionCount: 5,
    timeline: [{ period: '2026-01-10', revenue: 15000, paymentCount: 5 }],
    byVehicle: [
      {
        vehicleId: 1,
        label: 'Toyota RAV4 (2024)',
        categoryName: 'SUV',
        revenue: 15000,
        reservationCount: 5,
      },
    ],
    byCategory: [{ categoryId: 1, categoryName: 'SUV', revenue: 15000, reservationCount: 5 }],
    seasonality: {
      currentValue: 15000,
      previousYearValue: 10000,
      changeAmount: 5000,
      changePercentage: 50,
    },
  };

  const mockReservations: ReservationStatsResponse = {
    from: '2026-01-01',
    to: '2026-01-31',
    totalCount: 6,
    cancelledCount: 1,
    cancellationRate: 16.67,
    averageDurationDays: 4.5,
    byStatus: { PENDING: 1, CONFIRMED: 2, ACTIVE: 1, COMPLETED: 1, CANCELLED: 1 },
    seasonality: { currentValue: 6, previousYearValue: 4, changeAmount: 2, changePercentage: 50 },
  };

  const mockTopVehicles: TopVehicleStats[] = [
    {
      vehicleId: 1,
      brand: 'Toyota',
      modele: 'RAV4',
      annee: 2024,
      categoryName: 'SUV',
      ville: 'Casablanca',
      reservationCount: 5,
      totalRevenue: 15000,
    },
  ];

  const mockCustomers: CustomerStatsResponse = {
    limit: 5,
    totalCustomers: 20,
    activeCustomers: 12,
    newCustomersLast30Days: 4,
    topCustomers: [
      {
        userId: 10,
        fullName: 'Sara Alami',
        email: 'sara@locavite.ma',
        reservationCount: 3,
        totalSpent: 9000,
      },
    ],
  };

  const mockOccupancy: OccupancyStatsResponse = {
    from: '2026-01-01',
    to: '2026-01-31',
    periodDays: 31,
    vehicleCount: 4,
    globalOccupancyRate: 52.5,
    byVehicle: [
      {
        vehicleId: 1,
        label: 'Toyota RAV4 (2024)',
        categoryName: 'SUV',
        occupiedDays: 16,
        totalDays: 31,
        occupancyRate: 51.61,
      },
    ],
    seasonality: { currentValue: 52.5, previousYearValue: 40, changeAmount: 12.5, changePercentage: 31.25 },
  };

  const mockSales: SalesStatsResponse = {
    from: '2026-01-01',
    to: '2026-01-31',
    totalListings: 5,
    activeListings: 3,
    soldCount: 2,
    totalSalesRevenue: 450000,
    averageSaleAmount: 225000,
    averageTimeToSellDays: 12,
    seasonality: {
      currentValue: 450000,
      previousYearValue: 300000,
      changeAmount: 150000,
      changePercentage: 50,
    },
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(StatisticsService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should fetch dashboard endpoints via loadDashboard', () => {
    let result: StatisticsDashboardData | undefined;
    service.loadDashboard('2026-01-01', '2026-01-31', 'day', 5).subscribe((data) => {
      result = data;
    });

    const revCurrent = httpMock.expectOne(
      '/api/admin/stats/revenue?from=2026-01-01&to=2026-01-31&groupBy=day',
    );
    const revPrev = httpMock.expectOne(
      '/api/admin/stats/revenue?from=2025-01-01&to=2025-01-31&groupBy=day',
    );
    const revMonthly = httpMock.expectOne(
      '/api/admin/stats/revenue?from=2025-01-31&to=2026-01-31&groupBy=month',
    );
    const revMonthlyPrev = httpMock.expectOne(
      '/api/admin/stats/revenue?from=2024-01-31&to=2025-01-31&groupBy=month',
    );
    const resReq = httpMock.expectOne('/api/admin/stats/reservations?from=2026-01-01&to=2026-01-31');
    const topVehReq = httpMock.expectOne('/api/admin/stats/vehicles/top?limit=5');
    const topCustReq = httpMock.expectOne('/api/admin/stats/customers/top?limit=5');
    const occReq = httpMock.expectOne('/api/admin/stats/occupancy?from=2026-01-01&to=2026-01-31');
    const salesReq = httpMock.expectOne('/api/admin/stats/sales?from=2026-01-01&to=2026-01-31');

    revCurrent.flush(mockRevenue);
    revPrev.flush(mockRevenue);
    revMonthly.flush(mockRevenue);
    revMonthlyPrev.flush(mockRevenue);
    resReq.flush(mockReservations);
    topVehReq.flush(mockTopVehicles);
    topCustReq.flush(mockCustomers);
    occReq.flush(mockOccupancy);
    salesReq.flush(mockSales);

    expect(result).toBeDefined();
    expect(result?.revenue.totalRevenue).toBe(15000);
    expect(result?.topVehicles.length).toBe(1);
    expect(result?.sales.soldCount).toBe(2);
  });

  it('should request the backend report export with the selected period and format', () => {
    service.requestBackendExport('excel', '2026-01-01', '2026-01-31').subscribe();

    const request = httpMock.expectOne(
      '/api/admin/export/statistics?format=excel&from=2026-01-01&to=2026-01-31',
    );
    expect(request.request.method).toBe('GET');
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['xlsx']), { status: 200, statusText: 'OK' });
  });

  it('should trigger CSV download and generate valid CSV content', () => {
    const anchorMock = document.createElement('a');
    const clickSpy = spyOn(anchorMock, 'click');
    const removeSpy = spyOn(anchorMock, 'remove').and.callThrough();
    const createElSpy = spyOn(document, 'createElement').and.returnValue(anchorMock);
    const appendSpy = spyOn(document.body, 'appendChild').and.callThrough();
    const createUrlSpy = spyOn(URL, 'createObjectURL').and.returnValue('blob:mock-csv');
    const revokeSpy = spyOn(URL, 'revokeObjectURL');

    const dashboard: StatisticsDashboardData = {
      from: '2026-01-01',
      to: '2026-01-31',
      groupBy: 'day',
      revenue: mockRevenue,
      previousYearRevenue: mockRevenue,
      monthlyRevenue: mockRevenue,
      monthlyPreviousYearRevenue: mockRevenue,
      reservations: mockReservations,
      topVehicles: mockTopVehicles,
      customers: mockCustomers,
      occupancy: mockOccupancy,
      sales: mockSales,
    };

    const csv = service.exportCsv(dashboard);

    expect(createElSpy).toHaveBeenCalledWith('a');
    expect(appendSpy).toHaveBeenCalledWith(anchorMock);
    expect(createUrlSpy).toHaveBeenCalled();
    expect(anchorMock.download).toBe('locavite-statistics-2026-01-01-to-2026-01-31.csv');
    expect(clickSpy).toHaveBeenCalled();
    expect(removeSpy).toHaveBeenCalled();
    expect(revokeSpy).toHaveBeenCalledWith('blob:mock-csv');
    expect(csv).toContain('"Revenu total (MAD)","15000.00"');
    expect(csv).toContain('"Toyota RAV4","5"');
  });
});
