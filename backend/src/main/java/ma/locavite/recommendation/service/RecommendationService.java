package ma.locavite.recommendation.service;

import ma.locavite.common.config.RedisConfig;
import ma.locavite.recommendation.domain.VehicleInteraction;
import ma.locavite.recommendation.domain.VehicleInteractionType;
import ma.locavite.recommendation.dto.VehicleSearchInteractionRequest;
import ma.locavite.recommendation.repository.VehicleInteractionRepository;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.repository.ReservationRepository;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.domain.VehicleStatus;
import ma.locavite.vehicle.dto.VehicleResponse;
import ma.locavite.vehicle.exception.VehicleNotFoundException;
import ma.locavite.vehicle.mapper.VehicleMapper;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class RecommendationService {

    private static final List<ReservationStatus> RECOMMENDATION_STATUSES = List.of(
            ReservationStatus.CONFIRMED, ReservationStatus.ACTIVE, ReservationStatus.COMPLETED);
    private static final List<ReservationStatus> USER_HISTORY_STATUSES = List.of(
            ReservationStatus.PENDING, ReservationStatus.CONFIRMED,
            ReservationStatus.ACTIVE, ReservationStatus.COMPLETED);

    private final VehicleRepository vehicleRepository;
    private final ReservationRepository reservationRepository;
    private final VehicleInteractionRepository interactionRepository;
    private final VehicleMapper vehicleMapper;

    public RecommendationService(
            VehicleRepository vehicleRepository,
            ReservationRepository reservationRepository,
            VehicleInteractionRepository interactionRepository,
            VehicleMapper vehicleMapper) {
        this.vehicleRepository = vehicleRepository;
        this.reservationRepository = reservationRepository;
        this.interactionRepository = interactionRepository;
        this.vehicleMapper = vehicleMapper;
    }

    @Cacheable(value = RedisConfig.CACHE_VEHICLE_RECOMMENDATIONS,
            key = "'personal:' + #userId + ':' + #limit + ':' + (#city == null ? '' : #city) + ':' + "
                    + "(#departureCity == null ? '' : #departureCity) + ':' + "
                    + "(#arrivalCity == null ? '' : #arrivalCity)")
    public List<VehicleResponse> recommend(
            Long userId, int limit, String city, String departureCity, String arrivalCity) {
        List<Vehicle> candidates = vehicleRepository.findByStatut(VehicleStatus.PUBLISHED);
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<Reservation> reservations = reservationRepository.findByUserIdAndStatutInOrderByCreatedAtDesc(
                userId, USER_HISTORY_STATUSES);
        List<VehicleInteraction> interactions =
                interactionRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId);
        Preference preference = buildPreference(reservations, interactions, city, departureCity, arrivalCity);

        Map<Long, Long> popularity = toCounts(
                reservationRepository.aggregateVehicleReservationCounts(RECOMMENDATION_STATUSES));
        long maxPopularity = popularity.values().stream().mapToLong(Long::longValue).max().orElse(0);
        Set<Long> bookedVehicleIds = new HashSet<>();
        reservations.forEach(reservation -> bookedVehicleIds.add(reservation.getVehicleId()));
        interactions.stream()
                .filter(interaction -> interaction.getType() == VehicleInteractionType.FAVORITE)
                .map(VehicleInteraction::getVehicleId)
                .filter(vehicleId -> vehicleId != null)
                .forEach(bookedVehicleIds::add);
        List<Long> categoryIds = preference.categoryId() == null
                ? List.of(-1L) : List.of(preference.categoryId());
        List<Long> brandIds = preference.brandId() == null
                ? List.of(-1L) : List.of(preference.brandId());
        List<String> categoryNames = isBlank(preference.categoryName())
                ? List.of("__none__") : List.of(preference.categoryName());
        List<String> brandNames = isBlank(preference.brandName())
                ? List.of("__none__") : List.of(preference.brandName());
        Map<Long, Long> collaborative = preference.hasHistory()
                ? toCounts(reservationRepository.aggregateCollaborativeVehicleCounts(
                        userId, RECOMMENDATION_STATUSES, categoryIds, brandIds, categoryNames, brandNames))
                : Map.of();

        Comparator<Vehicle> ranking = Comparator
                .comparingDouble((Vehicle vehicle) -> score(vehicle, preference, popularity, maxPopularity))
                .reversed()
                .thenComparing(Comparator.comparingLong(
                        (Vehicle vehicle) -> collaborative.getOrDefault(vehicle.getId(), 0L)).reversed())
                .thenComparing(Comparator.comparingLong(
                        (Vehicle vehicle) -> popularity.getOrDefault(vehicle.getId(), 0L)).reversed())
                .thenComparing(Vehicle::getId);
        return candidates.stream()
                .filter(vehicle -> !bookedVehicleIds.contains(vehicle.getId()))
                .sorted(ranking)
                .limit(limit)
                .map(vehicleMapper::toResponse)
                .toList();
    }

    @Cacheable(value = RedisConfig.CACHE_VEHICLE_RECOMMENDATIONS,
            key = "'similar:' + #vehicleId + ':' + #limit")
    public List<VehicleResponse> similar(Long vehicleId, int limit) {
        Vehicle source = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new VehicleNotFoundException(vehicleId));
        List<Vehicle> candidates = vehicleRepository.findByStatut(VehicleStatus.PUBLISHED);
        Map<Long, Long> popularity = toCounts(
                reservationRepository.aggregateVehicleReservationCounts(RECOMMENDATION_STATUSES));

        return candidates.stream()
                .filter(candidate -> !candidate.getId().equals(vehicleId))
                .sorted(Comparator
                        .comparingDouble((Vehicle candidate) -> similarityScore(candidate, source))
                        .reversed()
                        .thenComparing(Comparator.comparingLong(
                                (Vehicle candidate) -> popularity.getOrDefault(candidate.getId(), 0L)).reversed())
                        .thenComparing(Vehicle::getId))
                .limit(limit)
                .map(vehicleMapper::toResponse)
                .toList();
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_VEHICLE_RECOMMENDATIONS, allEntries = true)
    public void setFavorite(Long userId, Long vehicleId, boolean favorite) {
        if (favorite) {
            if (interactionRepository.findByUserIdAndVehicleIdAndType(
                    userId, vehicleId, VehicleInteractionType.FAVORITE).isPresent()) {
                return;
            }
            Vehicle vehicle = vehicleRepository.findById(vehicleId)
                    .orElseThrow(() -> new VehicleNotFoundException(vehicleId));
            VehicleInteraction interaction = new VehicleInteraction();
            interaction.setUserId(userId);
            interaction.setVehicleId(vehicleId);
            interaction.setType(VehicleInteractionType.FAVORITE);
            interaction.setCategoryId(vehicle.getCategory().getId());
            interaction.setBrandId(vehicle.getBrand().getId());
            interaction.setCategoryName(vehicle.getCategory().getName());
            interaction.setBrandName(vehicle.getBrand().getName());
            interaction.setCity(vehicle.getVille());
            interaction.setPriceMin(vehicle.getPrixJour());
            interaction.setPriceMax(vehicle.getPrixJour());
            interactionRepository.save(interaction);
        } else {
            interactionRepository.deleteByUserIdAndVehicleIdAndType(
                    userId, vehicleId, VehicleInteractionType.FAVORITE);
        }
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_VEHICLE_RECOMMENDATIONS, allEntries = true)
    public void recordSearch(Long userId, VehicleSearchInteractionRequest search) {
        if (search.categoryId() == null && search.brandId() == null
                && isBlank(search.category()) && isBlank(search.brand())
                && isBlank(search.city()) && search.priceMin() == null && search.priceMax() == null) {
            return;
        }
        VehicleInteraction interaction = new VehicleInteraction();
        interaction.setUserId(userId);
        interaction.setType(VehicleInteractionType.SEARCH);
        interaction.setCategoryId(search.categoryId());
        interaction.setBrandId(search.brandId());
        interaction.setCategoryName(search.category());
        interaction.setBrandName(search.brand());
        interaction.setCity(search.city());
        interaction.setPriceMin(search.priceMin());
        interaction.setPriceMax(search.priceMax());
        interactionRepository.save(interaction);
    }

    private Preference buildPreference(
            List<Reservation> reservations,
            List<VehicleInteraction> interactions,
            String requestedCity,
            String departureCity,
            String arrivalCity) {
        Set<Long> vehicleIds = new HashSet<>();
        reservations.forEach(reservation -> vehicleIds.add(reservation.getVehicleId()));
        interactions.stream()
                .filter(interaction -> interaction.getType() == VehicleInteractionType.FAVORITE)
                .map(VehicleInteraction::getVehicleId)
                .filter(vehicleId -> vehicleId != null)
                .forEach(vehicleIds::add);
        Map<Long, Vehicle> vehiclesById = new HashMap<>();
        vehicleRepository.findAllById(vehicleIds).forEach(vehicle -> vehiclesById.put(vehicle.getId(), vehicle));

        Map<Long, Integer> categories = new HashMap<>();
        Map<Long, Integer> brands = new HashMap<>();
        Map<String, Integer> categoryNames = new HashMap<>();
        Map<String, Integer> brandNames = new HashMap<>();
        List<BigDecimal> bookingPrices = new ArrayList<>();
        String latestCity = interactions.stream()
                .filter(interaction -> interaction.getType() == VehicleInteractionType.SEARCH)
                .map(VehicleInteraction::getCity)
                .filter(city -> !isBlank(city))
                .findFirst()
                .orElse(null);
        boolean hasHistory = !reservations.isEmpty() || !interactions.isEmpty();
        for (Reservation reservation : reservations) {
            Vehicle vehicle = vehiclesById.get(reservation.getVehicleId());
            if (vehicle != null) {
                addPreference(categories, vehicle.getCategory().getId(), 1);
                addPreference(brands, vehicle.getBrand().getId(), 1);
                addPreference(categoryNames, vehicle.getCategory().getName(), 1);
                addPreference(brandNames, vehicle.getBrand().getName(), 1);
                bookingPrices.add(vehicle.getPrixJour());
            }
            if (isBlank(latestCity) && !isBlank(reservation.getLieuPriseEnCharge())) {
                latestCity = reservation.getLieuPriseEnCharge();
            }
        }

        BigDecimal preferredMin = null;
        BigDecimal preferredMax = null;
        for (VehicleInteraction interaction : interactions) {
            int weight = interaction.getType() == VehicleInteractionType.FAVORITE ? 2 : 1;
            addPreference(categories, interaction.getCategoryId(), weight);
            addPreference(brands, interaction.getBrandId(), weight);
            addPreference(categoryNames, interaction.getCategoryName(), weight);
            addPreference(brandNames, interaction.getBrandName(), weight);
            if (interaction.getType() == VehicleInteractionType.SEARCH) {
                if (preferredMin == null && interaction.getPriceMin() != null) {
                    preferredMin = interaction.getPriceMin();
                }
                if (preferredMax == null && interaction.getPriceMax() != null) {
                    preferredMax = interaction.getPriceMax();
                }
            }
        }
        if (preferredMin == null && !bookingPrices.isEmpty()) {
            preferredMin = bookingPrices.stream().min(BigDecimal::compareTo).orElse(null);
        }
        if (preferredMax == null && !bookingPrices.isEmpty()) {
            preferredMax = bookingPrices.stream().max(BigDecimal::compareTo).orElse(null);
        }
        return new Preference(
                mostFrequent(categories), mostFrequent(brands),
                mostFrequentString(categoryNames), mostFrequentString(brandNames),
                preferredMin, preferredMax,
                firstNonBlank(requestedCity, latestCity),
                departureCity, arrivalCity,
                hasHistory);
    }

    private double score(
            Vehicle vehicle,
            Preference preference,
            Map<Long, Long> popularity,
            long maxPopularity) {
        if (!preference.hasHistory()) {
            return maxPopularity == 0 ? 0
                    : (double) popularity.getOrDefault(vehicle.getId(), 0L) / maxPopularity;
        }

        double result = 0;
        if ((preference.categoryId() != null
                && preference.categoryId().equals(vehicle.getCategory().getId()))
                || (!isBlank(preference.categoryName())
                && preference.categoryName().equalsIgnoreCase(vehicle.getCategory().getName()))) result += 0.30;
        if ((preference.brandId() != null
                && preference.brandId().equals(vehicle.getBrand().getId()))
                || (!isBlank(preference.brandName())
                && preference.brandName().equalsIgnoreCase(vehicle.getBrand().getName()))) result += 0.20;
        if (isPriceInRange(vehicle.getPrixJour(), preference.priceMin(), preference.priceMax())) result += 0.20;
        if (matchesCity(vehicle, preference)) result += 0.15;
        if (maxPopularity > 0) {
            result += 0.15 * popularity.getOrDefault(vehicle.getId(), 0L) / maxPopularity;
        }
        return result;
    }

    private double similarityScore(Vehicle candidate, Vehicle source) {
        double result = 0;
        if (candidate.getCategory().getId().equals(source.getCategory().getId())) result += 0.50;
        if (candidate.getBrand().getId().equals(source.getBrand().getId())) result += 0.20;
        BigDecimal difference = candidate.getPrixJour().subtract(source.getPrixJour()).abs();
        BigDecimal priceScale = source.getPrixJour().abs().max(BigDecimal.ONE);
        result += 0.20 * Math.max(0, 1 - difference.doubleValue() / priceScale.doubleValue());
        if (candidate.getVille().equalsIgnoreCase(source.getVille())) result += 0.10;
        return result;
    }

    private boolean isPriceInRange(BigDecimal price, BigDecimal minimum, BigDecimal maximum) {
        return (minimum == null || price.compareTo(minimum) >= 0)
                && (maximum == null || price.compareTo(maximum) <= 0);
    }

    private void addPreference(Map<Long, Integer> preferences, Long id, int weight) {
        if (id != null) preferences.merge(id, weight, Integer::sum);
    }

    private void addPreference(Map<String, Integer> preferences, String value, int weight) {
        if (!isBlank(value)) preferences.merge(value, weight, Integer::sum);
    }

    private Long mostFrequent(Map<Long, Integer> preferences) {
        return preferences.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private String mostFrequentString(Map<String, Integer> preferences) {
        return preferences.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private Map<Long, Long> toCounts(Collection<Object[]> rows) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return counts;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String firstNonBlank(String preferred, String fallback) {
        return isBlank(preferred) ? fallback : preferred;
    }

    private boolean matchesCity(Vehicle vehicle, Preference preference) {
        String vehicleCity = vehicle.getVille();
        return (!isBlank(preference.city()) && preference.city().equalsIgnoreCase(vehicleCity))
                || (!isBlank(preference.departureCity())
                && preference.departureCity().equalsIgnoreCase(vehicleCity))
                || (!isBlank(preference.arrivalCity())
                && preference.arrivalCity().equalsIgnoreCase(vehicleCity));
    }

    private record Preference(
            Long categoryId,
            Long brandId,
            String categoryName,
            String brandName,
            BigDecimal priceMin,
            BigDecimal priceMax,
            String city,
            String departureCity,
            String arrivalCity,
            boolean hasHistory) {}
}
