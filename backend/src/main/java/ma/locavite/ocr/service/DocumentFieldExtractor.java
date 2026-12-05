package ma.locavite.ocr.service;

import ma.locavite.document.domain.DocumentType;
import ma.locavite.ocr.exception.OcrUnrecognizedDocumentException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DocumentFieldExtractor {

    private static final Pattern CIN_NUMBER_PATTERN = Pattern.compile("\\b([A-Z]{1,2}\\s?\\d{4,7})\\b");
    private static final Pattern PERMIS_NUMBER_PATTERN = Pattern.compile(
            "(?i)(?:\\bN[°o]\\s*(?:de\\s*)?(?:permis|titre)?|\\bNum[eé]ro\\s*(?:de\\s*)?(?:permis|titre)?|\\bPermis\\s*N[°o]?|رقم\\s*الرخصة)\\s*[:\\-]?\\s*([A-Z0-9#/\\-]{5,15})|\\b(\\d{2}/\\d{5,7})\\b");
    private static final Pattern PASSPORT_NUMBER_PATTERN = Pattern.compile(
            "(?i)(?:passeport\\s*n[°o]?|n[°o]\\s*(?:du\\s*)?passeport|passport\\s*no\\.?|رقم\\s*الجواز)\\s*[:\\-]?\\s*([A-Z]{1,2}\\d{6,7})|\\b([A-Z]{2}\\d{7})\\b");
    private static final Pattern MRZ_PASSPORT_LINE1 = Pattern.compile("P<[A-Z]{3}([A-Z<]+?)<<([A-Z<]+)");
    private static final Pattern MRZ_PASSPORT_LINE2 = Pattern.compile("([A-Z0-9]{7,9})[0-9<]([A-Z]{3})(\\d{6})[0-9][MF<](\\d{6})[0-9]");
    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{2}[./-]\\d{2}[./-]\\d{4}|\\d{4}[./-]\\d{2}[./-]\\d{2})");
    private static final Set<String> VALID_PERMIS_CATEGORIES = Set.of("AM", "A1", "A", "B", "C", "D", "EB", "EC", "ED", "BE", "CE", "DE");

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    public String normalizeDigits(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            if (c >= '\u0660' && c <= '\u0669') {
                sb.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                sb.append((char) ('0' + (c - '\u06F0')));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public DocumentType detectDocumentType(String rawText) {
        String normalized = normalizeDigits(rawText);
        if (normalized.isBlank()) {
            throw new OcrUnrecognizedDocumentException(
                    "Document non reconnu : aucun texte lisible n'a été extrait de l'image.");
        }
        String upper = normalized.toUpperCase(Locale.ROOT);

        if (upper.contains("PERMIS DE CONDUIRE") || upper.contains("رخصة السياقة")
                || upper.contains("N° PERMIS") || upper.contains("CATEGORIES")
                || upper.contains("CATÉGORIES")) {
            return DocumentType.PERMIS;
        }
        if (upper.contains("PASSEPORT") || upper.contains("PASSPORT")
                || upper.contains("جواز السفر") || MRZ_PASSPORT_LINE1.matcher(upper).find()) {
            return DocumentType.PASSEPORT;
        }
        if (upper.contains("CARTE NATIONALE") || upper.contains("CNIE") || upper.contains("C.N.I")
                || upper.contains("البطاقة الوطنية") || upper.contains("رقم البطاقة")
                || (upper.contains("ROYAUME DU MAROC") && CIN_NUMBER_PATTERN.matcher(upper).find())) {
            return DocumentType.CIN;
        }

        throw new OcrUnrecognizedDocumentException(
                "Document non reconnu : le texte extrait ne correspond ni à une CIN, ni à un permis, ni à un passeport marocain.");
    }

    public Map<String, Object> extract(DocumentType type, String rawText) {
        if (type == null) {
            throw new OcrUnrecognizedDocumentException("Type de document inconnu");
        }
        return switch (type) {
            case CIN -> extractCin(rawText);
            case PERMIS -> extractPermis(rawText);
            case PASSEPORT -> extractPasseport(rawText);
        };
    }

    public Map<String, Object> extractCin(String rawText) {
        String text = normalizeDigits(rawText);
        Map<String, Object> fields = new LinkedHashMap<>();

        String nom = extractLabeledValue(text,
                "(?:Nom(?:\\s+de\\s+famille)?|الاسم\\s*العائلي)");
        String prenom = extractLabeledValue(text,
                "(?:Pr[eé]nom|الاسم\\s*الشخصي)");
        String numeroCin = extractCinNumber(text);
        String dateNaissance = extractLabeledDate(text,
                "(?:N[eé](?:\\(e\\)|e)?\\s+le|Date\\s+de\\s+naissance|تاريخ\\s*الازدياد)");
        String lieuNaissance = extractLabeledValue(text,
                "(?:N[eé](?:\\(e\\)|e)?\\s+[àa]|Lieu\\s+de\\s+naissance|مكان\\s*الازدياد)");
        String dateExpiration = extractLabeledDate(text,
                "(?:Valable\\s+jusqu['’]?au|Date\\s+d['’]?expiration|Expire\\s+le|صالحة\\s*إلى\\s*غاية)");
        String adresse = extractLabeledValue(text,
                "(?:Adresse|Demeurant\\s+[àa]|العنوان)");

        if (nom != null) fields.put("nom", cleanName(nom));
        if (prenom != null) fields.put("prenom", cleanName(prenom));
        if (numeroCin != null) fields.put("numeroCin", numeroCin);
        if (dateNaissance != null) fields.put("dateNaissance", dateNaissance);
        if (lieuNaissance != null) fields.put("lieuNaissance", cleanLocation(lieuNaissance));
        if (dateExpiration != null) fields.put("dateExpiration", dateExpiration);
        if (adresse != null) fields.put("adresse", adresse);

        boolean hasVerso = adresse != null || text.toUpperCase(Locale.ROOT).contains("FILS DE")
                || text.toUpperCase(Locale.ROOT).contains("FILLE DE") || text.contains("بن");
        boolean hasRecto = numeroCin != null || nom != null || dateNaissance != null;
        if (hasRecto && hasVerso) {
            fields.put("coteDocument", "RECTO_VERSO");
        } else if (hasVerso) {
            fields.put("coteDocument", "VERSO");
        } else {
            fields.put("coteDocument", "RECTO");
        }

        if (fields.size() <= 1 && numeroCin == null && nom == null && dateNaissance == null) {
            throw new OcrUnrecognizedDocumentException(
                    "Impossible d'extraire les champs d'une CIN marocaine depuis ce document.");
        }
        return fields;
    }

    public Map<String, Object> extractPermis(String rawText) {
        String text = normalizeDigits(rawText);
        Map<String, Object> fields = new LinkedHashMap<>();

        String nom = extractLabeledValue(text, "(?:Nom|الاسم\\s*العائلي)");
        String prenom = extractLabeledValue(text, "(?:Pr[eé]nom|الاسم\\s*الشخصي)");
        String numeroPermis = extractPermisNumber(text);
        List<String> categories = extractPermisCategories(text);
        String dateNaissance = extractLabeledDate(text,
                "(?:N[eé](?:\\(e\\)|e)?\\s+le|Date\\s+de\\s+naissance|تاريخ\\s*الازدياد)");
        String dateDelivrance = extractLabeledDate(text,
                "(?:D[eé]livr[eé](?:\\(e\\)|e)?\\s+le|Date\\s+de\\s+d[eé]livrance|مسلمة\\s*في|تاريخ\\s*التسليم)");
        String dateExpiration = extractLabeledDate(text,
                "(?:Valable\\s+jusqu['’]?au|Date\\s+d['’]?expiration|Expire\\s+le|صالحة\\s*إلى\\s*غاية)");

        if (nom != null) fields.put("nom", cleanName(nom));
        if (prenom != null) fields.put("prenom", cleanName(prenom));
        if (numeroPermis != null) fields.put("numeroPermis", numeroPermis);
        if (!categories.isEmpty()) fields.put("categories", categories);
        if (dateNaissance != null) fields.put("dateNaissance", dateNaissance);
        if (dateDelivrance != null) fields.put("dateDelivrance", dateDelivrance);
        if (dateExpiration != null) fields.put("dateExpiration", dateExpiration);

        if (numeroPermis == null && categories.isEmpty() && nom == null) {
            throw new OcrUnrecognizedDocumentException(
                    "Impossible d'extraire les champs d'un permis de conduire marocain depuis ce document.");
        }
        return fields;
    }

    public Map<String, Object> extractPasseport(String rawText) {
        String text = normalizeDigits(rawText);
        Map<String, Object> fields = new LinkedHashMap<>();

        String nom = extractLabeledValue(text, "(?:Nom|Surname|الاسم\\s*العائلي)");
        String prenom = extractLabeledValue(text, "(?:Pr[eé]nom|Given\\s+names?|الاسم\\s*الشخصي)");
        String numero = extractPassportNumber(text);
        String nationalite = extractLabeledValue(text, "(?:Nationalit[eé]|Nationality|الجنسية)");
        String dateNaissance = extractLabeledDate(text,
                "(?:N[eé](?:\\(e\\)|e)?\\s+le|Date\\s+de\\s+naissance|Date\\s+of\\s+birth|تاريخ\\s*الازدياد)");
        String dateExpiration = extractLabeledDate(text,
                "(?:Valable\\s+jusqu['’]?au|Date\\s+d['’]?expiration|Date\\s+of\\s+expiry|صالحة\\s*إلى\\s*غاية)");

        // Fallback ICAO MRZ (2 lignes passeport)
        String compactMrz = text.replace(" ", "").toUpperCase(Locale.ROOT);
        Matcher mrz1 = MRZ_PASSPORT_LINE1.matcher(compactMrz);
        if (mrz1.find()) {
            if (nom == null) nom = mrz1.group(1).replace('<', ' ').trim();
            if (prenom == null) prenom = mrz1.group(2).replace('<', ' ').trim();
            if (nationalite == null) nationalite = "Marocaine";
        }
        Matcher mrz2 = MRZ_PASSPORT_LINE2.matcher(compactMrz);
        if (mrz2.find()) {
            if (numero == null) numero = mrz2.group(1).replace("<", "");
            if (nationalite == null) nationalite = "MAR".equals(mrz2.group(2)) ? "Marocaine" : mrz2.group(2);
            if (dateNaissance == null) dateNaissance = parseMrzDate(mrz2.group(3), false);
            if (dateExpiration == null) dateExpiration = parseMrzDate(mrz2.group(4), true);
        }

        if (nom != null) fields.put("nom", cleanName(nom));
        if (prenom != null) fields.put("prenom", cleanName(prenom));
        if (numero != null) {
            fields.put("numero", numero);
            fields.put("numeroPasseport", numero);
        }
        if (nationalite != null) fields.put("nationalite", nationalite.trim());
        if (dateNaissance != null) fields.put("dateNaissance", dateNaissance);
        if (dateExpiration != null) fields.put("dateExpiration", dateExpiration);

        if (numero == null && nom == null) {
            throw new OcrUnrecognizedDocumentException(
                    "Impossible d'extraire les champs d'un passeport depuis ce document.");
        }
        return fields;
    }

    private String extractLabeledValue(String text, String labelRegex) {
        Pattern pattern = Pattern.compile(
                "(?im)^[^\\S\\r\\n]*" + labelRegex + "\\s*[:\\-]?\\s*([^\\r\\n]+)$");
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            String value = matcher.group(1).trim();
            return value.isBlank() ? null : value;
        }
        return null;
    }

    private String extractLabeledDate(String text, String labelRegex) {
        Pattern pattern = Pattern.compile(
                "(?im)" + labelRegex + "[^\\r\\n\\d]*(" + DATE_PATTERN.pattern() + ")");
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return normalizeDate(matcher.group(1));
        }
        return null;
    }

    private String extractCinNumber(String text) {
        String labeled = extractLabeledValue(text, "(?:N[°o]?\\s*CIN|CIN\\s*N[°o]?|N[°o]?|رقم\\s*البطاقة)");
        if (labeled != null) {
            Matcher labeledMatcher = CIN_NUMBER_PATTERN.matcher(labeled.toUpperCase(Locale.ROOT));
            if (labeledMatcher.find()) {
                return labeledMatcher.group(1).replaceAll("\\s+", "");
            }
        }
        Matcher matcher = CIN_NUMBER_PATTERN.matcher(text.toUpperCase(Locale.ROOT));
        while (matcher.find()) {
            String candidate = matcher.group(1).replaceAll("\\s+", "");
            if (!candidate.startsWith("20") && !candidate.startsWith("19")) {
                return candidate;
            }
        }
        return null;
    }

    private String extractPermisNumber(String text) {
        Matcher matcher = PERMIS_NUMBER_PATTERN.matcher(text);
        if (matcher.find()) {
            String val = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            return val != null ? val.trim().toUpperCase(Locale.ROOT) : null;
        }
        return null;
    }

    private List<String> extractPermisCategories(String text) {
        Set<String> found = new LinkedHashSet<>();
        String labeled = extractLabeledValue(text, "(?:Cat[eé]gorie\\(?s\\)?|الصنف)");
        if (labeled != null) {
            for (String token : labeled.toUpperCase(Locale.ROOT).split("[,;\\s/]+")) {
                if (VALID_PERMIS_CATEGORIES.contains(token)) {
                    found.add(token);
                }
            }
        }
        if (found.isEmpty()) {
            Matcher catLine = Pattern.compile("(?im)\\b(A1|A|B|C|D|EB|EC|ED|BE|CE|DE)\\b").matcher(text.toUpperCase(Locale.ROOT));
            while (catLine.find()) {
                found.add(catLine.group(1));
            }
        }
        return new ArrayList<>(found);
    }

    private String extractPassportNumber(String text) {
        Matcher matcher = PASSPORT_NUMBER_PATTERN.matcher(text.toUpperCase(Locale.ROOT));
        if (matcher.find()) {
            String val = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            return val != null ? val.trim().toUpperCase(Locale.ROOT) : null;
        }
        return null;
    }

    public String normalizeDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        String trimmed = rawDate.trim();
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, formatter).toString();
            } catch (DateTimeParseException ignored) {
                // Try next format
            }
        }
        return null;
    }

    private String parseMrzDate(String yymmdd, boolean futureBias) {
        if (yymmdd == null || yymmdd.length() != 6) {
            return null;
        }
        try {
            int yy = Integer.parseInt(yymmdd.substring(0, 2));
            int mm = Integer.parseInt(yymmdd.substring(2, 4));
            int dd = Integer.parseInt(yymmdd.substring(4, 6));
            int currentYy = LocalDate.now().getYear() % 100;
            int year = futureBias
                    ? (yy <= currentYy + 20 ? 2000 + yy : 1900 + yy)
                    : (yy <= currentYy ? 2000 + yy : 1900 + yy);
            return LocalDate.of(year, mm, dd).toString();
        } catch (Exception ex) {
            return null;
        }
    }

    private String cleanName(String value) {
        return value.replaceAll("[|/\\\\_]+", " ").replaceAll("\\s+", " ").trim();
    }

    private String cleanLocation(String value) {
        return value.replaceAll("\\s+", " ").trim();
    }
}
