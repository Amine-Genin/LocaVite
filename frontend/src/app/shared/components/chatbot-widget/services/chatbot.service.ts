import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';

import {
  ChatMessage,
  ChatbotApiResponse,
  ChatbotEscalatePayload,
  ChatbotMessagePayload,
} from '../models/chatbot.model';

const CHATBOT_API_URL = '/api/chatbot';
export const CHATBOT_SESSION_KEY = 'locavite_chatbot_session_id';
const CHATBOT_HISTORY_PREFIX = 'locavite_chatbot_history_';

@Injectable({ providedIn: 'root' })
export class ChatbotService {
  private readonly http = inject(HttpClient);

  getSessionId(): string {
    try {
      const existing = localStorage.getItem(CHATBOT_SESSION_KEY);
      if (existing && existing.trim().length > 0) {
        return existing;
      }
      const generated = this.generateUuid();
      localStorage.setItem(CHATBOT_SESSION_KEY, generated);
      return generated;
    } catch {
      return this.generateUuid();
    }
  }

  getHistory(sessionId = this.getSessionId()): ChatMessage[] {
    try {
      const raw = localStorage.getItem(`${CHATBOT_HISTORY_PREFIX}${sessionId}`);
      if (!raw) {
        return [];
      }
      const parsed = JSON.parse(raw) as unknown;
      return Array.isArray(parsed) ? (parsed as ChatMessage[]) : [];
    } catch {
      return [];
    }
  }

  saveHistory(messages: ChatMessage[], sessionId = this.getSessionId()): void {
    try {
      localStorage.setItem(`${CHATBOT_HISTORY_PREFIX}${sessionId}`, JSON.stringify(messages));
    } catch {
      // Ignore storage quota errors in restricted browser contexts
    }
  }

  appendMessage(message: ChatMessage, sessionId = this.getSessionId()): ChatMessage[] {
    const updated = [...this.getHistory(sessionId), message];
    this.saveHistory(updated, sessionId);
    return updated;
  }

  clearHistory(sessionId = this.getSessionId()): void {
    try {
      localStorage.removeItem(`${CHATBOT_HISTORY_PREFIX}${sessionId}`);
    } catch {
      // Ignore storage errors
    }
  }

  send(message: string, language?: string): Observable<ChatbotApiResponse> {
    const sessionId = this.getSessionId();
    const payload: ChatbotMessagePayload = {
      message: message.trim(),
      sessionId,
      ...(language ? { language } : {}),
    };

    return this.http.post<ChatbotApiResponse>(`${CHATBOT_API_URL}/message`, payload).pipe(
      tap((res) => {
        if (res.sessionId && res.sessionId !== sessionId) {
          try {
            localStorage.setItem(CHATBOT_SESSION_KEY, res.sessionId);
          } catch {
            // Ignore storage errors
          }
        }
      }),
    );
  }

  escalateToHuman(
    visitorEmail: string,
    message: string,
    language?: string,
    visitorPhone?: string,
    whatsappOptIn = false,
  ): Observable<ChatbotApiResponse> {
    const phone = visitorPhone?.trim();
    const payload: ChatbotEscalatePayload = {
      visitorEmail: visitorEmail.trim(),
      message: message.trim(),
      sessionId: this.getSessionId(),
      ...(language ? { language } : {}),
      ...(phone ? { visitorPhone: phone } : {}),
      ...(phone || whatsappOptIn ? { whatsappOptIn } : {}),
    };
    return this.http.post<ChatbotApiResponse>(`${CHATBOT_API_URL}/escalate`, payload);
  }

  createMessageId(): string {
    return this.generateUuid();
  }

  private generateUuid(): string {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return crypto.randomUUID();
    }
    return `lv-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
  }
}
