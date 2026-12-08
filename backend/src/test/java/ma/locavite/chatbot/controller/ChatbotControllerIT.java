package ma.locavite.chatbot.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.RoleType;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.RoleRepository;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.auth.service.JwtService;
import ma.locavite.chatbot.domain.ChatbotConversation;
import ma.locavite.chatbot.dto.ChatbotEscalateRequest;
import ma.locavite.chatbot.dto.ChatbotMessageRequest;
import ma.locavite.chatbot.repository.ChatbotConversationRepository;
import ma.locavite.document.repository.DocumentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.cache.type=none")
@AutoConfigureMockMvc
class ChatbotControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ChatbotConversationRepository conversationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String adminToken;
    private String clientToken;

    @BeforeEach
    void setUp() {
        conversationRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();

        Role adminRole = roleRepository.findByName(RoleType.ADMIN.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.ADMIN.name()).build()));
        Role clientRole = roleRepository.findByName(RoleType.CLIENT.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.CLIENT.name()).build()));

        User admin = userRepository.save(User.builder()
                .email("chatbot.admin@locavite.ma")
                .prenom("Admin")
                .nom("Bot")
                .telephone("+212600000099")
                .password(passwordEncoder.encode("Password123!"))
                .roles(Set.of(adminRole))
                .build());
        User client = userRepository.save(User.builder()
                .email("chatbot.client@locavite.ma")
                .prenom("Client")
                .nom("Bot")
                .telephone("+212600000098")
                .password(passwordEncoder.encode("Password123!"))
                .roles(Set.of(clientRole))
                .build());

        adminToken = jwtService.generateToken(admin);
        clientToken = jwtService.generateToken(client);
    }

    @AfterEach
    void tearDown() {
        conversationRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Charge la FAQ initiale en 3 langues depuis Flyway V35")
    void shouldExposeSeededMultilingualFaq() throws Exception {
        mockMvc.perform(get("/api/chatbot/faq"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(30)));

        mockMvc.perform(get("/api/chatbot/faq").param("lang", "fr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)));

        mockMvc.perform(get("/api/chatbot/faq").param("lang", "ar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)));

        mockMvc.perform(get("/api/chatbot/faq").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)));
    }

    @Test
    @DisplayName("Répond en FR/AR/EN, conserve sessionId, escalade si inconnu et enregistre les conversations")
    void shouldAnswerVisitorsMultilinguallyAndPersistSession() throws Exception {
        String sessionId = "visitor-session-001";

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("comment réserver", sessionId, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(sessionId))
                .andExpect(jsonPath("$.intent").value("BOOKING_HOW_TO"))
                .andExpect(jsonPath("$.language").value("fr"))
                .andExpect(jsonPath("$.escalated").value(false))
                .andExpect(jsonPath("$.confidence", greaterThanOrEqualTo(0.35)))
                .andExpect(jsonPath("$.quickReplies", hasSize(3)));

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("ما هي الوثائق المطلوبة؟", sessionId, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(sessionId))
                .andExpect(jsonPath("$.language").value("ar"))
                .andExpect(jsonPath("$.intent").value("REQUIRED_DOCUMENTS"))
                .andExpect(jsonPath("$.escalated").value(false))
                .andExpect(jsonPath("$.reply", containsString("رخصة سياقة")));

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("how can I extend my reservation?", sessionId, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"))
                .andExpect(jsonPath("$.intent").value("EXTENSION_POLICY"))
                .andExpect(jsonPath("$.escalated").value(false));

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("Quelle est la météo sur Mars demain ?", sessionId, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(sessionId))
                .andExpect(jsonPath("$.intent").value("ESCALATION"))
                .andExpect(jsonPath("$.escalated").value(true))
                .andExpect(jsonPath("$.reply", containsString("conseiller")));

        List<ChatbotConversation> history = conversationRepository.findBySessionIdOrderByTimestampAsc(sessionId);
        assertThat(history).hasSize(4);
        assertThat(history).extracting(ChatbotConversation::getSessionId)
                .containsOnly(sessionId);

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("   ", sessionId, null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Protège GET /api/chatbot/stats pour ADMIN uniquement et retourne les métriques")
    void shouldExposeStatsForAdminOnly() throws Exception {
        mockMvc.perform(get("/api/chatbot/stats"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/chatbot/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("Quels sont les modes de paiement ?", "sess-stats", null))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("xyz inconnu blabla", "sess-stats", null))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/chatbot/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConversations").value(2))
                .andExpect(jsonPath("$.resolvedCount").value(1))
                .andExpect(jsonPath("$.escalatedCount").value(1))
                .andExpect(jsonPath("$.resolutionRate").value(50.0))
                .andExpect(jsonPath("$.frequentQuestions[0].intent").value("PAYMENT_METHODS"));
    }

    @Test
    @DisplayName("POST /api/chatbot/escalate enregistre l'escalade humaine sans authentification requise")
    void shouldEscalateToHumanAdvisorByEmail() throws Exception {
        mockMvc.perform(post("/api/chatbot/escalate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotEscalateRequest("visitor@example.com", "Besoin d'un devis longue durée", "sess-human", "fr"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value("sess-human"))
                .andExpect(jsonPath("$.intent").value("ESCALATION"))
                .andExpect(jsonPath("$.escalated").value(true))
                .andExpect(jsonPath("$.reply", containsString("email")));

        assertThat(conversationRepository.findBySessionIdOrderByTimestampAsc("sess-human")).hasSize(1);
    }
}
