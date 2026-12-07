import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';

import { LanguageService, SupportedLang } from '../../../core/i18n/language.service';
import { ChatbotWidgetComponent } from './chatbot-widget.component';
import { ChatbotApiResponse, ChatMessage } from './models/chatbot.model';
import { ChatbotService } from './services/chatbot.service';

describe('ChatbotWidgetComponent', () => {
  let component: ChatbotWidgetComponent;
  let fixture: ComponentFixture<ChatbotWidgetComponent>;
  let chatbotServiceMock: jasmine.SpyObj<ChatbotService>;
  let currentLangSignal: ReturnType<typeof signal<SupportedLang>>;

  beforeEach(async () => {
    currentLangSignal = signal<SupportedLang>('fr');
    chatbotServiceMock = jasmine.createSpyObj('ChatbotService', [
      'getHistory',
      'saveHistory',
      'send',
      'escalateToHuman',
      'createMessageId',
    ]);
    chatbotServiceMock.getHistory.and.returnValue([]);
    chatbotServiceMock.createMessageId.and.callFake(() => `id-${Math.random()}`);
    chatbotServiceMock.send.and.returnValue(
      of({
        sessionId: 'sess-1',
        reply: 'Pour réserver, sélectionnez un véhicule et vos dates.',
        quickReplies: ['Quels documents sont nécessaires ?'],
        intent: 'BOOKING_HOW_TO',
        confidence: 0.9,
        language: 'fr',
        escalated: false,
      }),
    );
    chatbotServiceMock.escalateToHuman.and.returnValue(
      of({
        sessionId: 'sess-1',
        reply: 'Votre demande a bien été transmise par email à notre agence.',
        quickReplies: [],
        intent: 'ESCALATION',
        confidence: 1,
        language: 'fr',
        escalated: true,
      }),
    );

    await TestBed.configureTestingModule({
      imports: [ChatbotWidgetComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        { provide: ChatbotService, useValue: chatbotServiceMock },
        {
          provide: LanguageService,
          useValue: {
            currentLang: currentLangSignal,
            direction: () => (currentLangSignal() === 'ar' ? 'rtl' : 'ltr'),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ChatbotWidgetComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should open, minimize and close the chat widget', async () => {
    const root = fixture.nativeElement as HTMLElement;
    const toggleBtn = root.querySelector('[data-cy="chatbot-toggle-btn"]') as HTMLButtonElement;
    expect(toggleBtn).toBeTruthy();
    expect(root.querySelector('[data-cy="chatbot-panel"]')).toBeNull();

    toggleBtn.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(component.isOpen()).toBeTrue();
    expect(root.querySelector('[data-cy="chatbot-panel"]')).toBeTruthy();

    const minimizeBtn = root.querySelector('[data-cy="chatbot-minimize-btn"]') as HTMLButtonElement;
    minimizeBtn.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(component.isOpen()).toBeFalse();
    expect(component.isMinimized()).toBeTrue();

    component.openWidget();
    fixture.detectChanges();
    await fixture.whenStable();
    const closeBtn = root.querySelector('[data-cy="chatbot-close-btn"]') as HTMLButtonElement;
    closeBtn.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(component.isOpen()).toBeFalse();
    expect(component.isMinimized()).toBeFalse();
  });

  it('should send a message, show typing indicator, and render bot response', () => {
    const delayed$ = new Subject<ChatbotApiResponse>();
    chatbotServiceMock.send.and.returnValue(delayed$.asObservable());

    component.openWidget();
    fixture.detectChanges();

    component.chatForm.setValue({ message: 'Comment réserver ?' });
    component.sendMessage();
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    expect(component.isTyping()).toBeTrue();
    expect(root.querySelector('[data-cy="chatbot-typing"]')).toBeTruthy();
    expect(root.querySelectorAll('[data-cy="chatbot-user-msg"]').length).toBe(1);

    delayed$.next({
      sessionId: 'sess-1',
      reply: 'Pour réserver, choisissez vos dates.',
      quickReplies: ['Modes de paiement ?'],
      intent: 'BOOKING_HOW_TO',
      confidence: 0.91,
      escalated: false,
    });
    delayed$.complete();
    fixture.detectChanges();

    expect(component.isTyping()).toBeFalse();
    expect(chatbotServiceMock.saveHistory).toHaveBeenCalled();
    expect(root.textContent).toContain('Pour réserver, choisissez vos dates.');
  });

  it('should send quick reply when clicked', () => {
    component.openWidget();
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    const quickReplyButtons = root.querySelectorAll('[data-cy="chatbot-quick-reply"]');
    expect(quickReplyButtons.length).toBeGreaterThan(0);

    (quickReplyButtons[0] as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(chatbotServiceMock.send).toHaveBeenCalledWith(
      'Comment réserver un véhicule ?',
      'fr',
    );
  });

  it('should submit human escalation request via email', () => {
    component.openWidget();
    component.toggleHumanForm();
    component.humanForm.setValue({
      visitorEmail: 'client@example.com',
      visitorPhone: '0612345678',
      whatsappOptIn: false,
      message: 'Question complexe',
    });

    component.submitHumanRequest();
    fixture.detectChanges();

    expect(chatbotServiceMock.escalateToHuman).toHaveBeenCalledWith(
      'client@example.com',
      'Question complexe',
      'fr',
      '0612345678',
      false,
    );
    expect(component.showHumanForm()).toBeFalse();
  });

  it('should restore saved conversation history from service on init', () => {
    const saved: ChatMessage[] = [
      { id: '1', sender: 'user', text: 'Ancien message', timestamp: '2026-12-06T10:00:00Z' },
    ];
    chatbotServiceMock.getHistory.and.returnValue(saved);

    const freshFixture = TestBed.createComponent(ChatbotWidgetComponent);
    freshFixture.detectChanges();

    expect(freshFixture.componentInstance.messages().length).toBe(1);
    expect(freshFixture.componentInstance.messages()[0].text).toBe('Ancien message');
  });
});
