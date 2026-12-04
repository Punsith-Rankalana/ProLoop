package com.jobplatform.ai;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Counts AI activity per feature so cost can be watched: model calls, cache hits, deduplicated requests, failures,
 * rate-limited requests and characters sent. The Gemini client does not report token counts, so characters are the
 * measure available here. In memory: resets on restart. Never stores prompts or answers.
 */
@Component
public class AiUsageTracker {

    private final Map<String, Map<String, LongAdder>> counters = new ConcurrentHashMap<>();

    public void record(String feature, String event) {
        add(feature, event, 1);
    }

    public void addChars(String feature, long chars) {
        add(feature, "chars_sent", chars);
    }

    private void add(String feature, String event, long n) {
        counters.computeIfAbsent(feature, f -> new ConcurrentHashMap<>())
                .computeIfAbsent(event, e -> new LongAdder()).add(n);
    }

    public long get(String feature, String event) {
        Map<String, LongAdder> m = counters.get(feature);
        LongAdder a = m == null ? null : m.get(event);
        return a == null ? 0 : a.sum();
    }

    public Map<String, Map<String, Long>> snapshot() {
        Map<String, Map<String, Long>> out = new TreeMap<>();
        counters.forEach((feature, events) -> {
            Map<String, Long> row = new TreeMap<>();
            events.forEach((e, a) -> row.put(e, a.sum()));
            out.put(feature, row);
        });
        return out;
    }
}
