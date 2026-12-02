package ma.locavite.admin.service;

import ma.locavite.admin.dto.stats.CustomerStatsResponse;
import ma.locavite.admin.dto.stats.OccupancyStatsResponse;
import ma.locavite.admin.dto.stats.ReservationStatsResponse;
import ma.locavite.admin.dto.stats.RevenueStatsResponse;
import ma.locavite.admin.dto.stats.SalesStatsResponse;
import ma.locavite.admin.dto.stats.TopVehicleStats;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.catalog.domain.Brand;
import ma.locavite.catalog.domain.Category;
import ma.locavite.payment.domain.Payment;
import ma.locavite.payment.domain.PaymentStatus;
import ma.locavite.payment.repository.PaymentRepository;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.repository.ReservationRepository;
import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.domain.SaleStatus;
import ma.locavite.sale.repository.SaleListingRepository;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.domain.VehicleStatus;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatisticsServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SaleListingRepository saleListingRepository;

    @InjectMocks
    private StatisticsService statisticsService;

    private Vehicle daciaLogan;
    private Vehicle toyotaRav4;

    @BeforeEach
    void setUp() {
        Brand dacia = new Brand();
        dacia.setId(1L);
        dacia.setName("Dacia");

        Brand toyota = new Brand();
        toyota.setId(2L);
        toyota.setName("Toyota");

        Category city = new Category();
        city.setId(10L);
        city.setName("Citadine");

        Category suv = new Category();
        suv.setId(20L);
        suv.setName("SUV");

        daciaLogan = new Vehicle();
        daciaLogan.setId(1L);
        daciaLogan.setBrand(dacia);
        daciaLogan.setCategory(city);
        daciaLogan.setModele("Logan");
        daciaLogan.setAnnee(2023);
        daciaLogan.setVille("Casablanca");

        toyotaRav4 = new Vehicle();
        toyotaRav4.setId(2L);
        toyotaRav4.setBrand(toyota);
        toyotaRav4.setCategory(suv);
        toyotaRav4.setModele("RAV4");
        toyotaRav4.setAnnee(2024);
        toyotaRav4.setVille("Rabat");
    }

    @Test
    @DisplayName("Calcule correctement les revenus totaux, par véhicule/catégorie, la saisonnalité et groupBy day/week/month")
    void shouldComputeRevenueStatsWithGroupByDayWeekMonth() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 2, 28);

        Payment p1 = payment(1L, new BigDecimal("1000.00"), "2026-01-05T10:00:00Z");
        Payment p2 = payment(2L, new BigDecimal("500.00"), "2026-01-05T14:00:00Z");
        Payment p3 = payment(3L, new BigDecimal("1500.00"), "2026-02-10T09:00:00Z");

        when(paymentRepository.findSuccessfulPaymentsBetween(any(), any())).thenReturn(List.of(p1, p2, p3));
        when(paymentRepository.aggregateRevenueByVehicleBetween(any(), any())).thenReturn(List.of(
                new Object[]{2L, new BigDecimal("2000.00"), 2L},
                new Object[]{1L, new BigDecimal("1000.00"), 1L}
        ));
        when(paymentRepository.aggregateRevenueByCategoryBetween(any(), any())).thenReturn(List.of(
                new Object[]{20L, "SUV", new BigDecimal("2000.00"), 2L},
                new Object[]{10L, "Citadine", new BigDecimal("1000.00"), 1L}
        ));
        when(vehicleRepository.findAllById(any())).thenReturn(List.of(daciaLogan, toyotaRav4));
        when(paymentRepository.sumSuccessfulRevenueBetween(any(), any())).thenReturn(new BigDecimal("2000.00"));

        RevenueStatsResponse daily = statisticsService.getRevenueStats(from, to, "day");
        assertThat(daily.totalRevenue()).isEqualByComparingTo("3000.00");
        assertThat(daily.transactionCount()).isEqualTo(3);
        assertThat(daily.timeline()).hasSize(2);
        assertThat(daily.timeline().get(0).period()).isEqualTo("2026-01-05");
        assertThat(daily.timeline().get(0).revenue()).isEqualByComparingTo("1500.00");
        assertThat(daily.timeline().get(1).period()).isEqualTo("2026-02-10");
        assertThat(daily.byVehicle()).hasSize(2);
        assertThat(daily.byCategory()).hasSize(2);
        assertThat(daily.seasonality().currentValue()).isEqualByComparingTo("3000.00");
        assertThat(daily.seasonality().previousYearValue()).isEqualByComparingTo("2000.00");
        assertThat(daily.seasonality().changePercentage()).isEqualTo(50.0);

        RevenueStatsResponse weekly = statisticsService.getRevenueStats(from, to, "week");
        assertThat(weekly.groupBy()).isEqualTo("week");
        assertThat(weekly.timeline()).hasSize(2);
        assertThat(weekly.timeline().get(0).period()).isEqualTo("2026-W02");
        assertThat(weekly.timeline().get(1).period()).isEqualTo("2026-W07");

        RevenueStatsResponse monthly = statisticsService.getRevenueStats(from, to, "month");
        assertThat(monthly.groupBy()).isEqualTo("month");
        assertThat(monthly.timeline()).hasSize(2);
        assertThat(monthly.timeline().get(0).period()).isEqualTo("2026-01");
        assertThat(monthly.timeline().get(0).revenue()).isEqualByComparingTo("1500.00");
        assertThat(monthly.timeline().get(1).period()).isEqualTo("2026-02");
        assertThat(monthly.timeline().get(1).revenue()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("Rejette un groupBy invalide ou une plage de dates inversée")
    void shouldRejectInvalidInputs() {
        LocalDate from = LocalDate.of(2026, 2, 10);
        LocalDate to = LocalDate.of(2026, 2, 1);

        assertThatThrownBy(() -> statisticsService.getRevenueStats(from, to, "day"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> statisticsService.getRevenueStats(to, from, "year"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> statisticsService.getTopVehicles(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Retourne le top 5 des véhicules triés par réservations et revenus")
    void shouldReturnTop5Vehicles() {
        List<Object[]> rows = List.of(
                new Object[]{2L, 12L, new BigDecimal("6000.00")},
                new Object[]{1L, 8L, new BigDecimal("2400.00")}
        );
        when(reservationRepository.aggregateTopVehicles(PageRequest.of(0, 5))).thenReturn(rows);
        when(vehicleRepository.findAllById(List.of(2L, 1L))).thenReturn(List.of(toyotaRav4, daciaLogan));
        when(paymentRepository.aggregateSuccessfulRevenueByVehicleAll()).thenReturn(List.of(
                new Object[]{2L, new BigDecimal("6200.00")},
                new Object[]{1L, new BigDecimal("2400.00")}
        ));

        List<TopVehicleStats> top = statisticsService.getTopVehicles(5);

        assertThat(top).hasSize(2);
        assertThat(top.get(0).brand()).isEqualTo("Toyota");
        assertThat(top.get(0).reservationCount()).isEqualTo(12L);
        assertThat(top.get(0).totalRevenue()).isEqualByComparingTo("6200.00");
        assertThat(top.get(1).modele()).isEqualTo("Logan");
    }

    @Test
    @DisplayName("Calcule les métriques de réservations, durée moyenne et taux d'annulation")
    void shouldComputeReservationStats() {
        LocalDate from = LocalDate.of(2026, 3, 1);
        LocalDate to = LocalDate.of(2026, 3, 31);

        Reservation r1 = reservation(1L, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 6), ReservationStatus.COMPLETED);
        Reservation r2 = reservation(1L, LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), ReservationStatus.CANCELLED);

        when(reservationRepository.findReservationsOverlappingPeriod(from, to)).thenReturn(List.of(r1, r2));
        when(reservationRepository.findReservationsOverlappingPeriod(from.minusYears(1), to.minusYears(1)))
                .thenReturn(List.of(r1));

        ReservationStatsResponse stats = statisticsService.getReservationStats(from, to);

        assertThat(stats.totalCount()).isEqualTo(2);
        assertThat(stats.cancelledCount()).isEqualTo(1);
        assertThat(stats.cancellationRate()).isEqualTo(50.0);
        assertThat(stats.averageDurationDays()).isEqualTo(3.0);
        assertThat(stats.byStatus().get("COMPLETED")).isEqualTo(1L);
        assertThat(stats.byStatus().get("CANCELLED")).isEqualTo(1L);
        assertThat(stats.seasonality().changePercentage()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Calcule le taux d'occupation par véhicule et global sans double comptage")
    void shouldComputeOccupancyStats() {
        LocalDate from = LocalDate.of(2026, 4, 1);
        LocalDate to = LocalDate.of(2026, 4, 10);

        Reservation r1 = reservation(1L, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 5), ReservationStatus.CONFIRMED);
        Reservation r2 = reservation(1L, LocalDate.of(2026, 4, 4), LocalDate.of(2026, 4, 6), ReservationStatus.ACTIVE);

        when(vehicleRepository.findByStatutNot(VehicleStatus.ARCHIVED)).thenReturn(List.of(daciaLogan, toyotaRav4));
        when(reservationRepository.findOccupancyReservations(from, to)).thenReturn(List.of(r1, r2));
        when(reservationRepository.findOccupancyReservations(from.minusYears(1), to.minusYears(1))).thenReturn(List.of());

        OccupancyStatsResponse occ = statisticsService.getOccupancyStats(from, to);

        assertThat(occ.periodDays()).isEqualTo(10);
        assertThat(occ.vehicleCount()).isEqualTo(2);
        assertThat(occ.globalOccupancyRate()).isEqualTo(30.0);
        assertThat(occ.byVehicle().get(0).occupiedDays()).isEqualTo(6);
        assertThat(occ.byVehicle().get(0).occupancyRate()).isEqualTo(60.0);
        assertThat(occ.byVehicle().get(1).occupiedDays()).isEqualTo(0);
    }

    @Test
    @DisplayName("Calcule les KPIs clients et les ventes avec délai moyen de vente")
    void shouldComputeCustomerAndSalesStats() {
        User u1 = User.builder().id(10L).nom("Alami").prenom("Sara").email("sara@locavite.ma").build();
        when(userRepository.countClients()).thenReturn(25L);
        when(userRepository.countNewClientsSince(any(LocalDateTime.class))).thenReturn(6L);
        when(reservationRepository.countDistinctActiveCustomers()).thenReturn(14L);
        when(paymentRepository.aggregateTopSpendingCustomers(PageRequest.of(0, 5))).thenReturn(
                List.<Object[]>of(new Object[]{10L, 4L, new BigDecimal("4200.00")})
        );
        when(userRepository.findAllById(List.of(10L))).thenReturn(List.of(u1));

        CustomerStatsResponse cust = statisticsService.getTopCustomers(5);
        assertThat(cust.totalCustomers()).isEqualTo(25L);
        assertThat(cust.activeCustomers()).isEqualTo(14L);
        assertThat(cust.newCustomersLast30Days()).isEqualTo(6L);
        assertThat(cust.topCustomers()).hasSize(1);
        assertThat(cust.topCustomers().get(0).fullName()).isEqualTo("Sara Alami");

        LocalDate from = LocalDate.of(2026, 5, 1);
        LocalDate to = LocalDate.of(2026, 5, 31);

        SaleListing sold = new SaleListing();
        sold.setStatut(SaleStatus.SOLD);
        sold.setPrixVente(new BigDecimal("180000.00"));
        sold.setPublishedAt(Instant.parse("2026-05-01T00:00:00Z"));
        sold.setSoldAt(Instant.parse("2026-05-11T00:00:00Z"));

        SaleListing active = new SaleListing();
        active.setStatut(SaleStatus.PUBLISHED);
        active.setPrixVente(new BigDecimal("210000.00"));

        when(saleListingRepository.findByDeletedFalse()).thenReturn(List.of(sold, active));

        SalesStatsResponse sales = statisticsService.getSalesStats(from, to);
        assertThat(sales.totalListings()).isEqualTo(2);
        assertThat(sales.activeListings()).isEqualTo(1);
        assertThat(sales.soldCount()).isEqualTo(1);
        assertThat(sales.averageSaleAmount()).isEqualByComparingTo("180000.00");
        assertThat(sales.averageTimeToSellDays()).isEqualTo(10.0);
    }

    private Payment payment(Long id, BigDecimal amount, String paidAtIso) {
        Payment p = new Payment();
        p.setId(id);
        p.setMontant(amount);
        p.setStatut(PaymentStatus.SUCCESS);
        p.setPaidAt(Instant.parse(paidAtIso));
        return p;
    }

    private Reservation reservation(Long vehicleId, LocalDate debut, LocalDate fin, ReservationStatus statut) {
        Reservation r = new Reservation();
        r.setVehicleId(vehicleId);
        r.setDateDebut(debut);
        r.setDateFin(fin);
        r.setStatut(statut);
        return r;
    }
}
