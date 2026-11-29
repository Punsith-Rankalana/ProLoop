package com.jobplatform.ai;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Compares skills by meaning of the spelling, not by exact string.
 *
 * Three steps, all free and local (no API calls):
 *  1. Squash:  "React.js", "react js", "React-JS" all become "reactjs".
 *  2. Alias:   "reactjs" -> "react", "js" -> "javascript", "k8s" -> "kubernetes".
 *  3. Typo:    "pyhton" matches "python" (one edit, only for words of 6+ letters).
 *
 * This is only for synonyms and spelling. Related-but-different skills
 * (for example "Spring Boot" and "Java backend") are handled by the semantic
 * layer in Phase 2, not here.
 */
@Component
public class SkillNormalizer {

    /** Keeps letters (any language), combining marks (Sinhala/Tamil vowel signs), digits, '+' and '#'. */
    private static final Pattern NON_KEY_CHARS = Pattern.compile("[^\\p{L}\\p{M}\\p{N}+#]");

    /** Typo matching only applies to words at least this long, to avoid mysql/mssql style clashes. */
    private static final int MIN_TYPO_LENGTH = 6;

    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        // JavaScript family
        alias("js", "javascript");
        alias("ecmascript", "javascript");
        alias("es6", "javascript");
        alias("ts", "typescript");

        // Frameworks written with a ".js" suffix
        alias("reactjs", "react");
        alias("nodejs", "node");
        alias("expressjs", "express");
        alias("vuejs", "vue");
        alias("nextjs", "next");
        alias("nuxtjs", "nuxt");

        // Languages
        alias("py", "python");
        alias("python3", "python");
        alias("golang", "go");
        alias("csharp", "c#");
        alias("cpp", "c++");
        alias("net", "dotnet");

        // Databases
        alias("postgres", "postgresql");
        alias("postgre", "postgresql");
        alias("mongo", "mongodb");
        alias("mssql", "sqlserver");
        alias("microsoftsqlserver", "sqlserver");

        // Web basics
        alias("html5", "html");
        alias("css3", "css");
        alias("tailwindcss", "tailwind");

        // Cloud and devops
        alias("k8s", "kubernetes");
        alias("amazonwebservices", "aws");
        alias("googlecloud", "gcp");
        alias("googlecloudplatform", "gcp");
        alias("microsoftazure", "azure");
        alias("continuousintegration", "cicd");

        // Concepts
        alias("ml", "machinelearning");
        alias("dl", "deeplearning");
        alias("artificialintelligence", "ai");
        alias("naturallanguageprocessing", "nlp");
        alias("objectorientedprogramming", "oop");
        alias("restapis", "restapi");
        alias("restfulapi", "restapi");
        alias("restfulapis", "restapi");
        alias("rest", "restapi");

        // Office tools common for students and freelancers
        alias("msexcel", "excel");
        alias("microsoftexcel", "excel");
        alias("msword", "word");
        alias("microsoftword", "word");
        alias("adobephotoshop", "photoshop");
    }

    private static void alias(String from, String to) {
        ALIASES.put(from, to);
    }

    /** Internal comparison key for a skill. Empty string if the input has no usable characters. */
    public String canonical(String raw) {
        if (raw == null) {
            return "";
        }
        String key = NON_KEY_CHARS.matcher(raw.trim().toLowerCase(Locale.ROOT)).replaceAll("");
        if (key.isEmpty()) {
            return "";
        }
        return ALIASES.getOrDefault(key, key);
    }

    /** Canonical keys for a list of skills, blanks removed. */
    public Set<String> canonicalSet(Collection<String> skills) {
        Set<String> result = new LinkedHashSet<>();
        if (skills == null) {
            return result;
        }
        for (String skill : skills) {
            String key = canonical(skill);
            if (!key.isEmpty()) {
                result.add(key);
            }
        }
        return result;
    }

    /** True if two skill strings mean the same thing (same canonical key, or one clear typo apart). */
    public boolean sameSkill(String a, String b) {
        String ca = canonical(a);
        String cb = canonical(b);
        if (ca.isEmpty() || cb.isEmpty()) {
            return false;
        }
        return ca.equals(cb) || isTypo(ca, cb);
    }

    private static boolean isTypo(String a, String b) {
        if (a.length() < MIN_TYPO_LENGTH || b.length() < MIN_TYPO_LENGTH) {
            return false;
        }
        if (Math.abs(a.length() - b.length()) > 1) {
            return false;
        }
        return editDistance(a, b) <= 1;
    }

    /** Edit distance where swapping two neighbouring letters counts as one edit ("pyhton" -> "python"). */
    private static int editDistance(String a, String b) {
        int n = a.length();
        int m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= m; j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1
                        && a.charAt(i - 1) == b.charAt(j - 2)
                        && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[n][m];
    }
}
