package ma.locavite.ocr.dto;

import ma.locavite.document.domain.DocumentType;

public record OcrAnalyzeRequest(
        Long documentId,
        DocumentType type,
        String nom,
        String prenom,
        String numeroDocument
) {
}
