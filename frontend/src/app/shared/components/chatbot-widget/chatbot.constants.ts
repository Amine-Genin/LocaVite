import { TranslateService } from '@ngx-translate/core';
import { SupportedLang } from '../../../core/i18n/language.service';

export const CHATBOT_FALLBACKS: Record<SupportedLang, { CHATBOT: Record<string, unknown> }> = {
  fr: {
    CHATBOT: {
      TITLE: 'Assistant LocaVite',
      SUBTITLE: 'Réponses instantanées 24/7',
      OPEN_LABEL: 'Ouvrir le chat Assistant LocaVite',
      MINIMIZE_LABEL: 'Minimiser le chat',
      CLOSE_LABEL: 'Fermer le chat',
      INPUT_LABEL: 'Votre question',
      INPUT_PLACEHOLDER: 'Posez votre question…',
      SEND_LABEL: 'Envoyer le message',
      TYPING: "En train d'écrire…",
      WELCOME:
        'Bonjour ! Je suis l’assistant LocaVite. Comment puis-je vous aider aujourd’hui ?',
      TALK_TO_HUMAN: 'Parler à un humain',
      HUMAN_TITLE: 'Contacter un conseiller par email',
      HUMAN_EMAIL_LABEL: 'Votre email',
      HUMAN_EMAIL_PLACEHOLDER: 'nom@exemple.com',
      HUMAN_PHONE_LABEL: 'Votre téléphone (facultatif)',
      HUMAN_PHONE_PLACEHOLDER: '+212612345678',
      HUMAN_PHONE_INVALID: 'Saisissez un numéro marocain valide.',
      HUMAN_WHATSAPP_OPT_IN: 'Recevoir la réponse du conseiller sur WhatsApp',
      HUMAN_MSG_LABEL: 'Précisez votre demande',
      HUMAN_SEND: 'Envoyer à l’agence',
      HUMAN_CANCEL: 'Annuler',
      HUMAN_SENT_FALLBACK:
        'Votre demande a été enregistrée. Notre agence vous répondra très prochainement par email.',
      ERROR_REPLY:
        'Désolé, une erreur est survenue. Vous pouvez réessayer ou parler à un conseiller humain.',
      DEFAULT_QUICK_REPLIES: [
        'Comment réserver un véhicule ?',
        'Quels documents sont nécessaires ?',
        'Quels sont les modes de paiement ?',
      ],
    },
  },
  en: {
    CHATBOT: {
      TITLE: 'LocaVite Assistant',
      SUBTITLE: 'Instant answers 24/7',
      OPEN_LABEL: 'Open LocaVite Assistant chat',
      MINIMIZE_LABEL: 'Minimize chat',
      CLOSE_LABEL: 'Close chat',
      INPUT_LABEL: 'Your question',
      INPUT_PLACEHOLDER: 'Ask your question…',
      SEND_LABEL: 'Send message',
      TYPING: 'Typing…',
      WELCOME: 'Hello! I am the LocaVite Assistant. How can I help you today?',
      TALK_TO_HUMAN: 'Talk to a human',
      HUMAN_TITLE: 'Email an agency advisor',
      HUMAN_EMAIL_LABEL: 'Your email',
      HUMAN_EMAIL_PLACEHOLDER: 'name@example.com',
      HUMAN_PHONE_LABEL: 'Your phone (optional)',
      HUMAN_PHONE_PLACEHOLDER: '+212612345678',
      HUMAN_PHONE_INVALID: 'Enter a valid Moroccan phone number.',
      HUMAN_WHATSAPP_OPT_IN: 'Receive the advisor reply on WhatsApp',
      HUMAN_MSG_LABEL: 'Describe your request',
      HUMAN_SEND: 'Send to agency',
      HUMAN_CANCEL: 'Cancel',
      HUMAN_SENT_FALLBACK:
        'Your request has been forwarded. Our agency team will reply to you via email shortly.',
      ERROR_REPLY:
        'Sorry, something went wrong. Please try again or reach out to a human advisor.',
      DEFAULT_QUICK_REPLIES: [
        'How can I book a vehicle?',
        'What documents are required?',
        'What payment methods are accepted?',
      ],
    },
  },
  ar: {
    CHATBOT: {
      TITLE: 'مساعد لوكافيت',
      SUBTITLE: 'إجابات فورية 24/7',
      OPEN_LABEL: 'فتح محادثة مساعد لوكافيت',
      MINIMIZE_LABEL: 'تصغير المحادثة',
      CLOSE_LABEL: 'إغلاق المحادثة',
      INPUT_LABEL: 'سؤالك',
      INPUT_PLACEHOLDER: 'اكتب سؤالك هنا…',
      SEND_LABEL: 'إرسال الرسالة',
      TYPING: 'جاري الكتابة…',
      WELCOME: 'مرحباً! أنا مساعد لوكافيت. كيف يمكنني مساعدتك اليوم؟',
      TALK_TO_HUMAN: 'التحدث إلى مستشار',
      HUMAN_TITLE: 'مراسلة الوكالة عبر البريد الإلكتروني',
      HUMAN_EMAIL_LABEL: 'بريدك الإلكتروني',
      HUMAN_EMAIL_PLACEHOLDER: 'name@example.com',
      HUMAN_PHONE_LABEL: 'رقم هاتفك (اختياري)',
      HUMAN_PHONE_PLACEHOLDER: '+212612345678',
      HUMAN_PHONE_INVALID: 'أدخل رقم هاتف مغربي صالح.',
      HUMAN_WHATSAPP_OPT_IN: 'تلقي رد المستشار عبر واتساب',
      HUMAN_MSG_LABEL: 'تفاصيل طلبك',
      HUMAN_SEND: 'إرسال إلى الوكالة',
      HUMAN_CANCEL: 'إلغاء',
      HUMAN_SENT_FALLBACK:
        'تم تسجيل طلبك بنجاح، وسيتواصل معك فريق الوكالة عبر البريد الإلكتروني قريباً.',
      ERROR_REPLY:
        'عذراً، حدث خطأ أثناء الإرسال. يمكنك المحاولة مجدداً أو التحدث إلى مستشار بشري.',
      DEFAULT_QUICK_REPLIES: [
        'كيف أحجز سيارة؟',
        'ما هي الوثائق المطلوبة؟',
        'ما هي وسائل الدفع المتاحة؟',
      ],
    },
  },
};

export function setupChatbotFallbackTranslations(translate: TranslateService | null): void {
  if (!translate) {
    return;
  }
  for (const [lang, dict] of Object.entries(CHATBOT_FALLBACKS)) {
    translate.setTranslation(lang, dict, true);
  }
}

export function getDefaultQuickReplies(lang: SupportedLang): string[] {
  const list = CHATBOT_FALLBACKS[lang]?.CHATBOT['DEFAULT_QUICK_REPLIES'];
  return Array.isArray(list) ? [...list] : [];
}
