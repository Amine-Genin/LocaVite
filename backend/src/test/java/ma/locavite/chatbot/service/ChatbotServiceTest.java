package ma.locavite.chatbot.service;

import ma.locavite.chatbot.domain.ChatbotConversation;
import ma.locavite.chatbot.domain.FaqEntry;
import ma.locavite.chatbot.dto.ChatbotMessageResponse;
import ma.locavite.chatbot.dto.ChatbotStatsResponse;
import ma.locavite.chatbot.repository.ChatbotConversationRepository;
import ma.locavite.chatbot.repository.FaqEntryRepository;
import ma.locavite.notification.domain.NotificationType;
import ma.locavite.notification.service.WhatsAppService;
import ma.locavite.reservation.domain.ContractLanguage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatbotServiceTest {

    @Mock
    private FaqEntryRepository faqEntryRepository;

    @Mock
    private ChatbotConversationRepository conversationRepository;

    @Mock
    private WhatsAppService whatsAppService;

    @InjectMocks
    private ChatbotService chatbotService;

    private List<FaqEntry> frenchFaqs;
    private List<FaqEntry> arabicFaqs;

    @BeforeEach
    void setUp() {
        frenchFaqs = List.of(
                faq(1L, "BOOKING_HOW_TO",
                        "Comment réserver un véhicule ?",
                        "Parcourez le catalogue, sélectionnez vos dates et cliquez sur Réserver.",
                        "reserver,reservation,louer,vehicule,voiture,comment",
                        "RESERVATION", "fr", 1),
                faq(2L, "REQUIRED_DOCUMENTS",
                        "Quels documents sont nécessaires ?",
                        "CIN ou passeport et permis de conduire valide.",
                        "documents,cin,passeport,permis,identite",
                        "DOCUMENTS", "fr", 2),
                faq(3L, "PAYMENT_METHODS",
                        "Quels sont les modes de paiement ?",
                        "Carte bancaire CMI, virement et espèces selon véhicule.",
                        "paiement,payer,carte,cmi,especes,virement",
                        "PAIEMENT", "fr", 3)
        );

        arabicFaqs = List.of(
                faq(11L, "BOOKING_HOW_TO",
                        "كيف أحجز سيارة؟",
                        "لحجز سيارة، تصفح الكتالوج واختر التواريخ ثم اضغط على احجز الآن.",
                        "حجز,احجز,استئجار,سيارة,كيف",
                        "RESERVATION", "ar", 1),
                faq(12L, "REQUIRED_DOCUMENTS",
                        "ما هي الوثائق المطلوبة؟",
                        "بطاقة تعريف وطنية أو جواز سفر ورخصة سياقة صالحة.",
                        "وثائق,الوثائق,بطاقة,هوية,رخصة,سياقة",
                        "DOCUMENTS", "ar", 2)
        );
    }

    @Test
    @DisplayName("Répond correctement à la question 'comment réserver' en conservant sessionId")
    void shouldAnswerFrenchBookingQuestion() {
        when(faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc("fr")).thenReturn(frenchFaqs);
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ChatbotMessageResponse response = chatbotService.answer("comment réserver", "sess-visit-1", null);

        assertThat(response.sessionId()).isEqualTo("sess-visit-1");
        assertThat(response.intent()).isEqualTo("BOOKING_HOW_TO");
        assertThat(response.escalated()).isFalse();
        assertThat(response.language()).isEqualTo("fr");
        assertThat(response.confidence()).isGreaterThanOrEqualTo(0.35);
        assertThat(response.reply()).contains("catalogue");
        assertThat(response.quickReplies()).isNotEmpty();

        ArgumentCaptor<ChatbotConversation> captor = ArgumentCaptor.forClass(ChatbotConversation.class);
        verify(conversationRepository).save(captor.capture());
        assertThat(captor.getValue().getSessionId()).isEqualTo("sess-visit-1");
        assertThat(captor.getValue().getIntent()).isEqualTo("BOOKING_HOW_TO");
        assertThat(captor.getValue().getEscalated()).isFalse();
    }

    @Test
    @DisplayName("Escalade vers un conseiller humain quand la question est inconnue")
    void shouldEscalateUnknownQuestion() {
        when(faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc("fr")).thenReturn(frenchFaqs);
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ChatbotMessageResponse response = chatbotService.answer("Quelle est la météo sur Mars aujourd'hui ?", "sess-unknown", null);

        assertThat(response.sessionId()).isEqualTo("sess-unknown");
        assertThat(response.intent()).isEqualTo(ChatbotService.INTENT_ESCALATION);
        assertThat(response.escalated()).isTrue();
        assertThat(response.confidence()).isLessThan(0.35);
        assertThat(response.reply()).contains("Je transmets votre question à un conseiller");

        verify(conversationRepository).save(any(ChatbotConversation.class));
    }

    @Test
    @DisplayName("Détecte une question en arabe et répond en arabe")
    void shouldAnswerArabicQuestionInArabic() {
        when(faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc("ar")).thenReturn(arabicFaqs);
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ChatbotMessageResponse response = chatbotService.answer("كيف أحجز سيارة؟", "sess-ar-1", null);

        assertThat(response.sessionId()).isEqualTo("sess-ar-1");
        assertThat(response.language()).isEqualTo("ar");
        assertThat(response.intent()).isEqualTo("BOOKING_HOW_TO");
        assertThat(response.escalated()).isFalse();
        assertThat(response.reply()).contains("تصفح الكتالوج");
    }

    @Test
    @DisplayName("Envoie la réponse WhatsApp après le consentement explicite")
    void shouldSendEscalationReplyOnWhatsAppOnlyWithConsent() {
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        chatbotService.escalateToHuman(
                "client@example.com", "Question", "sess-wa", "en", "+212612345678", true);

        verify(whatsAppService).sendWhatsApp(
                null, null, "+212612345678",
                "Your request has been emailed to our agency. An advisor will reply shortly.",
                NotificationType.CHATBOT_ESCALATION,
                ContractLanguage.EN);
    }

    @Test
    @DisplayName("N'envoie aucun WhatsApp sans consentement")
    void shouldNotSendEscalationReplyWithoutConsent() {
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        chatbotService.escalateToHuman(
                "client@example.com", "Question", "sess-no-consent", "fr", "+212612345678", false);

        verifyNoInteractions(whatsAppService);
    }

    @Test
    @DisplayName("Génère un sessionId automatiquement s'il n'est pas fourni et rejette un message vide")
    void shouldGenerateSessionIdWhenMissingAndRejectBlankMessage() {
        when(faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc("fr")).thenReturn(frenchFaqs);
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ChatbotMessageResponse response = chatbotService.answer("comment réserver");
        assertThat(response.sessionId()).isNotBlank();

        assertThatThrownBy(() -> chatbotService.answer("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Calcule les statistiques de résolution et questions fréquentes")
    void shouldComputeStatistics() {
        when(conversationRepository.countByEscalatedFalse()).thenReturn(8L);
        when(conversationRepository.countByEscalatedTrue()).thenReturn(2L);
        when(conversationRepository.aggregateFrequentIntents(any())).thenReturn(
                List.<Object[]>of(new Object[]{"BOOKING_HOW_TO", 5L}, new Object[]{"PAYMENT_METHODS", 3L})
        );
        when(conversationRepository.aggregateByLanguage()).thenReturn(
                List.<Object[]>of(new Object[]{"fr", 7L}, new Object[]{"ar", 3L})
        );

        ChatbotStatsResponse stats = chatbotService.getStatistics();

        assertThat(stats.totalConversations()).isEqualTo(10L);
        assertThat(stats.resolvedCount()).isEqualTo(8L);
        assertThat(stats.escalatedCount()).isEqualTo(2L);
        assertThat(stats.resolutionRate()).isEqualTo(80.0);
        assertThat(stats.frequentQuestions()).hasSize(2);
        assertThat(stats.byLanguage().get("fr")).isEqualTo(7L);
        assertThat(stats.byLanguage().get("ar")).isEqualTo(3L);
    }

    @Test
    @DisplayName("Privilégie les mots-clés discriminants grâce à la pondération IDF et liste les FAQ")
    void shouldPreferDiscriminatingIntentAndListFaq() {
        List<FaqEntry> enFaqs = List.of(
                faq(20L, "BOOKING_HOW_TO",
                        "How can I reserve a car?",
                        "Browse the catalog and book online.",
                        "book,reserve,reservation,car",
                        "RESERVATION", "en", 1),
                faq(21L, "CANCELLATION_POLICY",
                        "How do I cancel my reservation?",
                        "Go to My Reservations and click Cancel.",
                        "cancel,cancellation,reservation,booking",
                        "RESERVATION", "en", 4),
                faq(22L, "EXTENSION_POLICY",
                        "How can I extend my booking?",
                        "Open your booking and click Extend.",
                        "extend,extension,prolong,duration,days,booking",
                        "RESERVATION", "en", 6)
        );
        when(faqEntryRepository.findByLangueIgnoreCaseAndActifTrueOrderByOrdreAsc("en")).thenReturn(enFaqs);
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ChatbotMessageResponse response = chatbotService.answer("how can I extend my reservation?", "sess-en", null);
        assertThat(response.intent()).isEqualTo("EXTENSION_POLICY");
        assertThat(response.language()).isEqualTo("en");

        assertThat(chatbotService.getFaqEntries("en")).hasSize(3);
    }

    private FaqEntry faq(
            Long id,
            String intent,
            String question,
            String reponse,
            String motsCles,
            String categorie,
            String langue,
            int ordre) {
        FaqEntry entry = new FaqEntry();
        entry.setId(id);
        entry.setIntent(intent);
        entry.setQuestion(question);
        entry.setReponse(reponse);
        entry.setMotsCles(motsCles);
        entry.setCategorie(categorie);
        entry.setLangue(langue);
        entry.setOrdre(ordre);
        entry.setActif(true);
        return entry;
    }
}
