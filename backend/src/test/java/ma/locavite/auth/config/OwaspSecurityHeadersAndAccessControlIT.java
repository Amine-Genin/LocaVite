package ma.locavite.auth.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OwaspSecurityHeadersAndAccessControlIT {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("A05: Public vehicle GET endpoint returns OWASP security headers")
    void publicGetVehiclesShouldIncludeOwaspSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/vehicles"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", containsString("camera=()")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")));
    }

    @Test
    @DisplayName("A01: Mutating requests on /api/vehicles require authentication")
    void anonymousWriteOnVehiclesShouldBeRejected() throws Exception {
        mockMvc.perform(post("/api/vehicles")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(status().is(org.hamcrest.Matchers.anyOf(
                        org.hamcrest.Matchers.is(401),
                        org.hamcrest.Matchers.is(403))));

        mockMvc.perform(delete("/api/vehicles/1"))
                .andExpect(status().is4xxClientError())
                .andExpect(status().is(org.hamcrest.Matchers.anyOf(
                        org.hamcrest.Matchers.is(401),
                        org.hamcrest.Matchers.is(403))));
    }

    @Test
    @DisplayName("A05: Sensitive actuator endpoints (/actuator/env) require authentication while health remains accessible")
    void actuatorSensitiveEndpointsShouldRequireAuth() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().is(org.hamcrest.Matchers.not(401)))
                .andExpect(status().is(org.hamcrest.Matchers.not(403)));

        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().is(org.hamcrest.Matchers.anyOf(
                        org.hamcrest.Matchers.is(401),
                        org.hamcrest.Matchers.is(403),
                        org.hamcrest.Matchers.is(404))));
    }

    @Test
    @DisplayName("A05: CORS rejects untrusted arbitrary origin and allows configured origin")
    void corsShouldRejectArbitraryOrigin() throws Exception {
        mockMvc.perform(options("/api/vehicles")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(status().is(org.hamcrest.Matchers.not(containsString("200") == null ? 500 : 500)));

        mockMvc.perform(options("/api/vehicles")
                        .header(HttpHeaders.ORIGIN, "http://127.0.0.1:8080")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://127.0.0.1:8080"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, not("*")));
    }
}
