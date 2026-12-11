package com.jobplatform.controller;

import com.jobplatform.ai.LlmClient;
import com.jobplatform.chat.ChatOrchestrator;
import com.jobplatform.dto.request.ChatActionRequest;
import com.jobplatform.dto.request.ChatRequest;
import com.jobplatform.dto.response.ChatReply;
import com.jobplatform.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * The ProLoop assistant for students and freelancers. Quick actions and ordinary messages are handled by backend rules
 * and need no AI key. Only a message the rules cannot place may use one Gemini call, to pick an intent and filters.
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
public class ChatController {

    private final ChatOrchestrator chat;

    @PostMapping
    public ResponseEntity<ChatReply> message(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChatRequest request) {
        return ResponseEntity.ok(chat.handle(principal.getId(), request.getSessionId(), request.getMessage(),
                request.getSelectedListingId(), request.getEvidenceSource(), request.getCvVersionId()));
    }

    /** "Find matches", "Find internships", "Check my fit". Never calls AI. */
    @PostMapping("/actions")
    public ResponseEntity<ChatReply> action(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChatActionRequest request) {
        return ResponseEntity.ok(chat.action(principal.getId(), request.getSessionId(), request.getAction(), request.getListingId(),
                request.getEvidenceSource(), request.getCvVersionId()));
    }

    /** Questions and answers of one conversation, for reopening the chat. */
    @GetMapping("/sessions/{id}")
    public ResponseEntity<List<LlmClient.DisplayMessage>> transcript(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id) {
        return ResponseEntity.ok(chat.transcript(principal.getId(), id));
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id) {
        chat.delete(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
