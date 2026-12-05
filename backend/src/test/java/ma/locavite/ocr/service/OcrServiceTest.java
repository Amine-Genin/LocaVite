package ma.locavite.ocr.service;

import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.User;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import ma.locavite.document.domain.DocumentType;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.document.service.MinioService;
import ma.locavite.ocr.config.OcrProperties;
import ma.locavite.ocr.domain.OcrResult;
import ma.locavite.ocr.domain.OcrValidationStatus;
import ma.locavite.ocr.dto.OcrAnalyzeRequest;
import ma.locavite.ocr.dto.OcrAnalyzeResponse;
import ma.locavite.ocr.exception.OcrUnrecognizedDocumentException;
import ma.locavite.ocr.repository.OcrResultRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OcrServiceTest {

    @Mock
    private ImagePreprocessor imagePreprocessor;

    @Mock
    private OcrEngine ocrEngine;

    @Mock
    private OcrResultRepository ocrResultRepository;

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private MinioService minioService;

    private OcrService ocrService;

    @BeforeEach
    void setUp() {
        OcrProperties properties = new OcrProperties();
        properties.setConfidenceThreshold(0.7);
        DocumentFieldExtractor extractor = new DocumentFieldExtractor();
        OcrValidationService validationService = new OcrValidationService();
        ocrService = new OcrService(
                imagePreprocessor,
                ocrEngine,
                extractor,
                validationService,
                ocrResultRepository,
                documentRepository,
                minioService,
                properties
        );

        lenient().when(ocrResultRepository.save(any(OcrResult.class))).thenAnswer(inv -> {
            OcrResult entity = inv.getArgument(0);
            entity.setId(42L);
            entity.setCreatedAt(LocalDateTime.now());
            return entity;
        });
    }

    private PreprocessedImage sharpImage() {
        return new PreprocessedImage(new BufferedImage(800, 500, BufferedImage.TYPE_BYTE_GRAY), 0.95, 220.0, 0.0, false);
    }

    private PreprocessedImage blurryImage() {
        return new PreprocessedImage(new BufferedImage(320, 200, BufferedImage.TYPE_BYTE_GRAY), 0.28, 12.0, 0.0, true);
    }

    @Test
    @DisplayName("CIN marocaine : extraction complète des champs bilingues et validation automatique")
    void analyze_moroccanCin_extractsFieldsCorrectly() {
        String cinText = """
                ROYAUME DU MAROC
                CARTE NATIONALE D'IDENTITE
                البطاقة الوطنية للتعريف
                Nom : BENALI
                Prénom : Ahmed
                N° CIN : AB123456
                Né le : 15/05/1992
                Lieu de naissance : Casablanca
                Valable jusqu'au : 20/08/2032
                Adresse : 14 Bd Zerktouni Casablanca
                """;

        when(imagePreprocessor.preprocess(any())).thenReturn(sharpImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(cinText, 0.92));

        User client = new User();
        client.setId(2L);
        client.setNom("Benali");
        client.setPrenom("Ahmed");

        OcrAnalyzeResponse response = ocrService.analyze(
                new ByteArrayInputStream(new byte[]{1, 2, 3}),
                null,
                10L,
                client,
                null
        );

        assertThat(response.documentType()).isEqualTo(DocumentType.CIN);
        assertThat(response.champs())
                .containsEntry("nom", "BENALI")
                .containsEntry("prenom", "Ahmed")
                .containsEntry("numeroCin", "AB123456")
                .containsEntry("dateNaissance", "1992-05-15")
                .containsEntry("dateExpiration", "2032-08-20")
                .containsEntry("lieuNaissance", "Casablanca")
                .containsEntry("coteDocument", "RECTO_VERSO");
        assertThat(response.confiance()).isGreaterThanOrEqualTo(0.7);
        assertThat(response.verificationManuelleRequise()).isFalse();
        assertThat(response.statutValidation()).isEqualTo(OcrValidationStatus.AUTO_VERIFIED);
        assertThat(response.validationCroisee().valide()).isTrue();
        assertThat(response.alertesFraude()).isEmpty();

        ArgumentCaptor<OcrResult> captor = ArgumentCaptor.forClass(OcrResult.class);
        verify(ocrResultRepository).save(captor.capture());
        assertThat(captor.getValue().getDocumentId()).isEqualTo(10L);
        assertThat(captor.getValue().getTexteBrut()).contains("AB123456");
    }

    @Test
    @DisplayName("Permis marocain : extraction nom, prénom, numéro permis, catégories et dates")
    @SuppressWarnings("unchecked")
    void analyze_moroccanPermis_extractsFieldsCorrectly() {
        String permisText = """
                ROYAUME DU MAROC
                PERMIS DE CONDUIRE
                رخصة السياقة
                Nom : ALAOUI
                Prénom : Fatima
                N° Permis : 12/345678
                Catégories : A, B, BE
                Délivré le : 10/03/2020
                Valable jusqu'au : 10/03/2030
                """;

        when(imagePreprocessor.preprocess(any())).thenReturn(sharpImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(permisText, 0.90));

        OcrAnalyzeResponse response = ocrService.analyze(new ByteArrayInputStream(new byte[]{1, 2, 3}));

        assertThat(response.documentType()).isEqualTo(DocumentType.PERMIS);
        assertThat(response.champs())
                .containsEntry("nom", "ALAOUI")
                .containsEntry("prenom", "Fatima")
                .containsEntry("numeroPermis", "12/345678")
                .containsEntry("dateDelivrance", "2020-03-10")
                .containsEntry("dateExpiration", "2030-03-10");
        assertThat((List<String>) response.champs().get("categories")).containsExactly("A", "B", "BE");
        assertThat(response.confiance()).isGreaterThanOrEqualTo(0.7);
        assertThat(response.verificationManuelleRequise()).isFalse();
    }

    @Test
    @DisplayName("Passeport marocain avec MRZ : extraction des champs attendus")
    void analyze_moroccanPassport_extractsFieldsCorrectly() {
        String passportText = """
                ROYAUME DU MAROC
                PASSEPORT
                جواز السفر
                P<MARELAMRANI<<KARIM<<<<<<<<<<<<<<<<<<<<<<<<
                AB12345674MAR9004128M3109152<<<<<<<<<<<<<<02
                """;

        when(imagePreprocessor.preprocess(any())).thenReturn(sharpImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(passportText, 0.91));

        OcrAnalyzeResponse response = ocrService.analyze(new ByteArrayInputStream(new byte[]{1, 2, 3}));

        assertThat(response.documentType()).isEqualTo(DocumentType.PASSEPORT);
        assertThat(response.champs())
                .containsEntry("nom", "ELAMRANI")
                .containsEntry("prenom", "KARIM")
                .containsEntry("numero", "AB1234567")
                .containsEntry("numeroPasseport", "AB1234567")
                .containsEntry("nationalite", "Marocaine")
                .containsEntry("dateNaissance", "1990-04-12")
                .containsEntry("dateExpiration", "2031-09-15");
    }

    @Test
    @DisplayName("Document flou : confiance basse (< 0.7) déclenche vérification manuelle obligatoire")
    void analyze_blurryDocument_setsLowConfidenceAndManualVerification() {
        String cinText = """
                CARTE NATIONALE D'IDENTITE
                Nom : TAZI
                Prénom : Omar
                N° CIN : BK456789
                Né le : 01/02/1995
                Valable jusqu'au : 01/02/2031
                """;

        when(imagePreprocessor.preprocess(any())).thenReturn(blurryImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(cinText, 0.42));

        OcrAnalyzeResponse response = ocrService.analyze(new ByteArrayInputStream(new byte[]{1, 2, 3}));

        assertThat(response.confiance()).isLessThan(0.7);
        assertThat(response.verificationManuelleRequise()).isTrue();
        assertThat(response.statutValidation()).isEqualTo(OcrValidationStatus.MANUAL_REVIEW_REQUIRED);
    }

    @Test
    @DisplayName("Document non reconnu : lève une exception avec message d'erreur explicite")
    void analyze_unrecognizedDocument_throwsError() {
        when(imagePreprocessor.preprocess(any())).thenReturn(sharpImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult("Ticket de caisse supermarché Total 45.50 MAD", 0.88));

        assertThatThrownBy(() -> ocrService.analyze(new ByteArrayInputStream(new byte[]{1, 2, 3})))
                .isInstanceOf(OcrUnrecognizedDocumentException.class)
                .hasMessageContaining("Document non reconnu");
        verify(ocrResultRepository, never()).save(any());
    }

    @Test
    @DisplayName("Détection d'incohérence : date expirée, chronologie invalide et format erroné")
    void analyze_expiredAndInconsistentDates_flagsFraud() {
        String expiredPermisText = """
                PERMIS DE CONDUIRE
                Nom : IDRISSI
                Prénom : Salma
                N° Permis : INVALID#1
                Catégories : B
                Né le : 10/05/2015
                Délivré le : 15/06/2022
                Valable jusqu'au : 10/01/2021
                """;

        when(imagePreprocessor.preprocess(any())).thenReturn(sharpImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(expiredPermisText, 0.89));

        OcrAnalyzeResponse response = ocrService.analyze(
                new ByteArrayInputStream(new byte[]{1, 2, 3}),
                DocumentType.PERMIS,
                null,
                null,
                new OcrAnalyzeRequest(null, DocumentType.PERMIS, "Bennani", "Salma", null)
        );

        assertThat(response.alertesFraude())
                .anyMatch(a -> a.contains("DOCUMENT_EXPIRE"))
                .anyMatch(a -> a.contains("DATES_INCOHERENTES"))
                .anyMatch(a -> a.contains("AGE_INCOHERENT"))
                .anyMatch(a -> a.contains("FORMAT_NUMERO_INVALIDE"));
        assertThat(response.validationCroisee().valide()).isFalse();
        assertThat(response.validationCroisee().correspondanceNom()).isFalse();
        assertThat(response.verificationManuelleRequise()).isTrue();
        assertThat(response.statutValidation()).isEqualTo(OcrValidationStatus.FRAUD_SUSPECTED);
    }

    @Test
    @DisplayName("Analyse par documentId : télécharge depuis MinIO et refuse l'accès aux autres clients")
    void analyzeDocument_checksOwnershipAndReadsFromMinio() {
        User owner = new User();
        owner.setId(5L);
        owner.setNom("Benali");
        owner.setPrenom("Ahmed");

        User otherClient = new User();
        otherClient.setId(99L);
        Role clientRole = new Role();
        clientRole.setName("CLIENT");
        otherClient.setRoles(Set.of(clientRole));

        Document doc = new Document();
        doc.setId(77L);
        doc.setUser(owner);
        doc.setType(DocumentType.CIN);
        doc.setStatus(DocumentStatus.PENDING);
        doc.setPath("5/CIN/cin.png");

        when(documentRepository.findById(77L)).thenReturn(Optional.of(doc));

        assertThatThrownBy(() -> ocrService.analyzeDocument(77L, otherClient, null))
                .isInstanceOf(AccessDeniedException.class);

        when(minioService.getObject("5/CIN/cin.png")).thenReturn(new byte[]{1, 2, 3});
        when(imagePreprocessor.preprocess(any())).thenReturn(sharpImage());
        when(ocrEngine.recognize(any())).thenReturn(new OcrRawResult(
                "CARTE NATIONALE\nNom: BENALI\nPrénom: Ahmed\nN° CIN: AB987654\nValable jusqu'au: 01/01/2031",
                0.91));

        OcrAnalyzeResponse response = ocrService.analyzeDocument(77L, owner, null);
        assertThat(response.documentId()).isEqualTo(77L);
        assertThat(response.champs()).containsEntry("numeroCin", "AB987654");
    }
}
