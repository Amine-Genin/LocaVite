package ma.locavite.ocr.controller;

import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.RoleRepository;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import ma.locavite.document.domain.DocumentType;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.document.service.MinioService;
import ma.locavite.ocr.repository.OcrResultRepository;
import ma.locavite.ocr.service.OcrEngine;
import ma.locavite.ocr.service.OcrRawResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.cache.type=none")
@AutoConfigureMockMvc
class OcrControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OcrResultRepository ocrResultRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @MockBean
    private OcrEngine ocrEngine;

    @MockBean
    private MinioService minioService;

    private User testClient;
    private byte[] sharpPng;
    private byte[] blurryPng;

    @BeforeEach
    void setUp() throws Exception {
        ocrResultRepository.deleteAll();
        documentRepository.deleteAll();

        Role clientRole = roleRepository.findByName("CLIENT").orElseGet(() -> {
            Role r = new Role();
            r.setName("CLIENT");
            return roleRepository.save(r);
        });

        testClient = userRepository.findByEmail("ocr.client@locavite.ma").orElseGet(() -> {
            User u = new User();
            u.setNom("Benali");
            u.setPrenom("Ahmed");
            u.setEmail("ocr.client@locavite.ma");
            u.setTelephone("0612345678");
            u.setPassword("encoded-password");
            u.setRoles(Set.of(clientRole));
            return userRepository.save(u);
        });

        sharpPng = createPng(true);
        blurryPng = createPng(false);
    }

    @AfterEach
    void tearDown() {
        ocrResultRepository.deleteAll();
        documentRepository.deleteAll();
    }

    private byte[] createPng(boolean sharp) throws Exception {
        BufferedImage image = new BufferedImage(800, 500, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 800, 500);
        if (sharp) {
            g.setColor(Color.BLACK);
            g.setFont(new Font("SansSerif", Font.BOLD, 34));
            g.drawString("CARTE NATIONALE D IDENTITE", 60, 120);
            g.drawString("AB123456 BENALI AHMED", 60, 210);
        }
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "png", baos);
        return baos.toByteArray();
    }

    @Test
    @DisplayName("POST /api/ocr/analyze sans authentification -> 401")
    void analyze_unauthenticated_returns401() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "cin.png", "image/png", sharpPng);
        mockMvc.perform(multipart("/api/ocr/analyze").file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ocr.client@locavite.ma", roles = "CLIENT")
    @DisplayName("POST /api/ocr/analyze multipart CIN marocaine -> 200 et sauvegarde ocr_results")
    void analyze_multipartCin_returnsExtractedFieldsAndPersists() throws Exception {
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult("""
                ROYAUME DU MAROC
                CARTE NATIONALE D'IDENTITE
                Nom : BENALI
                Prénom : Ahmed
                N° CIN : AB123456
                Né le : 15/05/1992
                Lieu de naissance : Casablanca
                Valable jusqu'au : 20/08/2032
                """, 0.93));

        MockMultipartFile file = new MockMultipartFile("file", "cin.png", "image/png", sharpPng);

        mockMvc.perform(multipart("/api/ocr/analyze").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentType").value("CIN"))
                .andExpect(jsonPath("$.champs.numeroCin").value("AB123456"))
                .andExpect(jsonPath("$.champs.nom").value("BENALI"))
                .andExpect(jsonPath("$.champs.prenom").value("Ahmed"))
                .andExpect(jsonPath("$.verificationManuelleRequise").value(false))
                .andExpect(jsonPath("$.validationCroisee.valide").value(true));

        assertThat(ocrResultRepository.count()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = "ocr.client@locavite.ma", roles = "CLIENT")
    @DisplayName("POST /api/ocr/analyze document flou -> confiance < 0.7 et vérification manuelle")
    void analyze_blurryImage_requiresManualVerification() throws Exception {
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(
                "PERMIS DE CONDUIRE\nNom: BENALI\nPrénom: Ahmed\nN° Permis: 12/345678\nCatégories: B\nValable jusqu'au: 01/01/2032",
                0.50));

        MockMultipartFile file = new MockMultipartFile("file", "permis-blur.png", "image/png", blurryPng);

        mockMvc.perform(multipart("/api/ocr/analyze").file(file).param("type", "PERMIS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentType").value("PERMIS"))
                .andExpect(jsonPath("$.verificationManuelleRequise").value(true))
                .andExpect(jsonPath("$.statutValidation").value("MANUAL_REVIEW_REQUIRED"));
    }

    @Test
    @WithMockUser(username = "ocr.client@locavite.ma", roles = "CLIENT")
    @DisplayName("POST /api/ocr/analyze document non reconnu -> 422 avec message d'erreur")
    void analyze_unrecognizedDocument_returns422() throws Exception {
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult("Image aléatoire sans champ officiel", 0.70));

        MockMultipartFile file = new MockMultipartFile("file", "unknown.png", "image/png", sharpPng);

        mockMvc.perform(multipart("/api/ocr/analyze").file(file))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Document non reconnu")));
    }

    @Test
    @WithMockUser(username = "ocr.client@locavite.ma", roles = "CLIENT")
    @DisplayName("POST /api/ocr/analyze par documentId JSON -> lit depuis MinIO et détecte document expiré")
    void analyze_byDocumentId_detectsExpiredDocument() throws Exception {
        Document doc = new Document();
        doc.setUser(testClient);
        doc.setType(DocumentType.CIN);
        doc.setStatus(DocumentStatus.PENDING);
        doc.setPath(testClient.getId() + "/CIN/" + UUID.randomUUID() + ".png");
        doc = documentRepository.save(doc);

        when(minioService.getObject(doc.getPath())).thenReturn(sharpPng);
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult("""
                CARTE NATIONALE D'IDENTITE
                Nom : BENALI
                Prénom : Ahmed
                N° CIN : AB123456
                Valable jusqu'au : 01/01/2020
                """, 0.91));

        mockMvc.perform(post("/api/ocr/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentId\":" + doc.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(doc.getId()))
                .andExpect(jsonPath("$.verificationManuelleRequise").value(true))
                .andExpect(jsonPath("$.statutValidation").value("FRAUD_SUSPECTED"))
                .andExpect(jsonPath("$.alertesFraude[0]").value(org.hamcrest.Matchers.containsString("DOCUMENT_EXPIRE")));

        assertThat(ocrResultRepository.findTopByDocumentIdOrderByCreatedAtDesc(doc.getId())).isPresent();
    }
}
