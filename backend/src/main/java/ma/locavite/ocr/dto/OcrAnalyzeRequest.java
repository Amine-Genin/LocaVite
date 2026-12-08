package ma.locavite.ocr.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.locavite.document.domain.DocumentType;

public record OcrAnalyzeRequest(
        @NotNull(message = "L'identifiant du document est obligatoire")
        @Positive(message = "L'identifiant du document doit être positif")
        Long documentId,
        DocumentType type,
        @Size(max = 100, message = "Le nom ne doit pas dépasser 100 caractères")
        String nom,
        @Size(max = 100, message = "Le prénom ne doit pas dépasser 100 caractères")
        String prenom,
        @Size(max = 64, message = "Le numéro de document ne doit pas dépasser 64 caractères")
        String numeroDocument
) {
}
