package ma.locavite.notification.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.notification.dto.PushOptOutRequest;
import ma.locavite.notification.dto.PushSubscribeRequest;
import ma.locavite.notification.repository.PushSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.cache.type=none",
        "management.health.mail.enabled=false",
        "security.require-https=false",
        "webpush.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class PushSubscriptionControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PushSubscriptionRepository pushSubscriptionRepository;

    private User testUser;

    @BeforeEach
    void setUp() {
        User u = new User();
        u.setNom("Client");
        u.setPrenom("Push");
        u.setEmail("push.client." + System.nanoTime() + "@locavite.ma");
        u.setTelephone("+212612345678");
        u.setPassword("encoded-password");
        testUser = userRepository.save(u);
    }

    @Test
    @DisplayName("GET /api/push/vapid-public-key retourne la clé publique VAPID sans authentification")
    void getVapidPublicKey_isPublic() throws Exception {
        mockMvc.perform(get("/api/push/vapid-public-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicKey").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/push/subscribe enregistre le token push puis PUT /api/push/opt-out le désactive")
    void subscribeAndOptOutFlow_persistsInDatabase() throws Exception {
        PushSubscribeRequest request = new PushSubscribeRequest(
                "https://fcm.googleapis.com/fcm/send/integration-token",
                null,
                null,
                new PushSubscribeRequest.Keys("p256dh-integration-key", "auth-integration-secret")
        );

        mockMvc.perform(post("/api/push/subscribe")
                        .with(SecurityMockMvcRequestPostProcessors.user(testUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subscribed").value(true))
                .andExpect(jsonPath("$.userId").value(testUser.getId()));

        assertThat(pushSubscriptionRepository.findByUserId(testUser.getId())).hasSize(1);

        mockMvc.perform(put("/api/push/opt-out")
                        .with(SecurityMockMvcRequestPostProcessors.user(testUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PushOptOutRequest(true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optOut").value(true))
                .andExpect(jsonPath("$.subscribed").value(false));

        assertThat(pushSubscriptionRepository.findByUserId(testUser.getId())).isEmpty();
    }

    @Test
    @DisplayName("POST /api/push/badge/reset réinitialise le compteur de badge")
    void resetBadge_setsUnreadCountToZero() throws Exception {
        testUser.setPushUnreadCount(5);
        userRepository.save(testUser);

        mockMvc.perform(post("/api/push/badge/reset")
                        .with(SecurityMockMvcRequestPostProcessors.user(testUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        assertThat(userRepository.findById(testUser.getId()).orElseThrow().getPushUnreadCount()).isZero();
    }
}
