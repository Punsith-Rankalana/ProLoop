package com.jobplatform.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a free-text search such as "I know React and Node, 2 years experience".
 *
 * Finds the experience in years, and checks which of a listing's required skills
 * the text mentions (using the same alias and typo rules as SkillNormalizer).
 */
@Component
@RequiredArgsConstructor
public class QueryTextAnalyzer {

    private static final Pattern YEARS =
            Pattern.compile("(?<!\\d)(\\d{1,2})\\s*\\+?\\s*(?:years?|yrs?)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern WORD_SPLIT = Pattern.compile("[\\s,;|/()\\[\\]{}]+");

    private static final int MAX_PHRASE_WORDS = 3;

    private final SkillNormalizer normalizer;

    /** Largest "N years" figure in the text, if any. */
    public OptionalInt extractYears(String query) {
        if (query == null) {
            return OptionalInt.empty();
        }
        Matcher m = YEARS.matcher(query);
        int best = -1;
        while (m.find()) {
            best = Math.max(best, Integer.parseInt(m.group(1)));
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    /** All 1 to 3 word phrases in the text, so "spring boot" can be compared as one skill. */
    public List<String> phrases(String query) {
        List<String> phrases = new ArrayList<>();
        if (query == null || query.isBlank()) {
            return phrases;
        }
        String[] raw = WORD_SPLIT.split(query.trim());
        List<String> words = new ArrayList<>();
        for (String w : raw) {
            if (!w.isBlank()) {
                words.add(w);
            }
        }
        for (int start = 0; start < words.size(); start++) {
            for (int len = 1; len <= MAX_PHRASE_WORDS && start + len <= words.size(); len++) {
                phrases.add(String.join(" ", words.subList(start, start + len)));
            }
        }
        return phrases;
    }

    /** Required skills (in the listing's spelling) that the query text mentions. */
    public List<String> skillsMentioned(List<String> phrases, List<String> requiredSkills) {
        List<String> found = new ArrayList<>();
        if (phrases == null || phrases.isEmpty() || requiredSkills == null) {
            return found;
        }
        for (String skill : requiredSkills) {
            if (skill == null || skill.isBlank() || found.contains(skill)) {
                continue;
            }
            for (String phrase : phrases) {
                if (normalizer.sameSkill(phrase, skill)) {
                    found.add(skill);
                    break;
                }
            }
        }
        return found;
    }
}
