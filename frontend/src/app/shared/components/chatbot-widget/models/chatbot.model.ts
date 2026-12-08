export type ChatSender = 'user' | 'bot';

export interface ChatMessage {
  id: string;
  sender: ChatSender;
  text: string;
  timestamp: string;
  intent?: string;
  confidence?: number;
  escalated?: boolean;
  quickReplies?: string[];
}

export interface ChatbotMessagePayload {
  message: string;
  sessionId: string;
  language?: string;
}

export interface ChatbotApiResponse {
  sessionId: string;
  reply: string;
  quickReplies?: string[];
  intent: string;
  confidence: number;
  language?: string;
  escalated: boolean;
}

export interface ChatbotEscalatePayload {
  visitorEmail: string;
  message: string;
  sessionId: string;
  language?: string;
  visitorPhone?: string;
  whatsappOptIn?: boolean;
}
