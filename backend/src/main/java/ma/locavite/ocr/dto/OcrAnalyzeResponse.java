package ma.locavite.ocr.dto;

import ma.locavite.document.domain.DocumentType;
import ma.locavite.ocr.domain.OcrValidationStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record OcrAnalyzeResponse(
        Long id,
        Long documentId,
        DocumentType documentType,
        Map<String, Object> champs,
        double confiance,
        String texteBrut,
        boolean verificationManuelleRequise,
        OcrValidationStatus statutValidation,
        OcrCrossValidationResult validationCroisee,
        List<String> alertesFraude,
        LocalDateTime createdAt
) {
}
