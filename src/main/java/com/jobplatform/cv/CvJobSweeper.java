package com.jobplatform.cv;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Safety net for background CV reading: picks up due, stuck and retryable work. Bounded per run. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.cv.sweeper.enabled", havingValue = "true", matchIfMissing = true)
public class CvJobSweeper {

    private final CvExtractionService extraction;

    @Scheduled(initialDelayString = "${app.cv.sweeper.initial-delay-ms:60000}", fixedDelayString = "${app.cv.sweeper.interval-ms:300000}")
    public void run() {
        extraction.sweep();
    }
}
