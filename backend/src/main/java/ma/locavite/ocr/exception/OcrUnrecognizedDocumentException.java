package ma.locavite.ocr.exception;

public class OcrUnrecognizedDocumentException extends RuntimeException {

    public OcrUnrecognizedDocumentException(String message) {
        super(message);
    }
}
