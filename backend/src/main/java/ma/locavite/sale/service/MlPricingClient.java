package ma.locavite.sale.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import ma.locavite.sale.config.MlPricingProperties;
import ma.locavite.sale.dto.MlEstimateRequest;
import ma.locavite.sale.dto.MlEstimateResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Service
public class MlPricingClient {

    private static final Logger log = LoggerFactory.getLogger(MlPricingClient.class);

    private final RestClient mlPricingRestClient;
    private final MlPricingProperties properties;

    public MlPricingClient(RestClient mlPricingRestClient, MlPricingProperties properties) {
        this.mlPricingRestClient = mlPricingRestClient;
        this.properties = properties;
    }

    @CircuitBreaker(name = "mlPricing", fallbackMethod = "fallbackEstimate")
    public Optional<MlEstimateResponse> estimatePrice(MlEstimateRequest request) {
        if (!properties.isEnabled()) {
            return Optional.empty();
        }

        MlEstimateResponse response = mlPricingRestClient.post()
                .uri("/ml/estimate")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(MlEstimateResponse.class);

        if (response == null || response.prixEstime() == null) {
            return Optional.empty();
        }
        return Optional.of(response);
    }

    @SuppressWarnings("unused")
    private Optional<MlEstimateResponse> fallbackEstimate(MlEstimateRequest request, Throwable throwable) {
        log.warn("Service ML indisponible ({}), bascule sur l'estimation heuristique : {}",
                properties.getBaseUrl(), throwable.getMessage());
        return Optional.empty();
    }
}
