package com.jobplatform.exam;

import java.util.*;

/**
 * Rules for exam questions. Two modes over the same checks:
 *  - fromModel: lenient. Takes untrusted AI output, repairs what is safely repairable and DROPS the rest, saying why.
 *  - problem / problemsOf: strict. Used when a recruiter saves or approves: a question either passes or is reported.
 * Pure, no AI, no database.
 */
public final class ExamDraftValidator {

    public static final String MCQ = "MULTIPLE_CHOICE";
    public static final String OPEN = "OPEN_ENDED";

    public static final int MAX_QUESTIONS = 20, MAX_OPTIONS = 6, MAX_TEXT = 800, MAX_OPTION = 200, MAX_KEY = 1500;
    public static final int MAX_RUBRIC = 6, MAX_CRITERION = 200, MAX_POINTS = 20;

    private ExamDraftValidator() {
    }

    public record Rubric(String criterion, int points) {
    }

    /** @param correctIndex only for multiple choice; @param rubric and @param answerKey only meaningful for open-ended */
    public record Q(String type, String text, List<String> options, int correctIndex, int points, List<Rubric> rubric,
                    String answerKey, String skill) {
    }

    public record Validated(List<Q> questions, List<String> problems) {
    }

    /** How many questions of each type to ask for. */
    public record Plan(int multipleChoice, int openEnded) {
    }

    // ── planning ─────────────────────────────────────────────────────────────

    public static Plan plan(int count, Collection<String> types) {
        int n = Math.max(1, Math.min(count, MAX_QUESTIONS));
        boolean mc = types == null || types.isEmpty() || types.contains(MCQ);
        boolean open = types != null && types.contains(OPEN);
        if (mc && open) {
            if (n == 1) return new Plan(1, 0);
            int mcq = (int) Math.ceil(n * 0.6);
            return new Plan(mcq, n - mcq);
        }
        return open ? new Plan(0, n) : new Plan(n, 0);
    }

    // ── lenient: model output ────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    public static Validated fromModel(Object rawQuestions, int max) {
        List<Q> out = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (!(rawQuestions instanceof List<?> list)) {
            return new Validated(out, List.of("The answer did not contain a list of questions."));
        }
        int n = 0;
        for (Object o : list) {
            n++;
            if (out.size() >= Math.min(max, MAX_QUESTIONS)) break;
            if (!(o instanceof Map<?, ?> m)) {
                problems.add("Question " + n + " dropped: not an object.");
                continue;
            }
            Q q = repair(normalise((Map<String, Object>) m));
            Optional<String> p = problem(q);
            if (p.isPresent()) {
                problems.add("Question " + n + " dropped: " + p.get());
                continue;
            }
            if (!seen.add(q.text().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "))) {
                problems.add("Question " + n + " dropped: duplicate.");
                continue;
            }
            out.add(q);
        }
        return new Validated(out, problems);
    }

    /** Reads a raw map into a Q without judging it. */
    public static Q normalise(Map<String, Object> raw) {
        List<String> options = strings(raw.get("options"));
        String type = typeOf(raw.get("type"), options);
        int correct = intOf(first(raw, "correctOptionIndex", "correctIndex", "answerIndex"), -1);
        List<Rubric> rubric = new ArrayList<>();
        if (raw.get("rubric") instanceof List<?> rl) {
            for (Object r : rl) {
                if (r instanceof Map<?, ?> rm) {
                    String c = text(rm.get("criterion"), MAX_CRITERION + 1);
                    rubric.add(new Rubric(c == null ? "" : c, intOf(rm.get("points"), 0)));
                }
            }
        }
        int defaultPoints = MCQ.equals(type) ? 1 : rubric.stream().mapToInt(Rubric::points).sum();
        return new Q(type, text(raw.get("text"), MAX_TEXT + 1), options, correct, intOf(raw.get("points"), defaultPoints), rubric,
                text(raw.get("answerKey"), MAX_KEY + 1), text(raw.get("skill"), 60));
    }

    /** Safe repairs only: an open-ended question's points become the sum of its rubric. */
    static Q repair(Q q) {
        if (OPEN.equals(q.type()) && !q.rubric().isEmpty() && q.rubric().stream().allMatch(r -> r.points() >= 1)) {
            int sum = q.rubric().stream().mapToInt(Rubric::points).sum();
            if (sum != q.points() && sum <= MAX_POINTS) {
                return new Q(q.type(), q.text(), q.options(), q.correctIndex(), sum, q.rubric(), q.answerKey(), q.skill());
            }
        }
        return q;
    }

    // ── strict ───────────────────────────────────────────────────────────────

    /** The first problem with a question, or empty when it is fine. */
    public static Optional<String> problem(Q q) {
        if (q == null) return Optional.of("missing question");
        if (q.text() == null || q.text().isBlank()) return Optional.of("the question text is empty");
        if (q.text().length() > MAX_TEXT) return Optional.of("the question text is too long");
        if (q.answerKey() != null && q.answerKey().length() > MAX_KEY) return Optional.of("the answer key is too long");
        if (q.points() < 1 || q.points() > MAX_POINTS) return Optional.of("points must be between 1 and " + MAX_POINTS);

        if (MCQ.equals(q.type())) {
            List<String> o = q.options();
            if (o == null || o.size() < 2 || o.size() > MAX_OPTIONS) return Optional.of("a multiple-choice question needs 2 to " + MAX_OPTIONS + " options");
            Set<String> distinct = new HashSet<>();
            for (String s : o) {
                if (s == null || s.isBlank() || s.length() > MAX_OPTION) return Optional.of("an option is empty or too long");
                if (!distinct.add(s.trim().toLowerCase(Locale.ROOT))) return Optional.of("two options are the same");
            }
            if (q.correctIndex() < 0 || q.correctIndex() >= o.size()) return Optional.of("the correct answer is not one of the options");
            return Optional.empty();
        }
        if (OPEN.equals(q.type())) {
            List<Rubric> r = q.rubric();
            if (r == null || r.isEmpty() || r.size() > MAX_RUBRIC) return Optional.of("an open-ended question needs a marking rubric of 1 to " + MAX_RUBRIC + " criteria");
            int sum = 0;
            for (Rubric c : r) {
                if (c.criterion() == null || c.criterion().isBlank() || c.criterion().length() > MAX_CRITERION) return Optional.of("a rubric criterion is empty or too long");
                if (c.points() < 1) return Optional.of("each rubric criterion needs at least 1 point");
                sum += c.points();
            }
            if (sum != q.points()) return Optional.of("the rubric points (" + sum + ") must add up to the question's points (" + q.points() + ")");
            return Optional.empty();
        }
        return Optional.of("unknown question type");
    }

    /** All problems of a whole exam, numbered for the recruiter. Empty list = ready to approve. */
    public static List<String> problemsOf(List<Q> questions) {
        List<String> out = new ArrayList<>();
        if (questions == null || questions.isEmpty()) {
            out.add("The exam has no questions.");
            return out;
        }
        if (questions.size() > MAX_QUESTIONS) out.add("An exam can have at most " + MAX_QUESTIONS + " questions.");
        for (int i = 0; i < questions.size(); i++) {
            int n = i + 1;
            problem(questions.get(i)).ifPresent(p -> out.add("Question " + n + ": " + p + "."));
        }
        return out;
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static String typeOf(Object v, List<String> options) {
        if (v instanceof String s) {
            String k = s.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            if (k.equals("MULTIPLE_CHOICE") || k.equals("MCQ") || k.equals("MULTIPLECHOICE")) return MCQ;
            if (k.equals("OPEN_ENDED") || k.equals("OPEN") || k.equals("OPENENDED") || k.equals("SHORT_ANSWER") || k.equals("LONG_ANSWER")) return OPEN;
        }
        return options.isEmpty() ? OPEN : MCQ;
    }

    private static Object first(Map<String, Object> m, String... keys) {
        for (String k : keys) if (m.get(k) != null) return m.get(k);
        return null;
    }

    private static int intOf(Object o, int fallback) {
        return o instanceof Number n && !Double.isNaN(n.doubleValue()) ? (int) Math.round(n.doubleValue()) : fallback;
    }

    private static String text(Object o, int max) {
        if (!(o instanceof String s)) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static List<String> strings(Object o) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                String t = text(x, MAX_OPTION + 1);
                if (t != null) out.add(t);
                if (out.size() > MAX_OPTIONS) break;
            }
        }
        return out;
    }
}
