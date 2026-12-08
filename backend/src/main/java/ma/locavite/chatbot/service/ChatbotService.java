package ma.locavite.chatbot.service;

import ma.locavite.chatbot.domain.ChatbotConversation;
import ma.locavite.chatbot.domain.FaqEntry;
import ma.locavite.chatbot.dto.ChatbotMessageResponse;
import ma.locavite.chatbot.dto.ChatbotStatsResponse;
import ma.locavite.chatbot.dto.FaqEntryResponse;
import ma.locavite.chatbot.repository.ChatbotConversationRepository;
import ma.locavite.chatbot.repository.FaqEntryRepository;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.service.WhatsAppService;
import ma.locavite.reservation.domain.ContractLanguage;
import org.apache.commons.text.similarity.CosineSimilarity;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
public class ChatbotService {

    public static final String INTENT_ESCALATION = "ESCALATION";
    private static final double CONFIDENCE_THRESHOLD = 0.35;
    private static final int QUICK_REPLIES_LIMIT = 3;

    private static final Pattern ARABIC_PATTERN = Pattern.compile("[\\u0600-\\u06FF]");
    private static final Pattern ARABIC_DIACRITICS = Pattern.compile("[\\u064B-\\u065F\\u0670]");
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}\\s]");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Pattern FRENCH_ACCENTS = Pattern.compile("[éèêëàâîïôöùûüçÉÈÊËÀÂÎÏÔÖÙÛÜÇ]");

    private static final Set<String> STOPWORDS = Set.copyOf(List.of(
            "le", "la", "les", "de", "du", "des", "un", "une", "et", "ou", "en", "a", "au", "aux",
            "est", "sont", "que", "qui", "quoi", "quel", "quelle", "quels", "quelles", "comment",
            "pour", "avec", "sans", "dans", "sur", "par", "ma", "mon", "mes", "votre", "vos", "je", "il",
            "the", "an", "is", "are", "was", "to", "of", "in", "on", "for", "with", "do", "does",
            "can", "i", "my", "how", "what", "which", "where", "when", "available",
            "من", "في", "على", "الى", "عن", "هل", "ما", "هي", "هو", "كيف", "متى", "اين", "مع", "و", "او"
    ));

    private static final Set<String> FRENCH_HINTS = Set.of(
            "comment", "quels", "quelles", "quel", "quelle", "reserver", "reservation", "vehicule",
            "voiture", "paiement", "annuler", "remboursement", "prolonger", "aeroport", "livraison",
            "agence", "vendre", "occasion", "estimation", "documents", "necessaires", "ma", "mon"
    );

    private static final Set<String> ENGLISH_HINTS = Set.of(
            "how", "what", "which", "book", "booking", "reserve", "reservation", "vehicle", "car",
            "payment", "methods", "cancel", "refund", "policy", "extend", "airport", "delivery",
            "contact", "agency", "sell", "estimate", "used", "documents", "required", "my", "can"
    );

    private static final Logger log = LoggerFactory.getLogger(ChatbotService.class);

    private final FaqEntryRepository faqEntryRepository;
    private final ChatbotConversationRepository conversationRepository;
    private final JavaMailSender mailSender;
    private final String supportEmail;
    private final WhatsAppService whatsAppService;
    private final CosineSimilarity cosineSimilarity = new CosineSimilarity();
    private final JaroWinklerSimilarity jaroWinkler = new JaroWinklerSimilarity();

    public ChatbotService(
            FaqEntryRepository faqEntryRepository,
            ChatbotConversationRepository conversationRepository) {
        this(faqEntryRepository, conversationRepository, null, "contact@locavite.ma", null);
    }

    @Autowired
    public ChatbotService(
            FaqEntryRepository faqEntryRepository,
            ChatbotConversationRepository conversationRepository,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${chatbot.support-email:contact@locavite.ma}") String supportEmail,
            @Autowired(required = false) WhatsAppService whatsAppService) {
        this.faqEntryRepository = faqEntryRepository;
        this.conversationRepository = conversationRepository;
        this.mailSender = mailSender;
        this.supportEmail = supportEmail;
        this.whatsAppService = whatsAppService;
    }

    public ChatbotMessageResponse escalateToHuman(
            String visitorEmail,
            String rawMessage,
            String requestedSessionId,
            String preferredLang) {
        return escalateToHuman(visitorEmail, rawMessage, requestedSessionId, preferredLang, null, false);
    }

    public ChatbotMessageResponse escalateToHuman(
            String visitorEmail,
            String rawMessage,
            String requestedSessionId,
            String preferredLang,
            String visitorPhone,
            Boolean whatsappOptIn) {
        String sessionId = (requestedSessionId != null && !requestedSessionId.isBlank())
                ? requestedSessionId.trim()
                : UUID.randomUUID().toString();
        String message = (rawMessage != null && !rawMessage.isBlank())
                ? rawMessage.trim()
                : "Demande d'assistance humaine";
        String language = (preferredLang != null && !preferredLang.isBlank())
                ? normalizeLanguageCode(preferredLang)
                : detectLanguage(message, null);

        if (mailSender != null) {
            try {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setTo(supportEmail);
                mail.setReplyTo(visitorEmail);
                mail.setSubject("[LocaVite Chatbot] Demande d'assistance visiteur (" + sessionId + ")");
                mail.setText("Email visiteur : " + visitorEmail + "\nSession : " + sessionId + "\nMessage :\n" + message);
                mailSender.send(mail);
            } catch (Exception ex) {
                log.warn("Impossible d'envoyer l'email d'escalade chatbot pour session {} : {}", sessionId, ex.getMessage());
            }
        }

        String confirmation = switch (language) {
            case "ar" -> "تم إرسال طلبك عبر البريد الإلكتروني إلى وكالتنا. سيتواصل معك مستشارنا قريباً.";
            case "en" -> "Your request has been emailed to our agency. An advisor will reply shortly.";
            default -> "Votre demande a bien été transmise par email à notre agence. Un conseiller vous répondra rapidement.";
        };

        if (Boolean.TRUE.equals(whatsappOptIn)) {
            if (visitorPhone == null || visitorPhone.isBlank()) {
                throw new IllegalArgumentException("Un numéro de téléphone est requis pour la réponse WhatsApp");
            }
            if (whatsAppService == null) {
                throw new IllegalStateException("Le service WhatsApp n'est pas configuré");
            }
            whatsAppService.sendWhatsApp(
                    null, null, visitorPhone, confirmation, NotificationType.CHATBOT_ESCALATION,
                    ContractLanguage.from(language));
        }

        ChatbotConversation conversation = new ChatbotConversation();
        conversation.setSessionId(sessionId);
        conversation.setUserMessage("[ESCALATION " + visitorEmail + "] " + message);
        conversation.setBotReply(confirmation);
        conversation.setIntent(INTENT_ESCALATION);
        conversation.setConfidence(1.0);
        conversation.setLangue(language);
        conversation.setEscalated(true);
        conversationRepository.save(conversation);

        return new ChatbotMessageResponse(
                sessionId,
                confirmation,
                List.of(),
                INTENT_ESCALATION,
                1.0,
                language,
                true
        );
    }

    public ChatbotMessageResponse answer(String message) {
        return answer(message, null, null);
    }

    public ChatbotMessageResponse answer(String rawMessage, String requestedSessionId, String preferredLang) {
        String message = rawMessage != null ? rawMessage.trim() : "";
        if (message.isBlank()) {
            throw new IllegalArgumentException("Le message ne peut pas être vide");
        }

        String sessionId = (requestedSessionId != null && !requestedSessionId.isBlank())
                ? requestedSessionId.trim()
                : UUID.randomUUID().toString();
        String language = detectLanguage(message, preferredLang);

        List<FaqEntry> entries = faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc(language);
        if (entries.isEmpty()) {
            entries = faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc("fr");
        }

        MatchResult bestMatch = findBestMatch(message, entries);

        String reply;
        String intent;
        double confidence;
        boolean escalated;
        List<String> quickReplies;

        if (bestMatch.entry() != null && bestMatch.score() >= CONFIDENCE_THRESHOLD) {
            FaqEntry matched = bestMatch.entry();
            reply = matched.getReponse();
            intent = matched.getIntent();
            confidence = round2(Math.min(1.0, bestMatch.score()));
            escalated = false;
            quickReplies = buildQuickReplies(entries, matched.getId());
        } else {
            reply = escalationMessage(language);
            intent = INTENT_ESCALATION;
            confidence = round2(bestMatch.score());
            escalated = true;
            quickReplies = entries.stream()
                    .limit(QUICK_REPLIES_LIMIT)
                    .map(FaqEntry::getQuestion)
                    .toList();
        }

        ChatbotConversation conversation = new ChatbotConversation();
        conversation.setSessionId(sessionId);
        conversation.setUserMessage(message);
        conversation.setBotReply(reply);
        conversation.setIntent(intent);
        conversation.setConfidence(confidence);
        conversation.setLangue(language);
        conversation.setEscalated(escalated);
        conversationRepository.save(conversation);

        return new ChatbotMessageResponse(
                sessionId,
                reply,
                quickReplies,
                intent,
                confidence,
                language,
                escalated
        );
    }

    @Transactional(readOnly = true)
    public List<FaqEntryResponse> getFaqEntries(String language) {
        List<FaqEntry> entries = (language != null && !language.isBlank())
                ? faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc(normalizeLanguageCode(language))
                : faqEntryRepository.findByActifTrueOrderByLangueAscOrdreAsc();

        return entries.stream()
                .map(e -> new FaqEntryResponse(
                        e.getId(),
                        e.getIntent(),
                        e.getQuestion(),
                        e.getReponse(),
                        e.getCategorie(),
                        e.getLangue(),
                        e.getOrdre() != null ? e.getOrdre() : 0
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ChatbotStatsResponse getStatistics() {
        long resolved = conversationRepository.countByEscalatedFalse();
        long escalated = conversationRepository.countByEscalatedTrue();
        long total = resolved + escalated;
        double resolutionRate = total == 0 ? 0.0 : round2((resolved * 100.0) / total);

        List<ChatbotStatsResponse.FrequentQuestionItem> frequentQuestions = conversationRepository
                .aggregateFrequentIntents(PageRequest.of(0, 10))
                .stream()
                .map(row -> new ChatbotStatsResponse.FrequentQuestionItem(
                        String.valueOf(row[0]),
                        ((Number) row[1]).longValue()
                ))
                .toList();

        Map<String, Long> byLanguage = new LinkedHashMap<>();
        byLanguage.put("fr", 0L);
        byLanguage.put("ar", 0L);
        byLanguage.put("en", 0L);
        for (Object[] row : conversationRepository.aggregateByLanguage()) {
            if (row[0] != null) {
                byLanguage.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
            }
        }

        return new ChatbotStatsResponse(total, resolved, escalated, resolutionRate, frequentQuestions, byLanguage);
    }

    String detectLanguage(String message, String preferredLang) {
        if (ARABIC_PATTERN.matcher(message).find()) {
            return "ar";
        }
        if (FRENCH_ACCENTS.matcher(message).find()) {
            return "fr";
        }

        List<String> rawTokens = tokenizeRaw(normalizeText(message));
        int frScore = 0;
        int enScore = 0;
        for (String token : rawTokens) {
            if (FRENCH_HINTS.contains(token)) {
                frScore++;
            }
            if (ENGLISH_HINTS.contains(token)) {
                enScore++;
            }
        }

        if (enScore > frScore) {
            return "en";
        }
        if (frScore > enScore) {
            return "fr";
        }
        if (preferredLang != null && !preferredLang.isBlank()) {
            return normalizeLanguageCode(preferredLang);
        }
        return "fr";
    }

    private MatchResult findBestMatch(String message, List<FaqEntry> entries) {
        String normalizedQuery = normalizeText(message);
        List<String> queryTokens = extractContentTokens(normalizedQuery);
        Map<CharSequence, Integer> queryVector = toNgramVector(normalizedQuery, queryTokens);
        Map<String, Integer> docFrequency = computeDocumentFrequency(entries);

        FaqEntry bestEntry = null;
        double bestScore = 0.0;

        for (FaqEntry entry : entries) {
            double score = scoreEntry(normalizedQuery, queryTokens, queryVector, docFrequency, entries.size(), entry);
            if (score > bestScore) {
                bestScore = score;
                bestEntry = entry;
            }
        }
        return new MatchResult(bestEntry, bestScore);
    }

    private Map<String, Integer> computeDocumentFrequency(List<FaqEntry> entries) {
        Map<String, Integer> docFreq = new HashMap<>();
        for (FaqEntry entry : entries) {
            String combined = normalizeText(entry.getQuestion() + " " + entry.getMotsCles());
            Set<String> uniqueStems = new LinkedHashSet<>();
            for (String token : extractContentTokens(combined)) {
                uniqueStems.add(stripArabicDefiniteArticle(token));
            }
            for (String stem : uniqueStems) {
                docFreq.merge(stem, 1, Integer::sum);
            }
        }
        return docFreq;
    }

    private double scoreEntry(
            String normalizedQuery,
            List<String> queryTokens,
            Map<CharSequence, Integer> queryVector,
            Map<String, Integer> docFrequency,
            int totalEntries,
            FaqEntry entry) {
        String entryCombined = normalizeText(entry.getQuestion() + " " + entry.getMotsCles());
        List<String> entryTokens = extractContentTokens(entryCombined);
        if (queryTokens.isEmpty() || entryTokens.isEmpty()) {
            return 0.0;
        }

        Set<String> keywordTokens = new LinkedHashSet<>(extractContentTokens(normalizeText(entry.getMotsCles())));
        Set<String> allEntryTokens = new LinkedHashSet<>(entryTokens);

        double weightedTokenSum = 0.0;
        double totalIdfWeight = 0.0;
        int matchedTokenCount = 0;
        for (String qToken : queryTokens) {
            double bestTokSim = 0.0;
            for (String eToken : allEntryTokens) {
                double sim = tokenSimilarity(qToken, eToken);
                if (sim > bestTokSim) {
                    bestTokSim = sim;
                }
            }
            if (keywordTokens.contains(qToken)) {
                bestTokSim = Math.min(1.0, bestTokSim + 0.1);
            }
            if (bestTokSim >= 0.85) {
                matchedTokenCount++;
            }
            int df = docFrequency.getOrDefault(stripArabicDefiniteArticle(qToken), 0);
            double idf = 1.0 + Math.log((totalEntries + 1.0) / (df + 1.0));
            totalIdfWeight += idf;
            weightedTokenSum += idf * (bestTokSim >= 0.80 ? bestTokSim : 0.0);
        }

        if (matchedTokenCount == 0 || totalIdfWeight == 0.0) {
            return 0.0;
        }

        double tokenCoverage = weightedTokenSum / totalIdfWeight;

        Map<CharSequence, Integer> entryVector = toNgramVector(entryCombined, entryTokens);
        double cosine = 0.0;
        if (!queryVector.isEmpty() && !entryVector.isEmpty()) {
            Double computed = cosineSimilarity.cosineSimilarity(queryVector, entryVector);
            cosine = computed != null ? computed : 0.0;
        }

        double exactQuestionBonus = normalizeText(entry.getQuestion()).equals(normalizedQuery) ? 0.15 : 0.0;
        return Math.min(1.0, (0.75 * tokenCoverage) + (0.25 * cosine) + exactQuestionBonus);
    }

    private double tokenSimilarity(String queryToken, String entryToken) {
        if (queryToken.equals(entryToken)) {
            return 1.0;
        }
        String qStem = stripArabicDefiniteArticle(queryToken);
        String eStem = stripArabicDefiniteArticle(entryToken);
        if (qStem.equals(eStem)) {
            return 0.96;
        }
        if (qStem.length() >= 4 && eStem.length() >= 4
                && (eStem.startsWith(qStem) || qStem.startsWith(eStem))) {
            return 0.9;
        }
        Double jw = jaroWinkler.apply(qStem, eStem);
        return jw != null ? jw : 0.0;
    }

    private String stripArabicDefiniteArticle(String token) {
        if (token.length() >= 4 && token.startsWith("ال") && ARABIC_PATTERN.matcher(token).find()) {
            return token.substring(2);
        }
        return token;
    }

    private String normalizeText(String text) {
        if (text == null) {
            return "";
        }
        String cleaned = ARABIC_DIACRITICS.matcher(text).replaceAll("");
        cleaned = cleaned
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ة', 'ه')
                .replace('ى', 'ي');
        cleaned = Normalizer.normalize(cleaned, Normalizer.Form.NFD);
        cleaned = COMBINING_MARKS.matcher(cleaned).replaceAll("");
        cleaned = cleaned.toLowerCase(Locale.ROOT);
        cleaned = NON_ALNUM.matcher(cleaned).replaceAll(" ");
        return MULTI_SPACE.matcher(cleaned).replaceAll(" ").trim();
    }

    private List<String> tokenizeRaw(String normalized) {
        if (normalized.isBlank()) {
            return List.of();
        }
        return Arrays.stream(normalized.split(" "))
                .filter(t -> !t.isBlank())
                .toList();
    }

    private List<String> extractContentTokens(String normalized) {
        return tokenizeRaw(normalized).stream()
                .filter(t -> t.length() > 1 && !STOPWORDS.contains(t))
                .collect(Collectors.toList());
    }

    private Map<CharSequence, Integer> toNgramVector(String normalizedText, List<String> tokens) {
        Map<CharSequence, Integer> vector = new HashMap<>();
        for (String token : tokens) {
            String stem = stripArabicDefiniteArticle(token);
            vector.merge("w:" + stem, 5, Integer::sum);
            if (stem.length() >= 3) {
                for (int i = 0; i <= stem.length() - 3; i++) {
                    vector.merge("g:" + stem.substring(i, i + 3), 1, Integer::sum);
                }
            }
        }
        if (vector.isEmpty() && !normalizedText.isBlank()) {
            vector.put(normalizedText, 1);
        }
        return vector;
    }

    private List<String> buildQuickReplies(List<FaqEntry> entries, Long matchedId) {
        return entries.stream()
                .filter(e -> !e.getId().equals(matchedId))
                .limit(QUICK_REPLIES_LIMIT)
                .map(FaqEntry::getQuestion)
                .toList();
    }

    private String escalationMessage(String language) {
        return switch (language) {
            case "ar" -> "سأقوم بتحويل سؤالك إلى مستشار، وسيتواصل معك أحد أعضاء فريقنا في أقرب وقت.";
            case "en" -> "I am forwarding your question to an advisor. A team member will respond shortly.";
            default -> "Je transmets votre question à un conseiller. Un membre de notre équipe vous répondra rapidement.";
        };
    }

    private String normalizeLanguageCode(String lang) {
        String lower = lang.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("ar")) {
            return "ar";
        }
        if (lower.startsWith("en")) {
            return "en";
        }
        return "fr";
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private record MatchResult(FaqEntry entry, double score) {
    }
}
