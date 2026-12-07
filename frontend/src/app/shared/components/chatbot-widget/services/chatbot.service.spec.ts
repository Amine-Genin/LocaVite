import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { CHATBOT_SESSION_KEY, ChatbotService } from './chatbot.service';
import { ChatMessage } from '../models/chatbot.model';

describe('ChatbotService', () => {
  let service: ChatbotService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ChatbotService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  it('should generate and persist a sessionId UUID in localStorage', () => {
    const first = service.getSessionId();
    const second = service.getSessionId();

    expect(first).toBeTruthy();
    expect(second).toBe(first);
    expect(localStorage.getItem(CHATBOT_SESSION_KEY)).toBe(first);
  });

  it('should persist and restore message history per sessionId', () => {
    const sessionId = service.getSessionId();
    const msg: ChatMessage = {
      id: 'm1',
      sender: 'user',
      text: 'Comment réserver ?',
      timestamp: '2026-12-06T12:00:00.000Z',
    };

    service.saveHistory([msg], sessionId);
    const loaded = service.getHistory(sessionId);

    expect(loaded.length).toBe(1);
    expect(loaded[0].text).toBe('Comment réserver ?');
  });

  it('should send chatbot message with sessionId and language', () => {
    const sessionId = service.getSessionId();
    let replyText = '';

    service.send('Comment réserver ?', 'fr').subscribe((res) => {
      replyText = res.reply;
    });

    const req = httpMock.expectOne('/api/chatbot/message');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      message: 'Comment réserver ?',
      sessionId,
      language: 'fr',
    });

    req.flush({
      sessionId,
      reply: 'Parcourez le catalogue et cliquez sur Réserver.',
      quickReplies: ['Quels documents sont nécessaires ?'],
      intent: 'BOOKING_HOW_TO',
      confidence: 0.92,
      language: 'fr',
      escalated: false,
    });

    expect(replyText).toContain('catalogue');
  });

  it('should send human escalation email request', () => {
    const sessionId = service.getSessionId();
    let escalated = false;

    service.escalateToHuman('visitor@locavite.ma', 'Besoin aide', 'fr').subscribe((res) => {
      escalated = res.escalated;
    });

    const req = httpMock.expectOne('/api/chatbot/escalate');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      visitorEmail: 'visitor@locavite.ma',
      message: 'Besoin aide',
      sessionId,
      language: 'fr',
    });

    req.flush({
      sessionId,
      reply: 'Demande transmise par email.',
      quickReplies: [],
      intent: 'ESCALATION',
      confidence: 1,
      language: 'fr',
      escalated: true,
    });

    expect(escalated).toBeTrue();
  });

  it('should include WhatsApp phone and explicit opt-in for escalation', () => {
    const sessionId = service.getSessionId();

    service.escalateToHuman('visitor@locavite.ma', 'Besoin aide', 'fr', '0612345678', true).subscribe();

    const req = httpMock.expectOne('/api/chatbot/escalate');
    expect(req.request.body).toEqual({
      visitorEmail: 'visitor@locavite.ma',
      message: 'Besoin aide',
      sessionId,
      language: 'fr',
      visitorPhone: '0612345678',
      whatsappOptIn: true,
    });
    req.flush({
      sessionId,
      reply: 'Demande transmise.',
      quickReplies: [],
      intent: 'ESCALATION',
      confidence: 1,
      language: 'fr',
      escalated: true,
    });
  });
});
