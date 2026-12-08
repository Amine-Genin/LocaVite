package ma.locavite.chatbot.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.locavite.chatbot.dto.ChatbotEscalateRequest;
import ma.locavite.chatbot.dto.ChatbotMessageRequest;
import ma.locavite.chatbot.dto.ChatbotMessageResponse;
import ma.locavite.chatbot.dto.ChatbotStatsResponse;
import ma.locavite.chatbot.dto.FaqEntryResponse;
import ma.locavite.chatbot.event.ChatbotReplyEvent;
import ma.locavite.chatbot.service.ChatbotService;
import ma.locavite.vehicle.service.CurrentUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chatbot")
@Tag(name = "Chatbot FAQ", description = "Multilingual visitor FAQ chatbot and conversation analytics")
public class ChatbotController {

    private final ChatbotService chatbotService;
    private final CurrentUserService currentUserService;
    private final ApplicationEventPublisher eventPublisher;

    public ChatbotController(ChatbotService chatbotService) {
        this(chatbotService, null, null);
    }

    @Autowired
    public ChatbotController(
            ChatbotService chatbotService,
            @Autowired(required = false) CurrentUserService currentUserService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.chatbotService = chatbotService;
        this.currentUserService = currentUserService;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/message")
    @Operation(summary = "Ask a question to the multilingual FAQ chatbot")
    public ResponseEntity<ChatbotMessageResponse> sendMessage(@Valid @RequestBody ChatbotMessageRequest request) {
        ChatbotMessageResponse response = chatbotService.answer(
                request.message(),
                request.sessionId(),
                request.language()
        );
        publishChatbotReplyPush(response);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/escalate")
    @Operation(summary = "Forward visitor question to human agency advisors via email")
    public ResponseEntity<ChatbotMessageResponse> escalate(@Valid @RequestBody ChatbotEscalateRequest request) {
        ChatbotMessageResponse response = chatbotService.escalateToHuman(
                request.visitorEmail(),
                request.message(),
                request.sessionId(),
                request.language(),
                request.visitorPhone(),
                request.whatsappOptIn()
        );
        publishChatbotReplyPush(response);
        return ResponseEntity.ok(response);
    }

    private void publishChatbotReplyPush(ChatbotMessageResponse response) {
        if (currentUserService == null || eventPublisher == null || response == null) {
            return;
        }
        currentUserService.getCurrentUserId().ifPresent(userId ->
                eventPublisher.publishEvent(new ChatbotReplyEvent(userId, response.sessionId(), response.reply()))
        );
    }

    @GetMapping("/faq")
    @Operation(summary = "List active FAQ entries optionally filtered by language (fr, ar, en)")
    public ResponseEntity<List<FaqEntryResponse>> listFaq(@RequestParam(required = false) String lang) {
        return ResponseEntity.ok(chatbotService.getFaqEntries(lang));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get chatbot resolution rate, frequent intents, and language distribution")
    public ResponseEntity<ChatbotStatsResponse> getStats() {
        return ResponseEntity.ok(chatbotService.getStatistics());
    }
}
