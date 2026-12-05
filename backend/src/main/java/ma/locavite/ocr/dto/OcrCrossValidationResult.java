package ma.locavite.ocr.dto;

import java.util.List;

public record OcrCrossValidationResult(
        boolean valide,
        Boolean correspondanceNom,
        Boolean correspondancePrenom,
        List<String> ecarts
) {
}
