package com.jobplatform.ai;

import com.jobplatform.cv.CvSkillScanner;
import com.jobplatform.listing.ListingStructurer;
import com.jobplatform.skills.SkillRegistry;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A stand-in for Gemini, active only with the "mock-ai" profile (run with --spring.profiles.active=mock-ai). It lets every
 * AI-assisted screen be tried without a key or any cost. Its answers are deterministic and clearly marked as samples; they
 * go through exactly the same validation as real model output. It makes no network call.
 */
@Service
@Profile("mock-ai")
public class MockLlmClient implements LlmClient {

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String userText(String text) {
        return text;
    }

    @Override
    public String modelText(String text) {
        return text;
    }

    @Override
    public String toolResults(List<ToolResult> results) {
        return "[]";
    }

    @Override
    public boolean startsUserTurn(String message) {
        return true;
    }

    @Override
    public Optional<DisplayMessage> display(String message) {
        return Optional.empty();
    }

    @Override
    public LlmReply generate(String systemPrompt, List<String> history, List<ToolSpec> tools) {
        String user = history.isEmpty() ? "" : history.get(history.size() - 1);
        String json;
        if (systemPrompt.contains("You extract structured fields from a job")) json = listing(user);
        else if (systemPrompt.contains("You classify one message")) json = "{\"intent\":\"FIND_MATCHES\"}";
        else if (systemPrompt.contains("You read the text of a CV")) json = cv(user);
        else if (systemPrompt.contains("You rewrite ONE question")) json = oneQuestion(user);
        else if (systemPrompt.contains("You write assessments")) json = exam(user);
        else json = "{}";
        return new LlmReply(null, json, List.of(), "STOP", null);
    }

    // ── listing ──────────────────────────────────────────────────────────────

    private String listing(String user) {
        var scan = CvSkillScanner.scan(user);
        var inferred = ListingStructurer.inferLegacy("", user, List.of());
        List<String> names = new ArrayList<>();
        for (String id : scan.skillIds()) names.add(SkillRegistry.displayName(id));
        List<String> required = names.subList(0, Math.min(3, names.size()));
        List<String> preferred = names.size() > 3 ? names.subList(3, Math.min(5, names.size())) : List.of();
        return "{" + kv("employmentType", inferred.employmentType()) + "," + kv("workMode", inferred.workMode()) + ","
                + "\"requiredSkills\":" + arr(required) + ",\"preferredSkills\":" + arr(preferred) + ",\"eligibleLocations\":[],\"responsibilities\":[]}";
    }

    // ── CV ───────────────────────────────────────────────────────────────────

    private String cv(String user) {
        List<String> names = new ArrayList<>();
        for (String id : CvSkillScanner.scan(user).skillIds()) names.add(SkillRegistry.displayName(id));
        return "{\"skills\":" + arr(names) + ",\"roles\":[],\"projects\":[],\"coursework\":[]}";
    }

    // ── exam ─────────────────────────────────────────────────────────────────

    private String exam(String user) {
        int mcq = number(user, "Multiple-choice questions:");
        int open = number(user, "Open-ended questions:");
        String title = line(user, "Job title:");
        List<String> skills = skills(user);
        StringBuilder qs = new StringBuilder();
        int n = 0;
        for (int i = 0; i < mcq; i++, n++) qs.append(n > 0 ? "," : "").append(mcqJson(n, title, pick(skills, i), false));
        for (int i = 0; i < open; i++, n++) qs.append(n > 0 ? "," : "").append(openJson(n, title, pick(skills, i), false));
        return "{\"title\":\"" + esc(title) + " assessment (sample)\",\"questions\":[" + qs + "]}";
    }

    private String oneQuestion(String user) {
        String type = line(user, "Question type:");
        String title = line(user, "Job title:");
        int n = Math.max(0, number(user, "Question number to replace:") - 1);
        List<String> skills = skills(user);
        return "OPEN_ENDED".equals(type) ? openJson(n, title, pick(skills, n), true) : mcqJson(n, title, pick(skills, n), true);
    }

    private String mcqJson(int n, String title, String skill, boolean regenerated) {
        String tag = regenerated ? " (regenerated sample)" : " (sample)";
        return "{\"type\":\"MULTIPLE_CHOICE\",\"text\":\"Q" + (n + 1) + tag + ": Which statement about " + esc(skill) + " is true for a " + esc(title) + "?\","
                + "\"options\":[\"It is used to do the daily work of this role\",\"It is a type of printer\",\"It is unrelated to this role\",\"It cannot be learned\"],"
                + "\"correctOptionIndex\":0,\"points\":2,\"skill\":\"" + esc(skill) + "\"}";
    }

    private String openJson(int n, String title, String skill, boolean regenerated) {
        String tag = regenerated ? " (regenerated sample)" : " (sample)";
        return "{\"type\":\"OPEN_ENDED\",\"text\":\"Q" + (n + 1) + tag + ": Describe how you would use " + esc(skill) + " in a " + esc(title) + " task and what you would check.\","
                + "\"points\":6,\"rubric\":[{\"criterion\":\"Clear steps\",\"points\":2},{\"criterion\":\"Correct use of " + esc(skill) + "\",\"points\":2},{\"criterion\":\"Expected results stated\",\"points\":2}],"
                + "\"answerKey\":\"A strong answer lists clear steps, uses " + esc(skill) + " correctly and states the expected results.\",\"skill\":\"" + esc(skill) + "\"}";
    }

    // ── tiny helpers ─────────────────────────────────────────────────────────

    private static List<String> skills(String user) {
        String l = line(user, "Skills to test:");
        List<String> out = new ArrayList<>();
        for (String s : l.split(",")) if (!s.isBlank() && !s.trim().equalsIgnoreCase("none given")) out.add(s.trim());
        if (out.isEmpty()) out.add("the key skill");
        return out;
    }

    private static String pick(List<String> l, int i) {
        return l.get(i % l.size());
    }

    private static int number(String text, String label) {
        Matcher m = Pattern.compile(Pattern.quote(label) + "\\s*(\\d+)").matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static String line(String text, String label) {
        Matcher m = Pattern.compile(Pattern.quote(label) + "\\s*([^\\n]*)").matcher(text);
        return m.find() ? m.group(1).trim() : "";
    }

    private static String kv(String key, Object v) {
        return "\"" + key + "\":" + (v == null ? "null" : "\"" + v + "\"");
    }

    private static String arr(List<String> l) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < l.size(); i++) sb.append(i > 0 ? "," : "").append('"').append(esc(l.get(i))).append('"');
        return sb.append(']').toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
