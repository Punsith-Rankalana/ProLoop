package com.jobplatform.skills;

import com.jobplatform.model.JobCategory;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Job-title / work-type aliases, kept apart from skill aliases on purpose: "QA Tester" and "Software Tester" are the
 * same ROLE FAMILY ("qa-testing"), while "Selenium" and "Postman" are SKILLS. Role family ids are stable.
 */
public final class RoleRegistry {

    public static final int VERSION = 1;

    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}+#]+");

    public record Family(String id, String display, JobCategory category, List<String> phrases) {
    }

    private static final Map<String, Family> FAMILIES = new LinkedHashMap<>();

    static {
        family("qa-testing", "QA / Testing", JobCategory.QA_TESTING,
                "qa", "qa engineer", "qa tester", "qa analyst", "qa intern", "quality assurance", "software tester",
                "test engineer", "tester", "api tester", "sdet", "manual tester", "automation tester",
                "test automation engineer", "software quality");
        family("frontend-dev", "Frontend development", JobCategory.SOFTWARE_ENGINEERING,
                "frontend developer", "front end developer", "frontend engineer", "react developer", "ui developer",
                "web developer");
        family("backend-dev", "Backend development", JobCategory.SOFTWARE_ENGINEERING,
                "backend developer", "back end developer", "backend engineer", "java developer", "spring developer",
                "api developer", "server side developer");
        family("fullstack-dev", "Full-stack development", JobCategory.SOFTWARE_ENGINEERING,
                "full stack developer", "fullstack developer", "full stack engineer", "fullstack engineer");
        family("mobile-dev", "Mobile development", JobCategory.SOFTWARE_ENGINEERING,
                "mobile developer", "android developer", "ios developer", "flutter developer", "react native developer");
        family("data-analysis", "Data analysis", JobCategory.DATA_AI,
                "data analyst", "business intelligence", "bi analyst", "reporting analyst");
        family("data-science-ml", "Data science / ML", JobCategory.DATA_AI,
                "data scientist", "machine learning engineer", "ml engineer", "ai engineer");
        family("devops-cloud", "DevOps / Cloud", JobCategory.DEVOPS_IT,
                "devops engineer", "devops", "site reliability engineer", "sre", "cloud engineer",
                "system administrator", "sysadmin", "it support");
        family("design-ui-ux", "UI / UX design", JobCategory.DESIGN,
                "ui designer", "ux designer", "ui ux designer", "product designer", "graphic designer");
        family("product-project", "Product / project management", JobCategory.PRODUCT_PROJECT,
                "product manager", "product owner", "project manager", "scrum master");
        family("customer-support", "Customer support", JobCategory.CUSTOMER_SUPPORT,
                "customer support", "customer service", "support agent", "help desk", "service desk");
        family("marketing-sales", "Marketing / sales", JobCategory.MARKETING_SALES,
                "marketing", "digital marketing", "sales representative", "sales executive", "content writer",
                "social media");
        family("finance-hr-admin", "Finance / HR / admin", JobCategory.FINANCE_HR_ADMIN,
                "accountant", "finance", "human resources", "recruiter", "office administrator");
    }

    private RoleRegistry() {
    }

    private static void family(String id, String display, JobCategory category, String... phrases) {
        List<String> normalised = new ArrayList<>();
        for (String p : phrases) normalised.add(words(p));
        FAMILIES.put(id, new Family(id, display, category, normalised));
    }

    static String words(String s) {
        return NON_WORD.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    /** Role families whose title phrases occur (as whole words) in the text. Order follows the registry. */
    public static List<String> familiesFor(String text) {
        if (text == null || text.isBlank()) return List.of();
        String haystack = " " + words(text) + " ";
        List<String> out = new ArrayList<>();
        for (Family f : FAMILIES.values()) {
            for (String phrase : f.phrases()) {
                if (haystack.contains(" " + phrase + " ")) {
                    out.add(f.id());
                    break;
                }
            }
        }
        return out;
    }

    public static Optional<Family> family(String id) {
        return Optional.ofNullable(FAMILIES.get(id));
    }

    /** Category of the first matching family, or OTHER. */
    public static JobCategory categoryFor(List<String> familyIds) {
        for (String id : familyIds) {
            Family f = FAMILIES.get(id);
            if (f != null) return f.category();
        }
        return JobCategory.OTHER;
    }
}
