import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Observable, catchError, forkJoin, of } from 'rxjs';

import {
  CustomerStatsResponse,
  OccupancyStatsResponse,
  ReservationStatsResponse,
  RevenueGroupBy,
  RevenueStatsResponse,
  SalesStatsResponse,
  StatisticsDashboardData,
  StatsExportFormat,
  TopVehicleStats,
} from '../models/statistics.model';

const ADMIN_STATS_URL = '/api/admin/stats';

@Injectable({ providedIn: 'root' })
export class StatisticsService {
  private readonly http = inject(HttpClient);

  getRevenueStats(
    from: string,
    to: string,
    groupBy: RevenueGroupBy = 'day',
  ): Observable<RevenueStatsResponse> {
    const params = new HttpParams()
      .set('from', from)
      .set('to', to)
      .set('groupBy', groupBy);
    return this.http.get<RevenueStatsResponse>(`${ADMIN_STATS_URL}/revenue`, { params });
  }

  getReservationStats(from: string, to: string): Observable<ReservationStatsResponse> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<ReservationStatsResponse>(`${ADMIN_STATS_URL}/reservations`, { params });
  }

  getTopVehicles(limit = 5): Observable<TopVehicleStats[]> {
    const params = new HttpParams().set('limit', String(limit));
    return this.http.get<TopVehicleStats[]>(`${ADMIN_STATS_URL}/vehicles/top`, { params });
  }

  getTopCustomers(limit = 5): Observable<CustomerStatsResponse> {
    const params = new HttpParams().set('limit', String(limit));
    return this.http.get<CustomerStatsResponse>(`${ADMIN_STATS_URL}/customers/top`, { params });
  }

  getOccupancyStats(from: string, to: string): Observable<OccupancyStatsResponse> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<OccupancyStatsResponse>(`${ADMIN_STATS_URL}/occupancy`, { params });
  }

  getSalesStats(from: string, to: string): Observable<SalesStatsResponse> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<SalesStatsResponse>(`${ADMIN_STATS_URL}/sales`, { params });
  }

  downloadBackendExport(
    format: StatsExportFormat,
    from: string,
    to: string,
  ): Observable<Blob> {
    const params = new HttpParams()
      .set('format', format)
      .set('from', from)
      .set('to', to);
    return this.http.get(`${ADMIN_STATS_URL}/export`, { params, responseType: 'blob' });
  }

  requestBackendExport(
    format: StatsExportFormat,
    from: string,
    to: string,
  ): Observable<HttpResponse<Blob>> {
    const params = new HttpParams()
      .set('format', format)
      .set('from', from)
      .set('to', to);
    return this.http.get('/api/admin/export/statistics', {
      params,
      observe: 'response',
      responseType: 'blob',
    });
  }

  loadDashboard(
    from: string,
    to: string,
    groupBy: RevenueGroupBy = 'day',
    limit = 5,
  ): Observable<StatisticsDashboardData> {
    const prevFrom = this.shiftYear(from, -1);
    const prevTo = this.shiftYear(to, -1);
    const yearlyFrom = this.shiftYear(to, -1);

    return forkJoin({
      from: of(from),
      to: of(to),
      groupBy: of(groupBy),
      revenue: this.getRevenueStats(from, to, groupBy),
      previousYearRevenue: this.getRevenueStats(prevFrom, prevTo, groupBy).pipe(
        catchError(() => of(null)),
      ),
      monthlyRevenue: this.getRevenueStats(yearlyFrom, to, 'month').pipe(
        catchError(() => of(null)),
      ),
      monthlyPreviousYearRevenue: this.getRevenueStats(
        this.shiftYear(yearlyFrom, -1),
        prevTo,
        'month',
      ).pipe(catchError(() => of(null))),
      reservations: this.getReservationStats(from, to),
      topVehicles: this.getTopVehicles(limit),
      customers: this.getTopCustomers(limit),
      occupancy: this.getOccupancyStats(from, to),
      sales: this.getSalesStats(from, to),
    });
  }

  buildCsvContent(data: StatisticsDashboardData): string {
    const rows: (string | number)[][] = [
      ['Section', 'Indicateur', 'Valeur', 'Détails'],
      ['Période', 'Plage analysée', `${data.from} -> ${data.to}`, `Groupement: ${data.groupBy}`],
      [
        'Revenus',
        'Revenu total (MAD)',
        data.revenue.totalRevenue.toFixed(2),
        `Transactions: ${data.revenue.transactionCount} | N vs N-1: ${data.revenue.seasonality.changePercentage}%`,
      ],
      [
        'Réservations',
        'Total réservations',
        data.reservations.totalCount,
        `Annulées: ${data.reservations.cancelledCount} (${data.reservations.cancellationRate}%) | Durée moy: ${data.reservations.averageDurationDays}j`,
      ],
      [
        'Occupation',
        'Taux global (%)',
        data.occupancy.globalOccupancyRate.toFixed(2),
        `Flotte: ${data.occupancy.vehicleCount} véhicules`,
      ],
      [
        'Clients',
        'Total / Actifs / Nouveaux 30j',
        `${data.customers.totalCustomers} / ${data.customers.activeCustomers} / ${data.customers.newCustomersLast30Days}`,
        '',
      ],
      [
        'Ventes',
        'Véhicules vendus',
        data.sales.soldCount,
        `CA Ventes: ${data.sales.totalSalesRevenue.toFixed(2)} MAD | Moy: ${data.sales.averageSaleAmount.toFixed(2)} MAD | Délai moy: ${data.sales.averageTimeToSellDays}j`,
      ],
    ];

    for (const point of data.revenue.timeline) {
      rows.push(['Évolution revenus', point.period, point.revenue.toFixed(2), `${point.paymentCount} paiements`]);
    }
    for (const veh of data.revenue.byVehicle) {
      rows.push(['Revenus par véhicule', veh.label, veh.revenue.toFixed(2), `${veh.reservationCount} réservations`]);
    }
    for (const cat of data.revenue.byCategory) {
      rows.push(['Revenus par catégorie', cat.categoryName, cat.revenue.toFixed(2), `${cat.reservationCount} réservations`]);
    }
    for (const tv of data.topVehicles) {
      rows.push(['Top Véhicules', `${tv.brand} ${tv.modele}`, tv.reservationCount, `${tv.totalRevenue.toFixed(2)} MAD`]);
    }
    for (const tc of data.customers.topCustomers) {
      rows.push(['Top Clients', tc.fullName, tc.totalSpent.toFixed(2), `${tc.reservationCount} rés. (${tc.email})`]);
    }

    const escapeCell = (cell: string | number): string => {
      const raw = String(cell ?? '');
      const safe = /^[=+\-@\t\r]/.test(raw) && Number.isNaN(Number(raw)) ? `'${raw}` : raw;
      return `"${safe.replace(/"/g, '""')}"`;
    };

    return '\uFEFF' + rows.map((row) => row.map(escapeCell).join(',')).join('\n');
  }

  exportCsv(data: StatisticsDashboardData): string {
    const csv = this.buildCsvContent(data);
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    this.triggerFileDownload(blob, `locavite-statistics-${data.from}-to-${data.to}.csv`);
    return csv;
  }

  async exportExcel(data: StatisticsDashboardData): Promise<void> {
    const XLSX = await import('xlsx');
    const workbook = XLSX.utils.book_new();

    const summarySheet = XLSX.utils.aoa_to_sheet([
      ['Section', 'Indicateur', 'Valeur', 'Détails'],
      ['Période', 'Du / Au', `${data.from} -> ${data.to}`, data.groupBy],
      ['Revenus', 'Total (MAD)', data.revenue.totalRevenue, `N vs N-1: ${data.revenue.seasonality.changePercentage}%`],
      ['Réservations', 'Nombre', data.reservations.totalCount, `Annulation: ${data.reservations.cancellationRate}%`],
      ['Occupation', 'Global (%)', data.occupancy.globalOccupancyRate, `${data.occupancy.vehicleCount} véhicules`],
      ['Clients', 'Total / Actifs / Nouveaux', `${data.customers.totalCustomers}/${data.customers.activeCustomers}/${data.customers.newCustomersLast30Days}`, ''],
      ['Ventes', 'Vendus', data.sales.soldCount, `Moy: ${data.sales.averageSaleAmount} MAD | Délai: ${data.sales.averageTimeToSellDays}j`],
    ]);
    XLSX.utils.book_append_sheet(workbook, summarySheet, 'Résumé');

    const timelineSheet = XLSX.utils.json_to_sheet(
      data.revenue.timeline.map((p) => ({
        Période: p.period,
        Revenus_MAD: p.revenue,
        Transactions: p.paymentCount,
      })),
    );
    XLSX.utils.book_append_sheet(workbook, timelineSheet, 'Revenus');

    const byVehicleSheet = XLSX.utils.json_to_sheet(
      data.revenue.byVehicle.map((v) => ({
        Véhicule: v.label,
        Catégorie: v.categoryName,
        Réservations: v.reservationCount,
        Revenus_MAD: v.revenue,
      })),
    );
    XLSX.utils.book_append_sheet(workbook, byVehicleSheet, 'Par Véhicule');

    const byCategorySheet = XLSX.utils.json_to_sheet(
      data.revenue.byCategory.map((c) => ({
        Catégorie: c.categoryName,
        Réservations: c.reservationCount,
        Revenus_MAD: c.revenue,
      })),
    );
    XLSX.utils.book_append_sheet(workbook, byCategorySheet, 'Par Catégorie');

    const topCustSheet = XLSX.utils.json_to_sheet(
      data.customers.topCustomers.map((c) => ({
        Client: c.fullName,
        Email: c.email,
        Réservations: c.reservationCount,
        Dépenses_MAD: c.totalSpent,
      })),
    );
    XLSX.utils.book_append_sheet(workbook, topCustSheet, 'Top Clients');

    XLSX.writeFile(workbook, `locavite-statistics-${data.from}-to-${data.to}.xlsx`);
  }

  async exportPdf(data: StatisticsDashboardData): Promise<void> {
    const { jsPDF } = await import('jspdf');
    const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });

    let y = 18;
    doc.setFontSize(16);
    doc.text('LocaVite - Statistiques Administrateur', 14, y);
    y += 8;
    doc.setFontSize(10);
    doc.text(`Période : ${data.from} au ${data.to} (granularité : ${data.groupBy})`, 14, y);
    y += 10;

    const lines = [
      `Revenu total : ${data.revenue.totalRevenue.toFixed(2)} MAD (N vs N-1 : ${data.revenue.seasonality.changePercentage}%)`,
      `Réservations : ${data.reservations.totalCount} | Annulation : ${data.reservations.cancellationRate}% | Durée moy : ${data.reservations.averageDurationDays} j`,
      `Taux d'occupation global : ${data.occupancy.globalOccupancyRate}% (${data.occupancy.vehicleCount} véhicules)`,
      `Clients : ${data.customers.totalCustomers} total | ${data.customers.activeCustomers} actifs | ${data.customers.newCustomersLast30Days} nouveaux (30j)`,
      `Ventes : ${data.sales.soldCount} vendues | Moy : ${data.sales.averageSaleAmount.toFixed(2)} MAD | Délai : ${data.sales.averageTimeToSellDays} j`,
    ];

    doc.setFontSize(11);
    for (const line of lines) {
      doc.text(line, 14, y);
      y += 7;
    }

    y += 6;
    doc.setFontSize(12);
    doc.text('Top 5 Véhicules', 14, y);
    y += 6;
    doc.setFontSize(10);
    for (const v of data.topVehicles) {
      doc.text(`• ${v.brand} ${v.modele} (${v.categoryName}) : ${v.reservationCount} rés. - ${v.totalRevenue.toFixed(2)} MAD`, 16, y);
      y += 6;
    }

    y += 5;
    doc.setFontSize(12);
    doc.text('Top 5 Clients', 14, y);
    y += 6;
    doc.setFontSize(10);
    for (const c of data.customers.topCustomers) {
      doc.text(`• ${c.fullName} (${c.email}) : ${c.reservationCount} rés. - ${c.totalSpent.toFixed(2)} MAD`, 16, y);
      y += 6;
    }

    doc.save(`locavite-statistics-${data.from}-to-${data.to}.pdf`);
  }

  private triggerFileDownload(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  }

  private shiftYear(isoDate: string, deltaYears: number): string {
    const date = new Date(`${isoDate}T00:00:00Z`);
    if (Number.isNaN(date.getTime())) {
      return isoDate;
    }
    date.setUTCFullYear(date.getUTCFullYear() + deltaYears);
    return date.toISOString().slice(0, 10);
  }
}
