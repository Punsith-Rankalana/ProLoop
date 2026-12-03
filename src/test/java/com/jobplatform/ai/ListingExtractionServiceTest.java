package com.jobplatform.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.listing.ListingDraft;
import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.ListingExtraction;
import com.jobplatform.model.WorkMode;
import com.jobplatform.repository.ListingExtractionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Uses a mocked LlmClient: no network, no key. */
@ExtendWith(MockitoExtension.class)
class ListingExtractionServiceTest {

    static final String DESC = "QA intern: write test cases, use Postman for API testing. Selenium is a plus. Part-time, remote.";
    static final String ANSWER = "```json\n{\"employmentType\":\"PART_TIME\",\"workMode\":\"REMOTE\",\"requiredSkills\":[\"Postman\",\"Kubernetes\"],"
            + "\"preferredSkills\":[\"Selenium\"],\"responsibilities\":[\"Write test cases\"]}\n```";

    @Mock LlmClient llm;
    @Mock AiRateLimiter limiter;
    @Mock ListingExtractionRepository repository;
    AiUsageTracker usage = new AiUsageTracker();
    ListingExtractionService service;

    @BeforeEach
    void setUp() {
        service = new ListingExtractionService(llm, limiter, usage, repository, new ObjectMapper(), new AiProperties());
    }

    private void modelAnswers(String text) {
        when(llm.isEnabled()).thenReturn(true);
        when(llm.userText(any())).thenReturn("{}");
        when(llm.generate(any(), any(), any())).thenReturn(new LlmClient.LlmReply(null, text, List.of(), "STOP", null));
        when(limiter.tryAcquire("r1")).thenReturn(true);
    }

    @Test
    void validatedDraftDropsSkillsTheTextNeverMentions() {
        modelAnswers(ANSWER);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());

        var result = service.extract("r1", "d1", "QA Intern", DESC, null);

        assertEquals(EmploymentType.PART_TIME, result.draft().employmentType());
        assertEquals(WorkMode.REMOTE, result.draft().workMode());
        assertEquals(List.of("Postman"), result.draft().requiredSkills(), "Kubernetes is not in the text");
        assertFalse(result.fromCache());
    }

    @Test
    void sameDraftAndInputReusesTheStoredResultWithZeroNewCalls() {
        modelAnswers(ANSWER);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        service.extract("r1", "d1", "QA Intern", DESC, null);

        ArgumentCaptor<ListingExtraction> saved = ArgumentCaptor.forClass(ListingExtraction.class);
        verify(repository).save(saved.capture());
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.of(saved.getValue()));

        var again = service.extract("r1", "d1", "QA Intern", "  " + DESC.toUpperCase() + " ", null);

        assertTrue(again.fromCache());
        verify(llm, times(1)).generate(any(), any(), any());
        assertEquals(1, usage.get("listing-extraction", "call"));
        assertEquals(1, usage.get("listing-extraction", "cache_hit"));
    }

    @Test
    void changedDescriptionCallsTheModelAgain() {
        modelAnswers(ANSWER);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        service.extract("r1", "d1", "QA Intern", DESC, null);
        ArgumentCaptor<ListingExtraction> saved = ArgumentCaptor.forClass(ListingExtraction.class);
        verify(repository).save(saved.capture());
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.of(saved.getValue()));

        service.extract("r1", "d1", "QA Intern", DESC + " Also use Jira.", null);

        verify(llm, times(2)).generate(any(), any(), any());
    }

    @Test
    void identicalRequestsAtTheSameTimeShareOneModelCall() throws Exception {
        when(llm.isEnabled()).thenReturn(true);
        when(llm.userText(any())).thenReturn("{}");
        when(limiter.tryAcquire("r1")).thenReturn(true);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(llm.generate(any(), any(), any())).thenAnswer(i -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            return new LlmClient.LlmReply(null, ANSWER, List.of(), "STOP", null);
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<ListingExtractionService.Result> first = pool.submit(() -> service.extract("r1", "d1", "QA", DESC, null));
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        Future<ListingExtractionService.Result> second = pool.submit(() -> service.extract("r1", "d1", "QA", DESC, null));
        Thread.sleep(200);
        release.countDown();

        assertFalse(first.get(5, TimeUnit.SECONDS).fromCache());
        assertTrue(second.get(5, TimeUnit.SECONDS).fromCache());
        verify(llm, times(1)).generate(any(), any(), any());
        pool.shutdownNow();
    }

    @Test
    void noApiKeyMeansUnavailableAndNoCall() {
        when(llm.isEnabled()).thenReturn(false);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        assertThrows(AiUnavailableException.class, () -> service.extract("r1", "d1", "QA", DESC, null));
        verify(llm, never()).generate(any(), any(), any());
    }

    @Test
    void geminiFailureAndGarbageAnswersSaveNothing() {
        modelAnswers("sorry, I cannot help with that");
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        assertThrows(AiUnavailableException.class, () -> service.extract("r1", "d1", "QA", DESC, null));
        verify(repository, never()).save(any());
        assertEquals(1, usage.get("listing-extraction", "invalid_output"));
    }

    @Test
    void overTheRateLimitNoCallIsMade() {
        when(llm.isEnabled()).thenReturn(true);
        when(limiter.tryAcquire("r1")).thenReturn(false);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        assertThrows(AiRateLimitException.class, () -> service.extract("r1", "d1", "QA", DESC, null));
        verify(llm, never()).generate(any(), any(), any());
    }

    @Test
    void recruiterConfirmedFieldsAreNotOverwritten() {
        modelAnswers(ANSWER);
        when(repository.findByRecruiterIdAndDraftKey("r1", "d1")).thenReturn(Optional.empty());
        ListingDraft confirmed = new ListingDraft(null, null, EmploymentType.FULL_TIME, null, null, null,
                List.of(), List.of(), List.of(), List.of(), null, null, null);

        var result = service.extract("r1", "d1", "QA", DESC, confirmed);

        assertEquals(EmploymentType.FULL_TIME, result.draft().employmentType());
        assertEquals(WorkMode.REMOTE, result.draft().workMode());
    }

    @Test
    void emptyOrOversizedDescriptionIsRejectedBeforeAnyWork() {
        assertThrows(InvalidRequestException.class, () -> service.extract("r1", "d1", "QA", "  ", null));
        assertThrows(InvalidRequestException.class, () -> service.extract("r1", "d1", "QA", "x".repeat(8001), null));
        verifyNoInteractions(llm, repository);
    }
}
