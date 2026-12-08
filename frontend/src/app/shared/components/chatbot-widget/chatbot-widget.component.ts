import { animate, style, transition, trigger } from '@angular/animations';
import { CommonModule } from '@angular/common';
import {
  Component,
  ElementRef,
  OnInit,
  ViewChild,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { LanguageService, SupportedLang } from '../../../core/i18n/language.service';
import { PushNotificationService } from '../../../core/services/push-notification.service';
import { getDefaultQuickReplies, setupChatbotFallbackTranslations } from './chatbot.constants';
import { ChatMessage } from './models/chatbot.model';
import { ChatbotService } from './services/chatbot.service';

@Component({
  selector: 'app-chatbot-widget',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatBadgeModule,
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    TranslateModule,
  ],
  templateUrl: './chatbot-widget.component.html',
  styleUrl: './chatbot-widget.component.scss',
  animations: [
    trigger('panelSlide', [
      transition(':enter', [
        style({ opacity: 0, transform: 'translateY(16px) scale(0.96)' }),
        animate('200ms ease-out', style({ opacity: 1, transform: 'translateY(0) scale(1)' })),
      ]),
      transition(':leave', [
        animate('150ms ease-in', style({ opacity: 0, transform: 'translateY(12px) scale(0.96)' })),
      ]),
    ]),
  ],
})
export class ChatbotWidgetComponent implements OnInit {
  private readonly chatbotService = inject(ChatbotService);
  private readonly languageService = inject(LanguageService);
  private readonly pushService = inject(PushNotificationService, { optional: true });
  private readonly translate = inject(TranslateService, { optional: true });
  private readonly fb = inject(FormBuilder);
  private welcomeLang: SupportedLang | null = null;

  @ViewChild('messagesViewport') private messagesViewport?: ElementRef<HTMLElement>;

  readonly isOpen = signal(false);
  readonly isMinimized = signal(false);
  readonly isTyping = signal(false);
  readonly showHumanForm = signal(false);
  readonly sendingHuman = signal(false);
  readonly unreadCount = signal(0);
  readonly messages = signal<ChatMessage[]>([]);

  readonly currentLang = computed<SupportedLang>(() => this.languageService.currentLang());
  readonly direction = computed(() => this.languageService.direction());

  readonly latestBotMessageId = computed(() => {
    const list = this.messages();
    for (let i = list.length - 1; i >= 0; i--) {
      if (list[i].sender === 'bot') {
        return list[i].id;
      }
    }
    return null;
  });

  readonly chatForm = this.fb.group({
    message: ['', [Validators.required, Validators.maxLength(1000)]],
  });

  readonly humanForm = this.fb.group({
    visitorEmail: ['', [Validators.required, Validators.email]],
    visitorPhone: ['', [Validators.pattern(/^(\+212|0)[5-7]\d{8}$/)]],
    whatsappOptIn: [false],
    message: ['', [Validators.maxLength(1000)]],
  });

  constructor() {
    setupChatbotFallbackTranslations(this.translate);

    effect(
      () => {
        const trigger = this.pushService?.chatbotOpenRequested() ?? 0;
        if (trigger > 0) {
          this.isOpen.set(true);
          this.isMinimized.set(false);
          this.unreadCount.set(0);
        }
      },
      { allowSignalWrites: true },
    );

    effect(
      () => {
        const lang = this.currentLang();
        if (this.welcomeLang === lang) {
          return;
        }
        const current = untracked(() => this.messages());
        if (current.length === 1 && current[0].id === 'welcome') {
          this.welcomeLang = lang;
          this.messages.set([this.buildWelcomeMessage(lang)]);
        }
      },
      { allowSignalWrites: true },
    );
  }

  ngOnInit(): void {
    const history = this.chatbotService.getHistory();
    if (history.length > 0) {
      this.messages.set(history);
    } else {
      const lang = this.currentLang();
      this.welcomeLang = lang;
      this.messages.set([this.buildWelcomeMessage(lang)]);
    }
  }

  toggleWidget(): void {
    if (this.isOpen()) {
      this.closeWidget();
    } else {
      this.openWidget();
    }
  }

  openWidget(): void {
    this.isOpen.set(true);
    this.isMinimized.set(false);
    this.unreadCount.set(0);
    this.scrollToBottom();
  }

  minimizeWidget(): void {
    this.isOpen.set(false);
    this.isMinimized.set(true);
  }

  closeWidget(): void {
    this.isOpen.set(false);
    this.isMinimized.set(false);
    this.showHumanForm.set(false);
  }

  sendMessage(rawText?: string): void {
    const text = (rawText ?? this.chatForm.value.message ?? '').trim();
    if (!text || this.isTyping()) {
      return;
    }

    if (!rawText) {
      this.chatForm.reset({ message: '' });
    }

    const userMsg: ChatMessage = {
      id: this.chatbotService.createMessageId(),
      sender: 'user',
      text,
      timestamp: new Date().toISOString(),
    };

    const nextMessages = [...this.messages(), userMsg];
    this.messages.set(nextMessages);
    this.chatbotService.saveHistory(nextMessages);
    this.isTyping.set(true);
    this.scrollToBottom();

    const lang = this.currentLang();
    this.chatbotService.send(text, lang).subscribe({
      next: (res) => {
        const botMsg: ChatMessage = {
          id: this.chatbotService.createMessageId(),
          sender: 'bot',
          text: res.reply,
          timestamp: new Date().toISOString(),
          intent: res.intent,
          confidence: res.confidence,
          escalated: res.escalated,
          quickReplies: res.quickReplies ?? [],
        };
        this.appendBotMessage(botMsg);
        this.isTyping.set(false);
      },
      error: () => {
        const fallbackMsg: ChatMessage = {
          id: this.chatbotService.createMessageId(),
          sender: 'bot',
          text: this.t(
            'CHATBOT.ERROR_REPLY',
            'Désolé, une erreur est survenue. Vous pouvez réessayer ou parler à un conseiller humain.',
          ),
          timestamp: new Date().toISOString(),
          escalated: true,
          quickReplies: getDefaultQuickReplies(lang),
        };
        this.appendBotMessage(fallbackMsg);
        this.isTyping.set(false);
      },
    });
  }

  selectQuickReply(replyText: string): void {
    this.sendMessage(replyText);
  }

  toggleHumanForm(): void {
    const next = !this.showHumanForm();
    this.showHumanForm.set(next);
    if (next && !this.humanForm.value.message) {
      const lastUser = [...this.messages()].reverse().find((m) => m.sender === 'user');
      if (lastUser) {
        this.humanForm.patchValue({ message: lastUser.text });
      }
    }
    this.scrollToBottom();
  }

  submitHumanRequest(): void {
    if (this.humanForm.invalid || this.sendingHuman()) {
      this.humanForm.markAllAsTouched();
      return;
    }

    const visitorEmail = (this.humanForm.value.visitorEmail ?? '').trim();
    const visitorPhone = (this.humanForm.value.visitorPhone ?? '').trim();
    const whatsappOptIn = this.humanForm.value.whatsappOptIn ?? false;
    const message = (this.humanForm.value.message ?? '').trim();
    const lang = this.currentLang();
    if (whatsappOptIn && (!visitorPhone || this.humanForm.controls.visitorPhone.invalid)) {
      this.humanForm.controls.visitorPhone.markAsTouched();
      return;
    }

    this.sendingHuman.set(true);
    this.chatbotService.escalateToHuman(visitorEmail, message, lang, visitorPhone, whatsappOptIn).subscribe({
      next: (res) => {
        this.appendBotMessage({
          id: this.chatbotService.createMessageId(),
          sender: 'bot',
          text: res.reply,
          timestamp: new Date().toISOString(),
          intent: res.intent,
          escalated: true,
        });
        this.sendingHuman.set(false);
        this.showHumanForm.set(false);
        this.humanForm.reset({ visitorEmail: '', visitorPhone: '', whatsappOptIn: false, message: '' });
      },
      error: () => {
        this.appendBotMessage({
          id: this.chatbotService.createMessageId(),
          sender: 'bot',
          text: this.t(
            'CHATBOT.HUMAN_SENT_FALLBACK',
            'Votre demande a été enregistrée. Notre agence vous répondra très prochainement par email.',
          ),
          timestamp: new Date().toISOString(),
          escalated: true,
        });
        this.sendingHuman.set(false);
        this.showHumanForm.set(false);
      },
    });
  }

  private appendBotMessage(botMsg: ChatMessage): void {
    const updated = [...this.messages(), botMsg];
    this.messages.set(updated);
    this.chatbotService.saveHistory(updated);
    if (!this.isOpen()) {
      this.unreadCount.update((c) => c + 1);
    }
    this.scrollToBottom();
  }

  private buildWelcomeMessage(lang: SupportedLang): ChatMessage {
    return {
      id: 'welcome',
      sender: 'bot',
      text: this.t(
        'CHATBOT.WELCOME',
        'Bonjour ! Je suis l’assistant LocaVite. Comment puis-je vous aider aujourd’hui ?',
      ),
      timestamp: new Date().toISOString(),
      quickReplies: getDefaultQuickReplies(lang),
    };
  }

  private t(key: string, fallback: string): string {
    const value = this.translate?.instant(key);
    return value && value !== key ? value : fallback;
  }

  private scrollToBottom(): void {
    setTimeout(() => {
      const el = this.messagesViewport?.nativeElement;
      if (el) {
        el.scrollTop = el.scrollHeight;
      }
    }, 0);
  }
}
