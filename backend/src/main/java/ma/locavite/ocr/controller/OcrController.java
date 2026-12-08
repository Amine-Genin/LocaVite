package ma.locavite.ocr.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.document.domain.DocumentType;
import ma.locavite.ocr.dto.OcrAnalyzeRequest;
import ma.locavite.ocr.dto.OcrAnalyzeResponse;
import ma.locavite.ocr.service.OcrService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/ocr")
@Tag(name = "OCR", description = "Analyse OCR automatique et extraction des données des documents (CIN, Permis, Passeport)")
@SecurityRequirement(name = "BearerAuth")
public class OcrController {

    private final OcrService ocrService;
    private final UserRepository userRepository;

    public OcrController(OcrService ocrService, UserRepository userRepository) {
        this.ocrService = ocrService;
        this.userRepository = userRepository;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Analyser un document par upload multipart ou par ID",
            description = "Prétraitement OpenCV, OCR multilingue (fra+ara), extraction des champs et détection d'incohérences.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Document analysé avec succès",
                    content = @Content(schema = @Schema(implementation = OcrAnalyzeResponse.class))),
            @ApiResponse(responseCode = "400", description = "Requête invalide (fichier ou documentId manquant)", content = @Content),
            @ApiResponse(responseCode = "401", description = "Non authentifié", content = @Content),
            @ApiResponse(responseCode = "422", description = "Document non reconnu ou illisible", content = @Content)
    })
    public ResponseEntity<OcrAnalyzeResponse> analyzeMultipart(
            @Parameter(description = "Fichier image ou PDF du document") @RequestParam(value = "file", required = false) MultipartFile file,
            @Parameter(description = "ID d'un document déjà téléversé") @RequestParam(value = "documentId", required = false) Long documentId,
            @Parameter(description = "Type explicite du document (CIN, PERMIS, PASSEPORT)") @RequestParam(value = "type", required = false) DocumentType type,
            @Parameter(description = "Nom attendu pour validation croisée") @RequestParam(value = "nom", required = false) String nom,
            @Parameter(description = "Prénom attendu pour validation croisée") @RequestParam(value = "prenom", required = false) String prenom,
            @Parameter(description = "Numéro attendu pour validation croisée") @RequestParam(value = "numeroDocument", required = false) String numeroDocument,
            @Parameter(hidden = true) @AuthenticationPrincipal User currentUser,
            @Parameter(hidden = true) Authentication authentication) throws IOException {

        User user = resolveCurrentUser(currentUser, authentication);
        OcrAnalyzeRequest overrides = new OcrAnalyzeRequest(documentId, type, nom, prenom, numeroDocument);

        if (file != null && !file.isEmpty()) {
            OcrAnalyzeResponse response = ocrService.analyze(file.getInputStream(), type, documentId, user, overrides);
            return ResponseEntity.ok(response);
        }
        if (documentId != null) {
            return ResponseEntity.ok(ocrService.analyzeDocument(documentId, user, overrides));
        }
        throw new IllegalArgumentException("Un fichier (file) ou un identifiant de document (documentId) doit être fourni.");
    }

    @PostMapping(value = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Analyser un document déjà stocké par son ID (JSON)")
    public ResponseEntity<OcrAnalyzeResponse> analyzeByJson(
            @jakarta.validation.Valid @RequestBody OcrAnalyzeRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal User currentUser,
            @Parameter(hidden = true) Authentication authentication) {
        if (request == null || request.documentId() == null) {
            throw new IllegalArgumentException("Le champ documentId est obligatoire pour une analyse JSON.");
        }
        User user = resolveCurrentUser(currentUser, authentication);
        return ResponseEntity.ok(ocrService.analyzeDocument(request.documentId(), user, request));
    }

    @PostMapping("/analyze")
    @Operation(summary = "Analyser un document déjà stocké par paramètre documentId")
    public ResponseEntity<OcrAnalyzeResponse> analyzeByParam(
            @RequestParam("documentId") Long documentId,
            @RequestParam(value = "type", required = false) DocumentType type,
            @RequestParam(value = "nom", required = false) String nom,
            @RequestParam(value = "prenom", required = false) String prenom,
            @RequestParam(value = "numeroDocument", required = false) String numeroDocument,
            @Parameter(hidden = true) @AuthenticationPrincipal User currentUser,
            @Parameter(hidden = true) Authentication authentication) {
        User user = resolveCurrentUser(currentUser, authentication);
        OcrAnalyzeRequest request = new OcrAnalyzeRequest(documentId, type, nom, prenom, numeroDocument);
        return ResponseEntity.ok(ocrService.analyzeDocument(documentId, user, request));
    }

    private User resolveCurrentUser(User currentUser, Authentication authentication) {
        if (currentUser != null) {
            return currentUser;
        }
        if (authentication != null) {
            if (authentication.getPrincipal() instanceof User user) {
                return user;
            }
            if (authentication.getName() != null) {
                return userRepository.findByEmail(authentication.getName())
                        .orElseThrow(() -> new AccessDeniedException("Utilisateur non trouvé"));
            }
        }
        throw new AccessDeniedException("Authentification requise");
    }
}
