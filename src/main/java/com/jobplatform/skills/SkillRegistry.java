package com.jobplatform.skills;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Code-defined registry of skills with STABLE ids. The id of a skill never changes (it is stored in listings and
 * seeker profiles). Unknown skills still get a stable id: their squashed spelling. Bump VERSION when aliases change.
 *
 *   "JS", "js", "ECMAScript"  -> javascript          "Java"        -> java   (not the same as javascript)
 *   "C#", "csharp"            -> c#                  "Spring Boot" -> springboot (not the same as java)
 *
 * Skill aliases live here. Job-title aliases ("QA Tester" = "Software Tester") are separate, see RoleRegistry.
 */
public final class SkillRegistry {

    public static final int VERSION = 1;

    /** Keeps letters (any language), combining marks, digits, '+' and '#'. */
    private static final Pattern NON_KEY_CHARS = Pattern.compile("[^\\p{L}\\p{M}\\p{N}+#]");
    private static final Pattern NON_WORD_CHARS = Pattern.compile("[^\\p{L}\\p{M}\\p{N}+#]+");
    private static final int MIN_TYPO_LENGTH = 6;

    private static final Map<String, String> ALIAS_TO_ID = new HashMap<>();
    private static final Map<String, String> DISPLAY = new HashMap<>();
    private static final Map<String, List<String>> PHRASES = new HashMap<>();
    private static final NavigableSet<String> TYPO_CANDIDATES = new TreeSet<>();

    static {
        // Languages
        skill("javascript", "JavaScript", "js", "ecmascript", "es6");
        skill("typescript", "TypeScript", "ts");
        skill("java", "Java", "core java", "java se");
        skill("python", "Python", "py", "python3");
        skill("c#", "C#", "csharp", "c sharp");
        skill("c++", "C++", "cpp");
        skill("c", "C");
        skill("go", "Go", "golang");
        skill("php", "PHP");
        skill("ruby", "Ruby");
        skill("kotlin", "Kotlin");
        skill("swift", "Swift");
        skill("dart", "Dart");
        skill("sql", "SQL");
        // Frameworks and libraries
        skill("react", "React", "reactjs", "react.js", "react js");
        skill("angular", "Angular", "angularjs");
        skill("vue", "Vue", "vuejs", "vue.js");
        skill("next", "Next.js", "nextjs", "next js");
        skill("nuxt", "Nuxt", "nuxtjs");
        skill("node", "Node.js", "nodejs", "node js");
        skill("express", "Express", "expressjs", "express.js");
        skill("springboot", "Spring Boot", "spring-boot", "springboot");
        skill("spring", "Spring", "spring framework");
        skill("django", "Django");
        skill("flask", "Flask");
        skill("dotnet", ".NET", "dotnet", "net", "asp.net", ".net core");
        skill("flutter", "Flutter");
        skill("reactnative", "React Native", "react-native");
        skill("tailwind", "Tailwind CSS", "tailwindcss", "tailwind");
        skill("html", "HTML", "html5");
        skill("css", "CSS", "css3");
        // Data stores
        skill("mongodb", "MongoDB", "mongo");
        skill("postgresql", "PostgreSQL", "postgres", "postgre");
        skill("mysql", "MySQL");
        skill("sqlserver", "SQL Server", "mssql", "microsoft sql server");
        skill("redis", "Redis");
        // Cloud and devops
        skill("docker", "Docker");
        skill("kubernetes", "Kubernetes", "k8s");
        skill("aws", "AWS", "amazon web services");
        skill("azure", "Azure", "microsoft azure");
        skill("gcp", "GCP", "google cloud", "google cloud platform");
        skill("git", "Git");
        skill("github", "GitHub");
        skill("cicd", "CI/CD", "continuous integration", "ci cd");
        skill("linux", "Linux");
        // Testing / QA
        skill("selenium", "Selenium", "selenium webdriver");
        skill("postman", "Postman");
        skill("cypress", "Cypress");
        skill("playwright", "Playwright");
        skill("junit", "JUnit");
        skill("testng", "TestNG");
        skill("jira", "Jira");
        skill("apitesting", "API Testing", "api test", "rest api testing", "testing apis", "tested apis", "test apis",
                "testing rest apis", "tested rest apis");
        skill("manualtesting", "Manual Testing", "manual qa");
        skill("testautomation", "Test Automation", "automation testing", "automated testing");
        skill("regressiontesting", "Regression Testing");
        skill("testcases", "Test Cases", "test case design", "writing test cases", "test case writing");
        skill("bugreporting", "Bug Reporting", "bug reports", "defect reporting", "bug tracking", "defect tracking");
        // Data, AI, concepts
        skill("machinelearning", "Machine Learning", "ml");
        skill("deeplearning", "Deep Learning", "dl");
        skill("ai", "AI", "artificial intelligence");
        skill("nlp", "NLP", "natural language processing");
        skill("dataanalysis", "Data Analysis", "data analytics");
        skill("oop", "OOP", "object oriented programming", "object-oriented programming");
        skill("restapi", "REST API", "rest", "restful api", "restful apis", "rest apis");
        skill("agile", "Agile", "scrum");
        // Design and office tools
        skill("figma", "Figma");
        skill("photoshop", "Photoshop", "adobe photoshop");
        skill("excel", "Excel", "ms excel", "microsoft excel");
        skill("word", "Word", "ms word", "microsoft word");
        skill("powerbi", "Power BI");
        skill("tableau", "Tableau");
        skill("communication", "Communication");
    }

    private SkillRegistry() {
    }

    private static void skill(String id, String display, String... aliases) {
        DISPLAY.put(id, display);
        List<String> phrases = new ArrayList<>();
        phrases.add(display.toLowerCase(Locale.ROOT));
        ALIAS_TO_ID.put(squash(display), id);
        ALIAS_TO_ID.put(id, id);
        for (String alias : aliases) {
            ALIAS_TO_ID.put(squash(alias), id);
            phrases.add(alias.toLowerCase(Locale.ROOT));
        }
        PHRASES.put(id, phrases);
        if (id.length() >= MIN_TYPO_LENGTH) {
            TYPO_CANDIDATES.add(id);
        }
    }

    static String squash(String raw) {
        return raw == null ? "" : NON_KEY_CHARS.matcher(raw.trim().toLowerCase(Locale.ROOT)).replaceAll("");
    }

    /** Spelling-insensitive key with aliases applied. Empty when the input has no usable characters. */
    public static String canonical(String raw) {
        String key = squash(raw);
        return key.isEmpty() ? "" : ALIAS_TO_ID.getOrDefault(key, key);
    }

    /** The stable skill id for a raw skill string, or "" if it has none. Also repairs one-letter typos of known skills. */
    public static String idFor(String raw) {
        String key = canonical(raw);
        if (key.isEmpty() || DISPLAY.containsKey(key) || key.length() < MIN_TYPO_LENGTH) {
            return key;
        }
        for (String known : TYPO_CANDIDATES) {
            if (Math.abs(known.length() - key.length()) <= 1 && editDistance(known, key) <= 1) {
                return known;
            }
        }
        return key;
    }

    /** Ids for a list of raw skills: blanks removed, duplicates removed, order kept. */
    public static List<String> idsOf(Collection<String> skills) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        if (skills != null) {
            for (String s : skills) {
                String id = idFor(s);
                if (!id.isEmpty()) ids.add(id);
            }
        }
        return new ArrayList<>(ids);
    }

    /** Every registered skill id, in a fixed order. */
    public static List<String> knownIds() {
        return new ArrayList<>(new TreeSet<>(DISPLAY.keySet()));
    }

    /**
     * Skills whose names are also everyday words (Go, C, Excel, Swift, Spring...). They must never be "found" in free
     * CV text by a scanner, only taken from an explicit skills list, or accepted when written with the exact
     * capitalisation of the skill name.
     */
    public static boolean isAmbiguous(String id) {
        return AMBIGUOUS.contains(id);
    }

    private static final Set<String> AMBIGUOUS = Set.of("c", "go", "ai", "word", "excel", "swift", "express", "spring", "next", "dart", "ruby", "communication", "agile");

    public static boolean isKnown(String id) {
        return DISPLAY.containsKey(id);
    }

    public static String displayName(String id) {
        return DISPLAY.getOrDefault(id, id);
    }

    /** Lower-case spellings people use for this skill (display name and aliases), for "does the text mention it". */
    public static List<String> phrasesOf(String id) {
        return PHRASES.getOrDefault(id, List.of(id));
    }

    /** True when the text mentions the skill by name or a known alias, as whole words. */
    public static boolean mentionedIn(String text, String rawSkill) {
        if (text == null || rawSkill == null) return false;
        String haystack = " " + words(text) + " ";
        String id = idFor(rawSkill);
        Set<String> needles = new LinkedHashSet<>();
        needles.add(words(rawSkill));
        for (String p : phrasesOf(id)) needles.add(words(p));
        for (String n : needles) {
            if (!n.isEmpty() && haystack.contains(" " + n + " ")) return true;
        }
        return false;
    }

    public static String words(String s) {
        return NON_WORD_CHARS.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    /** Edit distance where swapping two neighbouring letters counts as one edit. */
    static int editDistance(String a, String b) {
        int n = a.length(), m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) d[i][0] = i;
        for (int j = 0; j <= m; j++) d[0][j] = j;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[n][m];
    }
}
