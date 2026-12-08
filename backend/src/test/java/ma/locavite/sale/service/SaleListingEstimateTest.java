package ma.locavite.sale.service;

import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.domain.VehicleCondition;
import ma.locavite.sale.dto.MlEstimateRequest;
import ma.locavite.sale.dto.MlEstimateResponse;
import ma.locavite.sale.dto.PriceEstimateResponse;
import ma.locavite.sale.dto.SaleListingSearchFilter;
import ma.locavite.sale.mapper.SaleListingMapper;
import ma.locavite.sale.repository.SaleListingRepository;
import ma.locavite.vehicle.domain.FuelType;
import ma.locavite.vehicle.domain.TransmissionType;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.service.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleListingEstimateTest {

    @Mock
    private SaleListingRepository repository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private SaleListingMapper mapper;
    @Mock
    private CurrentUserService currentUser;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private MlPricingClient mlPricingClient;

    private SaleListingService service;

    @BeforeEach
    void setUp() {
        service = new SaleListingService(
                repository,
                vehicleRepository,
                mapper,
                currentUser,
                eventPublisher,
                mlPricingClient
        );
    }

    @Test
    @DisplayName("Retourne l'estimation ML avec fourchette, confiance et featureImportance quand le service ML répond")
    void shouldUseMlEstimateWhenServiceAvailable() {
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        when(mlPricingClient.estimatePrice(any(MlEstimateRequest.class)))
                .thenReturn(Optional.of(new MlEstimateResponse(
                        new BigDecimal("182000"),
                        new BigDecimal("165000"),
                        new BigDecimal("198000"),
                        0.92,
                        Map.of("annee", 0.45, "kilometrage", 0.30),
                        "XGBoost"
                )));

        SaleListingSearchFilter filter = new SaleListingSearchFilter(
                VehicleCondition.USED, "Dacia", "Duster", "SUV",
                FuelType.DIESEL, TransmissionType.MANUELLE,
                2022, 2022, null, null, 55000, "Casablanca", null, null
        );

        PriceEstimateResponse response = service.estimatePrice(filter);

        assertThat(response.source()).isEqualTo("ML");
        assertThat(response.estimatedPrice()).isEqualByComparingTo("182000");
        assertThat(response.minimumPrice()).isEqualByComparingTo("165000");
        assertThat(response.maximumPrice()).isEqualByComparingTo("198000");
        assertThat(response.confidence()).isEqualTo(0.92);
        assertThat(response.featureImportance()).containsKey("annee");
    }

    @Test
    @DisplayName("Bascule sur les annonces comparables ou règles heuristiques si le service ML est indisponible")
    void shouldFallbackToHeuristicWhenMlUnavailable() {
        SaleListing l1 = new SaleListing();
        l1.setPrixVente(new BigDecimal("170000"));
        SaleListing l2 = new SaleListing();
        l2.setPrixVente(new BigDecimal("190000"));

        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(l1, l2)));
        when(mlPricingClient.estimatePrice(any(MlEstimateRequest.class)))
                .thenReturn(Optional.empty());

        SaleListingSearchFilter filter = new SaleListingSearchFilter(
                VehicleCondition.USED, "Dacia", "Duster", "SUV",
                FuelType.DIESEL, TransmissionType.MANUELLE,
                2021, 2022, null, null, 60000, "Casablanca", null, null
        );

        PriceEstimateResponse comparableFallback = service.estimatePrice(filter);
        assertThat(comparableFallback.source()).isEqualTo("HEURISTIC");
        assertThat(comparableFallback.comparableListings()).isEqualTo(2);
        assertThat(comparableFallback.estimatedPrice()).isEqualByComparingTo("180000");

        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PriceEstimateResponse ruleFallback = service.estimatePrice(filter);
        assertThat(ruleFallback.source()).isEqualTo("HEURISTIC");
        assertThat(ruleFallback.comparableListings()).isZero();
        assertThat(ruleFallback.estimatedPrice()).isPositive();
        assertThat(ruleFallback.minimumPrice()).isLessThan(ruleFallback.estimatedPrice());
        assertThat(ruleFallback.maximumPrice()).isGreaterThan(ruleFallback.estimatedPrice());
    }
}
