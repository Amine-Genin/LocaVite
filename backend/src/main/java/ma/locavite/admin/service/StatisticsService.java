package ma.locavite.admin.service;

import ma.locavite.admin.dto.stats.CategoryRevenueItem;
import ma.locavite.admin.dto.stats.CustomerStatsResponse;
import ma.locavite.admin.dto.stats.OccupancyStatsResponse;
import ma.locavite.admin.dto.stats.ReservationStatsResponse;
import ma.locavite.admin.dto.stats.RevenuePeriodPoint;
import ma.locavite.admin.dto.stats.RevenueStatsResponse;
import ma.locavite.admin.dto.stats.SalesStatsResponse;
import ma.locavite.admin.dto.stats.SeasonalityComparison;
import ma.locavite.admin.dto.stats.TopCustomerStats;
import ma.locavite.admin.dto.stats.TopVehicleStats;
import ma.locavite.admin.dto.stats.VehicleOccupancyItem;
import ma.locavite.admin.dto.stats.VehicleRevenueItem;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.common.config.RedisConfig;
import ma.locavite.payment.domain.Payment;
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
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class StatisticsService {

    private static final int DEFAULT_PERIOD_DAYS = 29;
    private static final int MAX_LIMIT = 100;
    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final SaleListingRepository saleListingRepository;

    public StatisticsService(
            PaymentRepository paymentRepository,
            ReservationRepository reservationRepository,
            VehicleRepository vehicleRepository,
            UserRepository userRepository,
            SaleListingRepository saleListingRepository) {
        this.paymentRepository = paymentRepository;
        this.reservationRepository = reservationRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.saleListingRepository = saleListingRepository;
    }

    @Cacheable(
        value = RedisConfig.CACHE_ADMIN_STATS,
        key = "'revenue:' + (#from != null ? #from.toString() : 'default') + ':' + (#to != null ? #to.toString() : 'default') + ':' + (#groupBy != null ? #groupBy.toLowerCase() : 'day')"
    )
    public RevenueStatsResponse getRevenueStats(LocalDate from, LocalDate to, String groupBy) {
        DateRange range = resolveDateRange(from, to);
        String normalizedGroupBy = normalizeGroupBy(groupBy);

        Instant start = toStartInstant(range.from());
        Instant end = toEndInstant(range.to());

        List<Payment> payments = paymentRepository.findSuccessfulPaymentsBetween(start, end);
        BigDecimal totalRevenue = payments.stream()
                .map(Payment::getMontant)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<RevenuePeriodPoint> timeline = buildTimeline(payments, normalizedGroupBy);

        List<Object[]> byVehicleRows = paymentRepository.aggregateRevenueByVehicleBetween(start, end);
        Map<Long, Vehicle> vehicleMap = loadVehicleMap(
                byVehicleRows.stream().map(row -> toLong(row[0])).filter(Objects::nonNull).toList()
        );
        List<VehicleRevenueItem> byVehicle = byVehicleRows.stream()
                .map(row -> {
                    Long vehicleId = toLong(row[0]);
                    Vehicle vehicle = vehicleMap.get(vehicleId);
                    return new VehicleRevenueItem(
                            vehicleId,
                            formatVehicleLabel(vehicle, vehicleId),
                            resolveCategoryName(vehicle),
                            toBigDecimal(row[1]),
                            toLongValue(row[2])
                    );
                })
                .toList();

        List<CategoryRevenueItem> byCategory = paymentRepository.aggregateRevenueByCategoryBetween(start, end).stream()
                .map(row -> new CategoryRevenueItem(
                        toLong(row[0]),
                        row[1] != null ? row[1].toString() : "N/A",
                        toBigDecimal(row[2]),
                        toLongValue(row[3])
                ))
                .toList();

        Instant prevStart = toStartInstant(range.from().minusYears(1));
        Instant prevEnd = toEndInstant(range.to().minusYears(1));
        BigDecimal previousYearRevenue = safeDecimal(paymentRepository.sumSuccessfulRevenueBetween(prevStart, prevEnd));

        return new RevenueStatsResponse(
                range.from(),
                range.to(),
                normalizedGroupBy,
                scaleMoney(totalRevenue),
                payments.size(),
                timeline,
                byVehicle,
                byCategory,
                buildSeasonality(scaleMoney(totalRevenue), scaleMoney(previousYearRevenue))
        );
    }

    @Cacheable(
        value = RedisConfig.CACHE_ADMIN_STATS,
        key = "'reservations:' + (#from != null ? #from.toString() : 'default') + ':' + (#to != null ? #to.toString() : 'default')"
    )
    public ReservationStatsResponse getReservationStats(LocalDate from, LocalDate to) {
        DateRange range = resolveDateRange(from, to);

        List<Reservation> reservations = reservationRepository.findReservationsOverlappingPeriod(range.from(), range.to());
        long totalCount = reservations.size();
        long cancelledCount = reservations.stream()
                .filter(r -> r.getStatut() == ReservationStatus.CANCELLED)
                .count();

        double cancellationRate = totalCount == 0
                ? 0.0
                : round2((cancelledCount * 100.0) / totalCount);

        double averageDurationDays = reservations.isEmpty()
                ? 0.0
                : round2(reservations.stream()
                        .mapToLong(r -> Math.max(1L, ChronoUnit.DAYS.between(r.getDateDebut(), r.getDateFin())))
                        .average()
                        .orElse(0.0));

        Map<ReservationStatus, Long> statusCounts = new EnumMap<>(ReservationStatus.class);
        for (ReservationStatus status : ReservationStatus.values()) {
            statusCounts.put(status, 0L);
        }
        for (Reservation reservation : reservations) {
            if (reservation.getStatut() != null) {
                statusCounts.merge(reservation.getStatut(), 1L, Long::sum);
            }
        }
        Map<String, Long> byStatus = new LinkedHashMap<>();
        statusCounts.forEach((status, count) -> byStatus.put(status.name(), count));

        List<Reservation> previousYearReservations = reservationRepository.findReservationsOverlappingPeriod(
                range.from().minusYears(1),
                range.to().minusYears(1)
        );
        SeasonalityComparison seasonality = buildSeasonality(
                BigDecimal.valueOf(totalCount),
                BigDecimal.valueOf(previousYearReservations.size())
        );

        return new ReservationStatsResponse(
                range.from(),
                range.to(),
                totalCount,
                cancelledCount,
                cancellationRate,
                averageDurationDays,
                byStatus,
                seasonality
        );
    }

    @Cacheable(
        value = RedisConfig.CACHE_ADMIN_STATS,
        key = "'topVehicles:' + #limit"
    )
    public List<TopVehicleStats> getTopVehicles(int limit) {
        int validLimit = validateLimit(limit);
        List<Object[]> topRows = reservationRepository.aggregateTopVehicles(PageRequest.of(0, validLimit));
        if (topRows.isEmpty()) {
            return List.of();
        }

        List<Long> vehicleIds = topRows.stream().map(row -> toLong(row[0])).filter(Objects::nonNull).toList();
        Map<Long, Vehicle> vehicleMap = loadVehicleMap(vehicleIds);
        Map<Long, BigDecimal> paidRevenueByVehicle = paymentRepository.aggregateSuccessfulRevenueByVehicleAll().stream()
                .collect(Collectors.toMap(
                        row -> toLong(row[0]),
                        row -> toBigDecimal(row[1]),
                        BigDecimal::add
                ));

        return topRows.stream()
                .map(row -> {
                    Long vehicleId = toLong(row[0]);
                    long resCount = toLongValue(row[1]);
                    BigDecimal reservationTotal = toBigDecimal(row[2]);
                    BigDecimal paidRevenue = paidRevenueByVehicle.getOrDefault(vehicleId, reservationTotal);
                    Vehicle vehicle = vehicleMap.get(vehicleId);
                    return new TopVehicleStats(
                            vehicleId,
                            resolveBrandName(vehicle),
                            vehicle != null ? vehicle.getModele() : "Unknown",
                            vehicle != null ? vehicle.getAnnee() : null,
                            resolveCategoryName(vehicle),
                            vehicle != null ? vehicle.getVille() : "N/A",
                            resCount,
                            scaleMoney(paidRevenue)
                    );
                })
                .toList();
    }

    @Cacheable(
        value = RedisConfig.CACHE_ADMIN_STATS,
        key = "'topCustomers:' + #limit"
    )
    public CustomerStatsResponse getTopCustomers(int limit) {
        int validLimit = validateLimit(limit);

        long totalCustomers = userRepository.countClients();
        long newCustomersLast30Days = userRepository.countNewClientsSince(LocalDateTime.now(ZoneOffset.UTC).minusDays(30));
        long activeCustomers = reservationRepository.countDistinctActiveCustomers();

        List<Object[]> paymentRows = paymentRepository.aggregateTopSpendingCustomers(PageRequest.of(0, validLimit));
        List<Object[]> sourceRows = !paymentRows.isEmpty()
                ? paymentRows
                : reservationRepository.aggregateCustomerReservations(PageRequest.of(0, validLimit));

        List<Long> userIds = sourceRows.stream().map(row -> toLong(row[0])).filter(Objects::nonNull).toList();
        Map<Long, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<TopCustomerStats> topCustomers = sourceRows.stream()
                .map(row -> {
                    Long userId = toLong(row[0]);
                    long resCount = toLongValue(row[1]);
                    BigDecimal spent = scaleMoney(toBigDecimal(row[2]));
                    User user = userMap.get(userId);
                    String fullName = user != null
                            ? (user.getPrenom() + " " + user.getNom()).trim()
                            : "Client #" + userId;
                    String email = user != null ? user.getEmail() : "N/A";
                    return new TopCustomerStats(userId, fullName, email, resCount, spent);
                })
                .toList();

        return new CustomerStatsResponse(
                validLimit,
                totalCustomers,
                activeCustomers,
                newCustomersLast30Days,
                topCustomers
        );
    }

    @Cacheable(
        value = RedisConfig.CACHE_ADMIN_STATS,
        key = "'occupancy:' + (#from != null ? #from.toString() : 'default') + ':' + (#to != null ? #to.toString() : 'default')"
    )
    public OccupancyStatsResponse getOccupancyStats(LocalDate from, LocalDate to) {
        DateRange range = resolveDateRange(from, to);
        long periodDays = ChronoUnit.DAYS.between(range.from(), range.to()) + 1;

        List<Vehicle> fleet = vehicleRepository.findByStatutNot(VehicleStatus.ARCHIVED);
        List<Reservation> currentReservations = reservationRepository.findOccupancyReservations(range.from(), range.to());

        Map<Long, List<Reservation>> resByVehicle = currentReservations.stream()
                .collect(Collectors.groupingBy(Reservation::getVehicleId));

        List<VehicleOccupancyItem> byVehicle = new ArrayList<>();
        long totalOccupiedVehicleDays = 0;

        for (Vehicle vehicle : fleet) {
            List<Reservation> vehicleReservations = resByVehicle.getOrDefault(vehicle.getId(), List.of());
            long occupiedDays = Math.min(periodDays, calculateMergedOccupiedDays(vehicleReservations, range.from(), range.to()));
            totalOccupiedVehicleDays += occupiedDays;
            double rate = periodDays == 0 ? 0.0 : round2((occupiedDays * 100.0) / periodDays);
            byVehicle.add(new VehicleOccupancyItem(
                    vehicle.getId(),
                    formatVehicleLabel(vehicle, vehicle.getId()),
                    resolveCategoryName(vehicle),
                    occupiedDays,
                    periodDays,
                    rate
            ));
        }

        byVehicle.sort(Comparator.comparingDouble(VehicleOccupancyItem::occupancyRate).reversed()
                .thenComparing(VehicleOccupancyItem::vehicleId));

        double globalRate = (fleet.isEmpty() || periodDays == 0)
                ? 0.0
                : round2((totalOccupiedVehicleDays * 100.0) / (fleet.size() * (double) periodDays));

        double previousGlobalRate = computePreviousYearOccupancyRate(fleet, range.from().minusYears(1), range.to().minusYears(1));

        return new OccupancyStatsResponse(
                range.from(),
                range.to(),
                periodDays,
                fleet.size(),
                globalRate,
                byVehicle,
                buildSeasonality(
                        BigDecimal.valueOf(globalRate).setScale(2, RoundingMode.HALF_UP),
                        BigDecimal.valueOf(previousGlobalRate).setScale(2, RoundingMode.HALF_UP)
                )
        );
    }

    @Cacheable(
        value = RedisConfig.CACHE_ADMIN_STATS,
        key = "'sales:' + (#from != null ? #from.toString() : 'default') + ':' + (#to != null ? #to.toString() : 'default')"
    )
    public SalesStatsResponse getSalesStats(LocalDate from, LocalDate to) {
        DateRange range = resolveDateRange(from, to);
        Instant start = toStartInstant(range.from());
        Instant end = toEndInstant(range.to());
        Instant prevStart = toStartInstant(range.from().minusYears(1));
        Instant prevEnd = toEndInstant(range.to().minusYears(1));

        List<SaleListing> listings = saleListingRepository.findByDeletedFalse();
        long totalListings = listings.size();
        long activeListings = listings.stream()
                .filter(l -> l.getStatut() == SaleStatus.PUBLISHED || l.getStatut() == SaleStatus.RESERVED)
                .count();

        List<SaleListing> soldInPeriod = listings.stream()
                .filter(l -> l.getStatut() == SaleStatus.SOLD)
                .filter(l -> isWithin(effectiveSoldInstant(l), start, end))
                .toList();

        long soldCount = soldInPeriod.size();
        BigDecimal totalSalesRevenue = soldInPeriod.stream()
                .map(SaleListing::getPrixVente)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal averageSaleAmount = soldCount == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : totalSalesRevenue.divide(BigDecimal.valueOf(soldCount), 2, RoundingMode.HALF_UP);

        double averageTimeToSellDays = round2(soldInPeriod.stream()
                .filter(l -> l.getSoldAt() != null)
                .mapToDouble(l -> {
                    Instant listedAt = l.getPublishedAt() != null ? l.getPublishedAt() : l.getCreatedAt();
                    if (listedAt == null || l.getSoldAt().isBefore(listedAt)) {
                        return 0.0;
                    }
                    return Duration.between(listedAt, l.getSoldAt()).toHours() / 24.0;
                })
                .average()
                .orElse(0.0));

        BigDecimal previousYearSalesRevenue = listings.stream()
                .filter(l -> l.getStatut() == SaleStatus.SOLD)
                .filter(l -> isWithin(effectiveSoldInstant(l), prevStart, prevEnd))
                .map(SaleListing::getPrixVente)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new SalesStatsResponse(
                range.from(),
                range.to(),
                totalListings,
                activeListings,
                soldCount,
                scaleMoney(totalSalesRevenue),
                averageSaleAmount,
                averageTimeToSellDays,
                buildSeasonality(scaleMoney(totalSalesRevenue), scaleMoney(previousYearSalesRevenue))
        );
    }

    private List<RevenuePeriodPoint> buildTimeline(List<Payment> payments, String groupBy) {
        Map<String, PeriodAccumulator> grouped = new LinkedHashMap<>();
        for (Payment payment : payments) {
            Instant timestamp = payment.getPaidAt() != null ? payment.getPaidAt() : payment.getCreatedAt();
            if (timestamp == null) {
                continue;
            }
            LocalDate date = timestamp.atZone(ZoneOffset.UTC).toLocalDate();
            String periodKey = formatPeriodKey(date, groupBy);
            PeriodAccumulator acc = grouped.computeIfAbsent(periodKey, k -> new PeriodAccumulator());
            acc.add(safeDecimal(payment.getMontant()));
        }

        List<RevenuePeriodPoint> points = new ArrayList<>(grouped.size());
        grouped.forEach((period, acc) ->
                points.add(new RevenuePeriodPoint(period, scaleMoney(acc.total), acc.count)));
        return points;
    }

    private String formatPeriodKey(LocalDate date, String groupBy) {
        return switch (groupBy) {
            case "day" -> date.toString();
            case "week" -> String.format("%d-W%02d",
                    date.get(IsoFields.WEEK_BASED_YEAR),
                    date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            case "month" -> date.format(MONTH_FORMATTER);
            default -> throw new IllegalArgumentException("Paramètre groupBy invalide: " + groupBy);
        };
    }

    private double computePreviousYearOccupancyRate(List<Vehicle> fleet, LocalDate prevFrom, LocalDate prevTo) {
        long periodDays = ChronoUnit.DAYS.between(prevFrom, prevTo) + 1;
        if (fleet.isEmpty() || periodDays <= 0) {
            return 0.0;
        }
        List<Reservation> prevReservations = reservationRepository.findOccupancyReservations(prevFrom, prevTo);
        Map<Long, List<Reservation>> prevByVehicle = prevReservations.stream()
                .collect(Collectors.groupingBy(Reservation::getVehicleId));

        long totalOccupied = 0;
        for (Vehicle vehicle : fleet) {
            List<Reservation> resList = prevByVehicle.getOrDefault(vehicle.getId(), List.of());
            totalOccupied += Math.min(periodDays, calculateMergedOccupiedDays(resList, prevFrom, prevTo));
        }
        return round2((totalOccupied * 100.0) / (fleet.size() * (double) periodDays));
    }

    private long calculateMergedOccupiedDays(List<Reservation> reservations, LocalDate from, LocalDate to) {
        if (reservations.isEmpty()) {
            return 0L;
        }
        List<LocalDate[]> intervals = new ArrayList<>();
        for (Reservation r : reservations) {
            if (r.getDateDebut() == null || r.getDateFin() == null) {
                continue;
            }
            LocalDate start = r.getDateDebut().isBefore(from) ? from : r.getDateDebut();
            LocalDate end = r.getDateFin().isAfter(to) ? to : r.getDateFin();
            if (!start.isAfter(end)) {
                intervals.add(new LocalDate[]{start, end});
            }
        }
        if (intervals.isEmpty()) {
            return 0L;
        }
        intervals.sort(Comparator.comparing(a -> a[0]));

        long occupiedDays = 0;
        LocalDate currentStart = intervals.get(0)[0];
        LocalDate currentEnd = intervals.get(0)[1];
        for (int i = 1; i < intervals.size(); i++) {
            LocalDate nextStart = intervals.get(i)[0];
            LocalDate nextEnd = intervals.get(i)[1];
            if (!nextStart.isAfter(currentEnd.plusDays(1))) {
                if (nextEnd.isAfter(currentEnd)) {
                    currentEnd = nextEnd;
                }
            } else {
                occupiedDays += ChronoUnit.DAYS.between(currentStart, currentEnd) + 1;
                currentStart = nextStart;
                currentEnd = nextEnd;
            }
        }
        occupiedDays += ChronoUnit.DAYS.between(currentStart, currentEnd) + 1;
        return occupiedDays;
    }

    private Map<Long, Vehicle> loadVehicleMap(List<Long> vehicleIds) {
        if (vehicleIds.isEmpty()) {
            return Map.of();
        }
        return vehicleRepository.findAllById(vehicleIds).stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity()));
    }

    private DateRange resolveDateRange(LocalDate from, LocalDate to) {
        LocalDate effectiveTo = to != null ? to : LocalDate.now(ZoneOffset.UTC);
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(DEFAULT_PERIOD_DAYS);
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new IllegalArgumentException("La date de début doit être antérieure ou égale à la date de fin");
        }
        return new DateRange(effectiveFrom, effectiveTo);
    }

    private String normalizeGroupBy(String groupBy) {
        String normalized = (groupBy == null || groupBy.isBlank()) ? "day" : groupBy.trim().toLowerCase(Locale.ROOT);
        if (!normalized.equals("day") && !normalized.equals("week") && !normalized.equals("month")) {
            throw new IllegalArgumentException("Paramètre groupBy invalide: valeurs autorisées (day, week, month)");
        }
        return normalized;
    }

    private int validateLimit(int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Le paramètre limit doit être compris entre 1 et " + MAX_LIMIT);
        }
        return limit;
    }

    private SeasonalityComparison buildSeasonality(BigDecimal current, BigDecimal previous) {
        BigDecimal safeCurrent = safeDecimal(current);
        BigDecimal safePrev = safeDecimal(previous);
        BigDecimal change = safeCurrent.subtract(safePrev);
        double pct;
        if (safePrev.compareTo(BigDecimal.ZERO) == 0) {
            pct = safeCurrent.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0;
        } else {
            pct = change.multiply(BigDecimal.valueOf(100))
                    .divide(safePrev, 2, RoundingMode.HALF_UP)
                    .doubleValue();
        }
        return new SeasonalityComparison(safeCurrent, safePrev, change, round2(pct));
    }

    private Instant toStartInstant(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant toEndInstant(LocalDate date) {
        return date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1);
    }

    private Instant effectiveSoldInstant(SaleListing listing) {
        return listing.getSoldAt() != null ? listing.getSoldAt() : listing.getCreatedAt();
    }

    private boolean isWithin(Instant instant, Instant start, Instant end) {
        return instant != null && !instant.isBefore(start) && !instant.isAfter(end);
    }

    private String formatVehicleLabel(Vehicle vehicle, Long fallbackId) {
        if (vehicle == null) {
            return "Vehicle #" + fallbackId;
        }
        String brandName = resolveBrandName(vehicle);
        return (brandName + " " + vehicle.getModele() + " (" + vehicle.getAnnee() + ")").trim();
    }

    private String resolveBrandName(Vehicle vehicle) {
        return vehicle != null && vehicle.getBrand() != null && vehicle.getBrand().getName() != null
                ? vehicle.getBrand().getName()
                : "N/A";
    }

    private String resolveCategoryName(Vehicle vehicle) {
        return vehicle != null && vehicle.getCategory() != null && vehicle.getCategory().getName() != null
                ? vehicle.getCategory().getName()
                : "N/A";
    }

    private Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private long toLongValue(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal safeDecimal(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        return safeDecimal(value).setScale(2, RoundingMode.HALF_UP);
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private record DateRange(LocalDate from, LocalDate to) {
    }

    private static final class PeriodAccumulator {
        private BigDecimal total = BigDecimal.ZERO;
        private long count = 0;

        void add(BigDecimal amount) {
            total = total.add(amount);
            count++;
        }
    }
}
