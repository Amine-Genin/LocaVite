package ma.locavite.sale.service;

import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import ma.locavite.sale.dto.MlEstimateRequest;
import ma.locavite.sale.dto.MlEstimateResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.cache.type=none")
class MlPricingResilienceTest {

    private static HttpServer server;
    private static final AtomicInteger serverMode = new AtomicInteger(200);
    private static int port;

    static {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            port = server.getAddress().getPort();
            server.createContext("/ml/estimate", exchange -> {
                int status = serverMode.get();
                byte[] body;
                if (status == 200) {
                    body = """
                        {
                          "prixEstime": 178500.0,
                          "fourchetteMin": 164000.0,
                          "fourchetteMax": 193000.0,
                          "confiance": 0.91,
                          "featureImportance": {"annee": 0.42, "kilometrage": 0.31},
                          "modelName": "XGBoost"
                        }
                        """.getBytes(StandardCharsets.UTF_8);
                } else {
                    body = "{\"error\":\"ML down\"}".getBytes(StandardCharsets.UTF_8);
                }
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, body.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(body);
                }
            });
            server.start();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void registerMlProps(DynamicPropertyRegistry registry) {
        registry.add("ml.pricing.enabled", () -> "true");
        registry.add("ml.pricing.base-url", () -> "http://127.0.0.1:" + port);
    }

    @Autowired
    private MlPricingClient mlPricingClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @AfterEach
    void resetCircuitBreaker() {
        serverMode.set(200);
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("mlPricing");
        cb.reset();
    }

    @Test
    @DisplayName("Appelle le microservice ML FastAPI et désérialise l'estimation")
    void shouldCallFastApiMlServiceWhenHealthy() {
        serverMode.set(200);
        MlEstimateRequest req = new MlEstimateRequest(
                "Dacia", "Duster", 2022, 55000, "DIESEL", "MANUELLE", "SUV", "Casablanca"
        );

        Optional<MlEstimateResponse> response = mlPricingClient.estimatePrice(req);

        assertThat(response).isPresent();
        assertThat(response.get().prixEstime()).isEqualByComparingTo("178500.0");
        assertThat(response.get().confiance()).isEqualTo(0.91);
        assertThat(response.get().featureImportance()).containsKey("annee");
    }

    @Test
    @DisplayName("Ouvre le circuit breaker Resilience4j et bascule en fallback si ML indisponible")
    void shouldFallbackAndOpenCircuitBreakerWhenMlFails() {
        serverMode.set(500);
        MlEstimateRequest req = new MlEstimateRequest(
                "Dacia", "Duster", 2022, 55000, "DIESEL", "MANUELLE", "SUV", "Casablanca"
        );

        Optional<MlEstimateResponse> first = mlPricingClient.estimatePrice(req);
        Optional<MlEstimateResponse> second = mlPricingClient.estimatePrice(req);

        assertThat(first).isEmpty();
        assertThat(second).isEmpty();
        assertThat(circuitBreakerRegistry.circuitBreaker("mlPricing").getState())
                .isEqualTo(CircuitBreaker.State.OPEN);
    }
}
