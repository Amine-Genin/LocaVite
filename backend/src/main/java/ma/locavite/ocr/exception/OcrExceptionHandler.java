package ma.locavite.ocr.exception;

import ma.locavite.ocr.controller.OcrController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice(assignableTypes = OcrController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OcrExceptionHandler {

    @ExceptionHandler(OcrUnrecognizedDocumentException.class)
    public ResponseEntity<Map<String, Object>> handleUnrecognized(OcrUnrecognizedDocumentException ex) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity", ex.getMessage());
    }

    @ExceptionHandler(OcrProcessingException.class)
    public ResponseEntity<Map<String, Object>> handleProcessing(OcrProcessingException ex) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "OCR Engine Error", "Le service OCR est temporairement indisponible");
    }

    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String error, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("status", status.value());
        body.put("error", error);
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
