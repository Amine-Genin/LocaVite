package ma.locavite.ocr.service;

import ma.locavite.auth.domain.User;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentType;
import ma.locavite.document.exception.DocumentNotFoundException;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.document.service.MinioService;
import ma.locavite.ocr.config.OcrProperties;
import ma.locavite.ocr.domain.OcrResult;
import ma.locavite.ocr.domain.OcrValidationStatus;
import ma.locavite.ocr.dto.OcrAnalyzeRequest;
import ma.locavite.ocr.dto.OcrAnalyzeResponse;
import ma.locavite.ocr.dto.OcrCrossValidationResult;
import ma.locavite.ocr.repository.OcrResultRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class OcrService {

    private static final Logger log = LoggerFactory.getLogger(OcrService.class);

    private final ImagePreprocessor imagePreprocessor;
    private final OcrEngine ocrEngine;
    private final DocumentFieldExtractor fieldExtractor;
    private final OcrValidationService validationService;
    private final OcrResultRepository ocrResultRepository;
    private final DocumentRepository documentRepository;
    private final MinioService minioService;
    private final OcrProperties properties;

    public OcrService(
            ImagePreprocessor imagePreprocessor,
            OcrEngine ocrEngine,
            DocumentFieldExtractor fieldExtractor,
            OcrValidationService validationService,
            OcrResultRepository ocrResultRepository,
            DocumentRepository documentRepository,
            MinioService minioService,
            OcrProperties properties) {
        this.imagePreprocessor = imagePreprocessor;
        this.ocrEngine = ocrEngine;
        this.fieldExtractor = fieldExtractor;
        this.validationService = validationService;
        this.ocrResultRepository = ocrResultRepository;
        this.documentRepository = documentRepository;
        this.minioService = minioService;
        this.properties = properties;
    }

    @Transactional
    public OcrAnalyzeResponse analyze(InputStream inputStream) {
        return analyze(inputStream, null, null, null, null);
    }

    @Transactional
    public OcrAnalyzeResponse analyze(
            InputStream inputStream,
            DocumentType forcedType,
            Long documentId,
            User crossValidationUser,
            OcrAnalyzeRequest overrides) {

        PreprocessedImage preprocessed = imagePreprocessor.preprocess(inputStream);
        OcrRawResult rawResult = ocrEngine.recognize(preprocessed.image());
        String rawText = rawResult.texteBrut() != null ? rawResult.texteBrut() : "";

        DocumentType resolvedType = forcedType != null ? forcedType : fieldExtractor.detectDocumentType(rawText);
        Map<String, Object> champs = extractByType(resolvedType, rawText);

        String expectedNom = overrides != null && hasText(overrides.nom())
                ? overrides.nom()
                : (crossValidationUser != null ? crossValidationUser.getNom() : null);
        String expectedPrenom = overrides != null && hasText(overrides.prenom())
                ? overrides.prenom()
                : (crossValidationUser != null ? crossValidationUser.getPrenom() : null);
        String expectedNum = overrides != null ? overrides.numeroDocument() : null;

        OcrCrossValidationResult crossValidation = validationService.crossValidate(
                champs, expectedNom, expectedPrenom, expectedNum, resolvedType);
        List<String> fraudAlerts = validationService.detectFraud(resolvedType, champs, LocalDate.now());

        double confidence = computeGlobalConfidence(preprocessed, rawResult, resolvedType, champs);
        boolean manualReviewRequired = confidence < properties.getConfidenceThreshold()
                || !crossValidation.valide()
                || !fraudAlerts.isEmpty();

        OcrValidationStatus validationStatus = !fraudAlerts.isEmpty()
                ? OcrValidationStatus.FRAUD_SUSPECTED
                : (manualReviewRequired ? OcrValidationStatus.MANUAL_REVIEW_REQUIRED : OcrValidationStatus.AUTO_VERIFIED);

        OcrResult entity = new OcrResult();
        entity.setDocumentId(documentId);
        entity.setDocumentType(resolvedType);
        entity.setChamps(champs);
        entity.setConfiance(confidence);
        entity.setTexteBrut(rawText);
        entity.setVerificationManuelle(manualReviewRequired);
        entity.setValidationCroiseeValide(crossValidation.valide());
        entity.setAlertesFraude(fraudAlerts.isEmpty() ? null : String.join(" | ", fraudAlerts));

        OcrResult saved = ocrResultRepository.save(entity);
        log.info("Analyse OCR terminée [ocrResultId={}, documentId={}, type={}, confiance={}, verificationManuelle={}]",
                saved.getId(), documentId, resolvedType, confidence, manualReviewRequired);

        return new OcrAnalyzeResponse(
                saved.getId(),
                saved.getDocumentId(),
                saved.getDocumentType(),
                saved.getChamps(),
                saved.getConfiance(),
                saved.getTexteBrut(),
                saved.isVerificationManuelle(),
                validationStatus,
                crossValidation,
                fraudAlerts,
                saved.getCreatedAt()
        );
    }

    @Transactional
    public OcrAnalyzeResponse analyzeDocument(Long documentId, User requester, OcrAnalyzeRequest request) {
        if (requester == null) {
            throw new AccessDeniedException("Authentification requise pour analyser un document");
        }
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new DocumentNotFoundException("Document non trouvé avec l'id : " + documentId));

        boolean isOwner = document.getUser().getId().equals(requester.getId());
        boolean isPrivileged = hasAdminOrAgenceRole(requester);
        if (!isOwner && !isPrivileged) {
            throw new AccessDeniedException("Accès refusé : vous n'êtes pas autorisé à analyser ce document");
        }

        byte[] content = minioService.getObject(document.getPath());
        DocumentType targetType = (request != null && request.type() != null) ? request.type() : document.getType();
        return analyze(new ByteArrayInputStream(content), targetType, document.getId(), document.getUser(), request);
    }

    public Map<String, Object> extractCin(String rawText) {
        return fieldExtractor.extractCin(rawText);
    }

    public Map<String, Object> extractPermis(String rawText) {
        return fieldExtractor.extractPermis(rawText);
    }

    public Map<String, Object> extractPasseport(String rawText) {
        return fieldExtractor.extractPasseport(rawText);
    }

    private Map<String, Object> extractByType(DocumentType type, String rawText) {
        return switch (type) {
            case CIN -> extractCin(rawText);
            case PERMIS -> extractPermis(rawText);
            case PASSEPORT -> extractPasseport(rawText);
        };
    }

    private double computeGlobalConfidence(
            PreprocessedImage preprocessed,
            OcrRawResult rawResult,
            DocumentType type,
            Map<String, Object> champs) {
        double completeness = computeCompleteness(type, champs);
        double rawConf = Math.max(0.0, Math.min(1.0, rawResult.engineConfidence()));
        double quality = Math.max(0.0, Math.min(1.0, preprocessed.qualityScore()));

        double combined = (0.45 * rawConf) + (0.30 * completeness) + (0.25 * quality);
        if (preprocessed.blurry()) {
            combined = Math.min(combined, 0.55);
        }
        return Math.max(0.0, Math.min(1.0, Math.round(combined * 100.0) / 100.0));
    }

    private double computeCompleteness(DocumentType type, Map<String, Object> champs) {
        List<String> expectedKeys = switch (type) {
            case CIN -> List.of("nom", "prenom", "numeroCin", "dateNaissance", "dateExpiration", "lieuNaissance");
            case PERMIS -> List.of("nom", "prenom", "numeroPermis", "categories", "dateDelivrance", "dateExpiration");
            case PASSEPORT -> List.of("nom", "prenom", "numeroPasseport", "nationalite", "dateNaissance", "dateExpiration");
        };
        long present = expectedKeys.stream().filter(champs::containsKey).count();
        return (double) present / expectedKeys.size();
    }

    private boolean hasAdminOrAgenceRole(User user) {
        if (user.getRoles() == null) {
            return false;
        }
        return user.getRoles().stream().anyMatch(r -> {
            String name = r.getName();
            return "ADMIN".equalsIgnoreCase(name) || "ROLE_ADMIN".equalsIgnoreCase(name)
                    || "AGENCE".equalsIgnoreCase(name) || "ROLE_AGENCE".equalsIgnoreCase(name);
        });
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
