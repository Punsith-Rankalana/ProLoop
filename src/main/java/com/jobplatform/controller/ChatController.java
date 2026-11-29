package com.jobplatform.controller;

import com.jobplatform.ai.AiRateLimiter;
import com.jobplatform.ai.AiUnavailableException;
import com.jobplatform.ai.ChatAgentService;
import com.jobplatform.ai.LlmClient;
import com.jobplatform.dto.request.ChatRequest;
import com.jobplatform.dto.response.ChatResponse;
import com.jobplatform.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** The career assistant for students and freelancers. */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
public class ChatController {

    private final ChatAgentService agent;
    private final AiRateLimiter rateLimiter;

    @PostMapping
    public ResponseEntity<?> chat(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChatRequest request) {

        // Its own budget, separate from AI search.
        if (!rateLimiter.tryAcquire("chat:" + principal.getId())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
                    "message", "You are sending messages too quickly. Please wait a minute."));
        }

        try {
            ChatAgentService.ChatResult result =
                    agent.chat(principal.getId(), request.getSessionId(), request.getMessage());
            List<ChatResponse.ListingCard> cards = result.listings().stream()
                    .map(l -> new ChatResponse.ListingCard(l.id(), l.title(), l.companyName(), l.matchScore()))
                    .toList();
            return ResponseEntity.ok(new ChatResponse(result.sessionId(), result.reply(), cards, result.toolsUsed()));
        } catch (AiUnavailableException e) {
            log.warn("Chat unavailable: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "message", "The assistant is not available right now. Please try again later."));
        }
    }

    /** Questions and answers of one conversation, for reopening the chat. */
    @GetMapping("/sessions/{id}")
    public ResponseEntity<List<LlmClient.DisplayMessage>> transcript(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id) {
        return ResponseEntity.ok(agent.transcript(principal.getId(), id));
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id) {
        agent.deleteSession(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
