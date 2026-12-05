package ma.locavite.ocr.service;

import ma.locavite.document.domain.DocumentType;
import ma.locavite.ocr.dto.OcrCrossValidationResult;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Component
public class OcrValidationService {

    private static final Pattern CIN_FORMAT = Pattern.compile("^[A-Z]{1,2}\\d{4,7}$");
    private static final Pattern PERMIS_FORMAT = Pattern.compile("^(?:\\d{2}/\\d{5,7}|[A-Z0-9]{6,12})$");
    private static final Pattern PASSPORT_FORMAT = Pattern.compile("^[A-Z]{1,2}\\d{6,7}$");

    public OcrCrossValidationResult crossValidate(
            Map<String, Object> champs,
            String expectedNom,
            String expectedPrenom,
            String expectedNumber,
            DocumentType type) {

        List<String> ecarts = new ArrayList<>();
        Boolean matchNom = null;
        Boolean matchPrenom = null;

        String extractedNom = stringField(champs, "nom");
        if (hasText(expectedNom)) {
            if (!hasText(extractedNom)) {
                matchNom = false;
                ecarts.add("Nom attendu (" + expectedNom + ") non extrait du document");
            } else {
                matchNom = normalizeComparable(expectedNom).equals(normalizeComparable(extractedNom));
                if (!matchNom) {
                    ecarts.add("Écart sur le nom : attendu '" + expectedNom + "', extrait '" + extractedNom + "'");
                }
            }
        }

        String extractedPrenom = stringField(champs, "prenom");
        if (hasText(expectedPrenom)) {
            if (!hasText(extractedPrenom)) {
                matchPrenom = false;
                ecarts.add("Prénom attendu (" + expectedPrenom + ") non extrait du document");
            } else {
                matchPrenom = normalizeComparable(expectedPrenom).equals(normalizeComparable(extractedPrenom));
                if (!matchPrenom) {
                    ecarts.add("Écart sur le prénom : attendu '" + expectedPrenom + "', extrait '" + extractedPrenom + "'");
                }
            }
        }

        if (hasText(expectedNumber)) {
            String extractedNumber = resolveDocumentNumber(type, champs);
            if (!hasText(extractedNumber) || !normalizeComparable(expectedNumber).equals(normalizeComparable(extractedNumber))) {
                ecarts.add("Écart sur le numéro du document : attendu '" + expectedNumber
                        + "', extrait '" + (extractedNumber != null ? extractedNumber : "absent") + "'");
            }
        }

        return new OcrCrossValidationResult(ecarts.isEmpty(), matchNom, matchPrenom, ecarts);
    }

    public List<String> detectFraud(DocumentType type, Map<String, Object> champs, LocalDate referenceDate) {
        List<String> alerts = new ArrayList<>();
        LocalDate today = referenceDate != null ? referenceDate : LocalDate.now();

        LocalDate birthDate = parseIsoDate(stringField(champs, "dateNaissance"));
        LocalDate issueDate = parseIsoDate(stringField(champs, "dateDelivrance"));
        LocalDate expiryDate = parseIsoDate(stringField(champs, "dateExpiration"));

        if (expiryDate != null && expiryDate.isBefore(today)) {
            alerts.add("DOCUMENT_EXPIRE: Document expiré le " + expiryDate);
        }

        if (birthDate != null && (!birthDate.isBefore(today) || birthDate.isBefore(today.minusYears(120)))) {
            alerts.add("DATE_NAISSANCE_INCOHERENTE: Date de naissance invalide (" + birthDate + ")");
        }

        if (issueDate != null && issueDate.isAfter(today)) {
            alerts.add("DATE_DELIVRANCE_FUTURE: Date de délivrance postérieure à aujourd'hui (" + issueDate + ")");
        }

        if (issueDate != null && expiryDate != null && !expiryDate.isAfter(issueDate)) {
            alerts.add("DATES_INCOHERENTES: Date d'expiration (" + expiryDate + ") antérieure ou égale à la délivrance (" + issueDate + ")");
        }

        if (birthDate != null && expiryDate != null && !expiryDate.isAfter(birthDate)) {
            alerts.add("DATES_INCOHERENTES: Date d'expiration antérieure à la date de naissance");
        }

        if (type == DocumentType.PERMIS && birthDate != null && issueDate != null
                && issueDate.isBefore(birthDate.plusYears(16))) {
            alerts.add("AGE_INCOHERENT: Date de délivrance du permis incompatible avec l'âge du titulaire");
        }

        String docNumber = resolveDocumentNumber(type, champs);
        if (hasText(docNumber) && !isValidDocumentNumber(type, docNumber)) {
            alerts.add("FORMAT_NUMERO_INVALIDE: Numéro '" + docNumber + "' non conforme au format " + type);
        }

        return alerts;
    }

    boolean isValidDocumentNumber(DocumentType type, String docNumber) {
        String clean = docNumber.trim().toUpperCase(Locale.ROOT);
        return switch (type) {
            case CIN -> CIN_FORMAT.matcher(clean).matches();
            case PERMIS -> PERMIS_FORMAT.matcher(clean).matches();
            case PASSEPORT -> PASSPORT_FORMAT.matcher(clean).matches();
        };
    }

    private String resolveDocumentNumber(DocumentType type, Map<String, Object> champs) {
        if (champs == null || type == null) {
            return null;
        }
        return switch (type) {
            case CIN -> stringField(champs, "numeroCin");
            case PERMIS -> stringField(champs, "numeroPermis");
            case PASSEPORT -> {
                String num = stringField(champs, "numeroPasseport");
                yield num != null ? num : stringField(champs, "numero");
            }
        };
    }

    private LocalDate parseIsoDate(String value) {
        if (!hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (Exception ex) {
            return null;
        }
    }

    private String stringField(Map<String, Object> champs, String key) {
        Object val = champs != null ? champs.get(key) : null;
        return val != null ? String.valueOf(val) : null;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    String normalizeComparable(String input) {
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return nfd.replaceAll("[^A-Za-z0-9\\u0600-\\u06FF]", "").toUpperCase(Locale.ROOT);
    }
}
