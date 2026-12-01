package ma.locavite.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.locavite.admin.repository.UserActionLogRepository;
import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.RoleType;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.RoleRepository;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.auth.service.EmailService;
import ma.locavite.auth.service.JwtService;
import ma.locavite.auth.service.RefreshTokenService;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import ma.locavite.document.domain.DocumentType;
import ma.locavite.document.dto.VerifyDocumentRequest;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.document.service.MinioService;
import ma.locavite.user.dto.AssignRolesRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AdminUserControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private UserActionLogRepository userActionLogRepository;

    @MockBean
    private MinioService minioService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private EmailService emailService;

    @MockBean
    private RefreshTokenService refreshTokenService;

    private Role roleAdmin;
    private Role roleClient;
    private Role roleAgence;

    private User adminUser;
    private User clientUser;
    private String adminToken;
    private String clientToken;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        when(minioService.getPresignedUrl(anyString())).thenReturn("http://minio.test/document");

        roleAdmin = roleRepository.findByName(RoleType.ADMIN.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.ADMIN.name()).build()));
        roleClient = roleRepository.findByName(RoleType.CLIENT.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.CLIENT.name()).build()));
        roleAgence = roleRepository.findByName(RoleType.AGENCE.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.AGENCE.name()).build()));

        adminUser = User.builder()
                .nom("AdminNom")
                .prenom("AdminPrenom")
                .email("admin@locavite.ma")
                .telephone("+212600112233")
                .password(passwordEncoder.encode("Password123!"))
                .roles(Set.of(roleAdmin))
                .build();
        adminUser = userRepository.save(adminUser);

        clientUser = User.builder()
                .nom("ClientNom")
                .prenom("ClientPrenom")
                .email("client@locavite.ma")
                .telephone("+212699887766")
                .password(passwordEncoder.encode("Password123!"))
                .roles(Set.of(roleClient))
                .build();
        clientUser = userRepository.save(clientUser);

        adminToken = jwtService.generateToken(adminUser);
        clientToken = jwtService.generateToken(clientUser);
    }

    @Test
    @DisplayName("GET /api/admin/users - Succès : 200 OK avec liste paginée de DTO sans mot de passe pour ADMIN")
    void getUsers_asAdmin_shouldReturn200AndPagedUsersWithoutPasswords() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.content[0].password").doesNotExist())
                .andExpect(jsonPath("$.content[1].password").doesNotExist())
                .andExpect(jsonPath("$.content[*].email", hasItems("admin@locavite.ma", "client@locavite.ma")));
    }

    @Test
    @DisplayName("GET /api/admin/users - Échec : 403 Forbidden pour CLIENT")
    void getUsers_asClient_shouldReturn403Forbidden() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)));
    }

    @Test
    @DisplayName("GET /api/admin/users - Échec : 401 Unauthorized sans token")
    void getUsers_withoutToken_shouldReturn401Unauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Succès : 200 OK lorsque ADMIN assigne de nouveaux rôles")
    void assignRole_asAdmin_shouldReturn200AndUpdatedRoles() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of("CLIENT", "AGENCE"))
                .build();

        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(clientUser.getId().intValue())))
                .andExpect(jsonPath("$.email", is("client@locavite.ma")))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("CLIENT", "AGENCE")))
                .andExpect(jsonPath("$.password").doesNotExist());

        // Vérification de la persistance en base de données
        User updatedUser = userRepository.findById(clientUser.getId()).orElseThrow();
        assertTrue(updatedUser.getRoles().stream().anyMatch(r -> "CLIENT".equals(r.getName())));
        assertTrue(updatedUser.getRoles().stream().anyMatch(r -> "AGENCE".equals(r.getName())));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Échec : 403 Forbidden lorsque CLIENT tente d'assigner un rôle")
    void assignRole_asClient_shouldReturn403Forbidden() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of("ADMIN"))
                .build();

        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Échec : 401 Unauthorized sans token")
    void assignRole_withoutToken_shouldReturn401Unauthorized() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of("AGENCE"))
                .build();

        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Échec : 400 Bad Request si le rôle est inexistant")
    void assignRole_withInvalidRole_shouldReturn400BadRequest() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of("SUPER_ADMIN_INCONNU"))
                .build();

        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.message", containsString("Rôle inexistant")));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Échec : 404 Not Found si l'utilisateur est inexistant")
    void assignRole_withNonExistingUser_shouldReturn404NotFound() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of("CLIENT"))
                .build();

        mockMvc.perform(put("/api/admin/users/999999/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.message", containsString("Utilisateur non trouvé")));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Échec : 400 Bad Request si l'admin tente de se retirer lui-même le rôle ADMIN")
    void assignRole_adminDemotingThemselves_shouldReturn400BadRequest() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of("CLIENT", "AGENCE"))
                .build();

        mockMvc.perform(put("/api/admin/users/" + adminUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.message", containsString("Un administrateur ne peut pas se retirer lui-même le rôle ADMIN")));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/roles - Échec : 400 Bad Request sur validation @Valid si la liste est vide")
    void assignRole_withEmptyRolesList_shouldReturn400BadRequest() throws Exception {
        AssignRolesRequest request = AssignRolesRequest.builder()
                .roles(Set.of())
                .build();

        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.errors.roles", notNullValue()));
    }

    @Test
    @DisplayName("GET /api/admin/users - filtre par rôle, statut et recherche")
    void getUsers_withFilters_shouldReturnMatchingUsers() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("role", "CLIENT")
                        .param("status", "ACTIVE")
                        .param("search", "client@locavite.ma"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].email", is("client@locavite.ma")));
    }

    @Test
    @DisplayName("GET /api/admin/users - filtre les utilisateurs selon la validation de leurs documents")
    void getUsers_withVerifiedDocumentsFilter_shouldReturnOnlyVerifiedUsers() throws Exception {
        documentRepository.save(Document.builder()
                .user(clientUser)
                .type(DocumentType.CIN)
                .path(clientUser.getId() + "/CIN/validated-document.pdf")
                .status(DocumentStatus.VALIDATED)
                .build());

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("documentsVerified", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].email", is("client@locavite.ma")))
                .andExpect(jsonPath("$.content[0].documentsVerified", is(true)));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id} - met à jour les informations et journalise l'action")
    void updateUser_shouldPersistChangesAndLogAction() throws Exception {
        mockMvc.perform(put("/api/admin/users/" + clientUser.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nom": "NouveauNom",
                                  "prenom": "NouveauPrenom",
                                  "email": "new-client@locavite.ma",
                                  "telephone": "+212600000001"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("new-client@locavite.ma")))
                .andExpect(jsonPath("$.nom", is("NouveauNom")));

        assertTrue(userActionLogRepository.findByUserIdOrderByTimestampDesc(clientUser.getId()).stream()
                .anyMatch(log -> "USER_UPDATED".equals(log.getAction())));
    }

    @Test
    @DisplayName("GET /api/admin/users/{id} - retourne les statistiques du compte")
    void getUser_shouldReturnUserStatistics() throws Exception {
        mockMvc.perform(get("/api/admin/users/" + clientUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationCount", is(0)))
                .andExpect(jsonPath("$.totalSpent", is(0)))
                .andExpect(jsonPath("$.lastLoginAt", nullValue()));
    }

    @Test
    @DisplayName("PUT /deactivate - désactive le compte, bloque le JWT et refuse la connexion")
    void deactivateUser_shouldBlockLoginAndExistingAccessToken() throws Exception {
        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif", is(false)));

        assertFalse(userRepository.findById(clientUser.getId()).orElseThrow().isEnabled());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"client@locavite.ma","password":"Password123!"}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("PUT /roles - permet de retirer le rôle ADMIN lorsqu'un autre administrateur reste actif")
    void changeRoles_withAnotherActiveAdmin_shouldPreserveAdminAccess() throws Exception {
        User secondAdmin = userRepository.save(User.builder()
                .nom("SecondAdmin")
                .prenom("Admin")
                .email("second-admin@locavite.ma")
                .telephone("+212600112234")
                .password(passwordEncoder.encode("Password123!"))
                .roles(Set.of(roleAdmin))
                .build());

        mockMvc.perform(put("/api/admin/users/" + secondAdmin.getId() + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(AssignRolesRequest.builder()
                                .roles(Set.of("CLIENT"))
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("CLIENT")));
    }

    @Test
    @DisplayName("DELETE /api/admin/users/{id} - supprime logiquement et conserve une trace d'action")
    void deleteUser_shouldSoftDeleteAndLogAction() throws Exception {
        mockMvc.perform(delete("/api/admin/users/" + clientUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        User deletedUser = userRepository.findById(clientUser.getId()).orElseThrow();
        assertFalse(deletedUser.isEnabled());
        assertTrue(deletedUser.getDeletedAt() != null);
        assertTrue(userActionLogRepository.findByUserIdOrderByTimestampDesc(clientUser.getId()).stream()
                .anyMatch(log -> "USER_DELETED".equals(log.getAction())));
    }

    @Test
    @DisplayName("PUT /documents/{docId}/verify - vérifie le document du compte et journalise l'action")
    void verifyDocument_shouldUpdateStatusAndCreateActionLog() throws Exception {
        Document document = documentRepository.save(Document.builder()
                .user(clientUser)
                .type(DocumentType.CIN)
                .path(clientUser.getId() + "/CIN/document.pdf")
                .status(DocumentStatus.PENDING)
                .build());

        mockMvc.perform(put("/api/admin/users/" + clientUser.getId() + "/documents/" + document.getId() + "/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyDocumentRequest(DocumentStatus.VALIDATED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("VALIDATED")))
                .andExpect(jsonPath("$.verifiedBy", is(adminUser.getId().intValue())));

        assertTrue(documentRepository.findById(document.getId()).orElseThrow().getStatus() == DocumentStatus.VALIDATED);
        assertTrue(userActionLogRepository.findByUserIdOrderByTimestampDesc(clientUser.getId()).stream()
                .anyMatch(log -> "USER_DOCUMENT_VERIFIED".equals(log.getAction())));
    }

    @Test
    @DisplayName("GET /api/admin/users/{id}/documents - retourne les documents avec leur URL")
    void getUserDocuments_shouldReturnDocumentsWithPresignedUrl() throws Exception {
        documentRepository.save(Document.builder()
                .user(clientUser)
                .type(DocumentType.CIN)
                .path(clientUser.getId() + "/CIN/viewable-document.pdf")
                .status(DocumentStatus.PENDING)
                .build());

        mockMvc.perform(get("/api/admin/users/" + clientUser.getId() + "/documents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].url", is("http://minio.test/document")));
    }

    @Test
    @DisplayName("PUT /documents/{docId}/verify - refuse un document appartenant à un autre utilisateur")
    void verifyDocument_forDifferentUser_shouldReturnNotFound() throws Exception {
        Document document = documentRepository.save(Document.builder()
                .user(clientUser)
                .type(DocumentType.CIN)
                .path(clientUser.getId() + "/CIN/other-document.pdf")
                .status(DocumentStatus.PENDING)
                .build());

        mockMvc.perform(put("/api/admin/users/" + adminUser.getId() + "/documents/" + document.getId() + "/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyDocumentRequest(DocumentStatus.VALIDATED))))
                .andExpect(status().isNotFound());

        assertTrue(documentRepository.findById(document.getId()).orElseThrow().getStatus() == DocumentStatus.PENDING);
    }
}
