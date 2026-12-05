package com.jobplatform.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.chat.Intent;
import com.jobplatform.matching.SearchFilters;
import com.jobplatform.model.WorkMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IntentInterpreterTest {

    @Mock LlmClient llm;
    @Mock AiRateLimiter limiter;
    AiUsageTracker usage = new AiUsageTracker();
    IntentInterpreter interpreter;

    @BeforeEach
    void setUp() {
        interpreter = new IntentInterpreter(llm, limiter, usage, new ObjectMapper());
    }

    private void answer(String text) {
        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("chat:s1")).thenReturn(true);
        when(llm.userText(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.generate(any(), any(), any())).thenReturn(new LlmClient.LlmReply(null, text, List.of(), "STOP", null));
    }

    @Test
    void makesExactlyOneCallAndSendsOnlyTheMessageAndMinimalContext() {
        answer("{\"intent\":\"FIND_MATCHES\",\"workMode\":\"REMOTE\"}");
        String longMessage = "I like QA work and remote. " + "x".repeat(2000);

        Optional<Intent> r = interpreter.interpret("s1", longMessage, new SearchFilters(null, null, null, null), true);

        assertEquals(WorkMode.REMOTE, r.orElseThrow().workMode());
        verify(llm, times(1)).generate(any(), any(), any());
        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(llm).userText(sent.capture());
        String prompt = sent.getValue();
        assertTrue(prompt.length() < 700, "message is clipped, got " + prompt.length());
        assertTrue(prompt.startsWith("Current filters: none"));
        assertTrue(prompt.contains("A vacancy is selected: yes"));
        assertEquals(1, usage.get("chat-intent", "call"));
    }

    @Test
    void invalidOrOffTopicAnswersGiveNothingToAct() {
        answer("I think you should look at remote jobs!");
        assertTrue(interpreter.interpret("s1", "hmm", SearchFilters.none(), false).isEmpty());
        assertEquals(1, usage.get("chat-intent", "invalid_output"));
    }

    @Test
    void noKeyOrOverTheLimitMeansNoCall() {
        when(llm.isEnabled()).thenReturn(false);
        assertTrue(interpreter.interpret("s1", "hmm", SearchFilters.none(), false).isEmpty());

        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("chat:s1")).thenReturn(false);
        assertTrue(interpreter.interpret("s1", "hmm", SearchFilters.none(), false).isEmpty());
        verify(llm, never()).generate(any(), any(), any());
    }

    @Test
    void aFailingProviderIsAbsorbed() {
        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("chat:s1")).thenReturn(true);
        when(llm.userText(any())).thenReturn("x");
        when(llm.generate(any(), any(), any())).thenThrow(new AiUnavailableException("down"));
        assertTrue(interpreter.interpret("s1", "hmm", SearchFilters.none(), false).isEmpty());
        assertEquals(1, usage.get("chat-intent", "failure"));
    }
}
