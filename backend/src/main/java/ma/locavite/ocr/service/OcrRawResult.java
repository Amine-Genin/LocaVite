package ma.locavite.ocr.service;

public record OcrRawResult(
        String texteBrut,
        double engineConfidence
) {
}
