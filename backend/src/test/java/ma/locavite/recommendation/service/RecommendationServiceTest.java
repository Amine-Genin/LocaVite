package ma.locavite.recommendation.service;

import ma.locavite.catalog.domain.Brand;
import ma.locavite.catalog.domain.Category;
import ma.locavite.recommendation.domain.VehicleInteraction;
import ma.locavite.recommendation.domain.VehicleInteractionType;
import ma.locavite.recommendation.repository.VehicleInteractionRepository;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.repository.ReservationRepository;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.domain.VehicleStatus;
import ma.locavite.vehicle.dto.VehicleResponse;
import ma.locavite.vehicle.mapper.VehicleMapper;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.cache.annotation.EnableCaching;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecommendationServiceTest {

    private VehicleRepository vehicleRepository;
    private ReservationRepository reservationRepository;
    private VehicleInteractionRepository interactionRepository;
    private VehicleMapper vehicleMapper;
    private RecommendationService service;

    @BeforeEach
    void setUp() {
        vehicleRepository = mock(VehicleRepository.class);
        reservationRepository = mock(ReservationRepository.class);
        interactionRepository = mock(VehicleInteractionRepository.class);
        vehicleMapper = mock(VehicleMapper.class);
        service = new RecommendationService(
                vehicleRepository, reservationRepository, interactionRepository, vehicleMapper);
        when(vehicleMapper.toResponse(any(Vehicle.class))).thenAnswer(invocation ->
                new VehicleResponse(((Vehicle) invocation.getArgument(0)).getId(),
                        null, null, null, null, null, null, null, null, null,
                        null, null, null, null, null, null, null, null, null));
        when(reservationRepository.aggregateVehicleReservationCounts(anyCollection())).thenReturn(List.of());
        when(vehicleRepository.findAllById(anyCollection())).thenReturn(List.of());
    }

    @Test
    void recommendsMostPopularVehiclesWhenCustomerHasNoHistory() {
        List<Vehicle> candidates = List.of(vehicle(1L, 1L, 1L, "SUV", "Dacia", "Casa", 350),
                vehicle(2L, 2L, 2L, "Citadine", "Renault", "Rabat", 250),
                vehicle(3L, 3L, 3L, "Berline", "Peugeot", "Agadir", 500));
        when(vehicleRepository.findByStatut(VehicleStatus.PUBLISHED)).thenReturn(candidates);
        when(reservationRepository.findByUserIdAndStatutInOrderByCreatedAtDesc(
                eq(7L), anyCollection())).thenReturn(List.of());
        when(interactionRepository.findTop50ByUserIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());
        when(reservationRepository.aggregateVehicleReservationCounts(anyCollection())).thenReturn(List.of(
                new Object[]{1L, 1L}, new Object[]{2L, 5L}, new Object[]{3L, 2L}));

        List<VehicleResponse> result = service.recommend(7L, 2, null, null, null);

        assertEquals(List.of(2L, 3L), result.stream().map(VehicleResponse::id).toList());
        verify(reservationRepository, never()).aggregateCollaborativeVehicleCounts(
                anyLong(), anyCollection(), anyCollection(), anyCollection(),
                anyCollection(), anyCollection());
    }

    @Test
    void ranksVehiclesUsingCustomerPreferencesAndExcludesAlreadyBookedVehicles() {
        Vehicle matching = vehicle(2L, 1L, 1L, "SUV", "Dacia", "Casablanca", 350);
        Vehicle unrelated = vehicle(3L, 2L, 2L, "Citadine", "Renault", "Rabat", 800);
        Vehicle previouslyBooked = vehicle(1L, 1L, 1L, "SUV", "Dacia", "Casablanca", 350);
        when(vehicleRepository.findByStatut(VehicleStatus.PUBLISHED))
                .thenReturn(List.of(unrelated, previouslyBooked, matching));
        when(reservationRepository.findByUserIdAndStatutInOrderByCreatedAtDesc(
                eq(7L), anyCollection())).thenReturn(List.of());
        VehicleInteraction favorite = new VehicleInteraction();
        favorite.setType(VehicleInteractionType.FAVORITE);
        favorite.setVehicleId(1L);
        favorite.setCategoryId(1L);
        favorite.setBrandId(1L);
        favorite.setCategoryName("SUV");
        favorite.setBrandName("Dacia");
        favorite.setCity("Casablanca");
        favorite.setPriceMin(BigDecimal.valueOf(300));
        favorite.setPriceMax(BigDecimal.valueOf(400));
        when(interactionRepository.findTop50ByUserIdOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(favorite));
        when(reservationRepository.aggregateCollaborativeVehicleCounts(
                eq(7L), anyCollection(), anyCollection(), anyCollection(),
                anyCollection(), anyCollection())).thenReturn(List.of());

        List<VehicleResponse> result = service.recommend(7L, 5, null, null, null);

        assertEquals(List.of(2L, 3L), result.stream().map(VehicleResponse::id).toList());
    }

    @Test
    void recommendsVehiclesSimilarToTheRequestedVehicle() {
        Vehicle source = vehicle(1L, 1L, 1L, "SUV", "Dacia", "Casablanca", 400);
        Vehicle exactMatch = vehicle(2L, 1L, 1L, "SUV", "Dacia", "Casablanca", 420);
        Vehicle sameCategory = vehicle(3L, 1L, 2L, "SUV", "Renault", "Casablanca", 390);
        Vehicle sameBrand = vehicle(4L, 2L, 1L, "Citadine", "Dacia", "Casablanca", 400);
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(source));
        when(vehicleRepository.findByStatut(VehicleStatus.PUBLISHED))
                .thenReturn(List.of(source, sameBrand, sameCategory, exactMatch));

        List<VehicleResponse> result = service.similar(1L, 3);

        assertEquals(List.of(2L, 3L, 4L), result.stream().map(VehicleResponse::id).toList());
    }

    @Test
    void cachesRecommendationResults() {
        Vehicle candidate = vehicle(1L, 1L, 1L, "SUV", "Dacia", "Casa", 350);
        when(vehicleRepository.findByStatut(VehicleStatus.PUBLISHED)).thenReturn(List.of(candidate));
        when(reservationRepository.findByUserIdAndStatutInOrderByCreatedAtDesc(
                eq(7L), anyCollection())).thenReturn(List.of());
        when(interactionRepository.findTop50ByUserIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(RecommendationService.class, () -> service);
            context.registerBean(CacheManager.class,
                    () -> new ConcurrentMapCacheManager("vehicleRecommendations"));
            context.register(CachingTestConfiguration.class);
            context.refresh();
            RecommendationService cachedService = context.getBean(RecommendationService.class);
            cachedService.recommend(7L, 5, null, null, null);
            cachedService.recommend(7L, 5, null, null, null);
        }

        verify(vehicleRepository).findByStatut(VehicleStatus.PUBLISHED);
        verify(interactionRepository).findTop50ByUserIdOrderByCreatedAtDesc(7L);
    }

    private Vehicle vehicle(
            Long id, Long categoryId, Long brandId, String categoryName, String brandName,
            String city, int dailyPrice) {
        Brand brand = new Brand();
        brand.setId(brandId);
        brand.setName(brandName);
        Category category = new Category();
        category.setId(categoryId);
        category.setName(categoryName);
        Vehicle vehicle = new Vehicle();
        vehicle.setId(id);
        vehicle.setBrand(brand);
        vehicle.setCategory(category);
        vehicle.setVille(city);
        vehicle.setPrixJour(BigDecimal.valueOf(dailyPrice));
        vehicle.setStatut(VehicleStatus.PUBLISHED);
        return vehicle;
    }

    @EnableCaching
    static class CachingTestConfiguration {}
}
