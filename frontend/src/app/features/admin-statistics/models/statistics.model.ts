export type StatsPeriodPreset = '7d' | '30d' | '90d' | '1y' | 'custom';
export type RevenueGroupBy = 'day' | 'week' | 'month';
export type StatsExportFormat = 'csv' | 'excel' | 'pdf';

export interface SeasonalityComparison {
  currentValue: number;
  previousYearValue: number;
  changeAmount: number;
  changePercentage: number;
}

export interface RevenuePeriodPoint {
  period: string;
  revenue: number;
  paymentCount: number;
}

export interface VehicleRevenueItem {
  vehicleId: number;
  label: string;
  categoryName: string;
  revenue: number;
  reservationCount: number;
}

export interface CategoryRevenueItem {
  categoryId: number;
  categoryName: string;
  revenue: number;
  reservationCount: number;
}

export interface RevenueStatsResponse {
  from: string;
  to: string;
  groupBy: RevenueGroupBy;
  totalRevenue: number;
  transactionCount: number;
  timeline: RevenuePeriodPoint[];
  byVehicle: VehicleRevenueItem[];
  byCategory: CategoryRevenueItem[];
  seasonality: SeasonalityComparison;
}

export interface ReservationStatsResponse {
  from: string;
  to: string;
  totalCount: number;
  cancelledCount: number;
  cancellationRate: number;
  averageDurationDays: number;
  byStatus: Record<string, number>;
  seasonality: SeasonalityComparison;
}

export interface TopVehicleStats {
  vehicleId: number;
  brand: string;
  modele: string;
  annee: number | null;
  categoryName: string;
  ville: string;
  reservationCount: number;
  totalRevenue: number;
}

export interface TopCustomerStats {
  userId: number;
  fullName: string;
  email: string;
  reservationCount: number;
  totalSpent: number;
}

export interface CustomerStatsResponse {
  limit: number;
  totalCustomers: number;
  activeCustomers: number;
  newCustomersLast30Days: number;
  topCustomers: TopCustomerStats[];
}

export interface VehicleOccupancyItem {
  vehicleId: number;
  label: string;
  categoryName: string;
  occupiedDays: number;
  totalDays: number;
  occupancyRate: number;
}

export interface OccupancyStatsResponse {
  from: string;
  to: string;
  periodDays: number;
  vehicleCount: number;
  globalOccupancyRate: number;
  byVehicle: VehicleOccupancyItem[];
  seasonality: SeasonalityComparison;
}

export interface SalesStatsResponse {
  from: string;
  to: string;
  totalListings: number;
  activeListings: number;
  soldCount: number;
  totalSalesRevenue: number;
  averageSaleAmount: number;
  averageTimeToSellDays: number;
  seasonality: SeasonalityComparison;
}

export interface StatisticsDashboardData {
  from: string;
  to: string;
  groupBy: RevenueGroupBy;
  revenue: RevenueStatsResponse;
  previousYearRevenue: RevenueStatsResponse | null;
  monthlyRevenue: RevenueStatsResponse | null;
  monthlyPreviousYearRevenue: RevenueStatsResponse | null;
  reservations: ReservationStatsResponse;
  topVehicles: TopVehicleStats[];
  customers: CustomerStatsResponse;
  occupancy: OccupancyStatsResponse;
  sales: SalesStatsResponse;
}
