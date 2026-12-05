package com.jobplatform.chat;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;

import java.util.Locale;
import java.util.Map;

/** Turns the model's untrusted JSON (already parsed to a Map) into an Intent. Unknown values become "not mentioned". */
public final class IntentValidator {

    private IntentValidator() {
    }

    public static Intent fromMap(Map<String, Object> raw) {
        if (raw == null) return Intent.of(Intent.Kind.UNKNOWN);
        String name = text(raw.get("intent"));
        Sector sector = enumOf(Sector.class, raw.get("sector"));
        Intent.Kind kind = switch (name) {
            case "FIND_MATCHES", "FIND" -> Intent.Kind.FIND;
            case "FIND_INTERNSHIPS" -> {
                if (sector == null) sector = Sector.INTERNSHIP;
                yield Intent.Kind.FIND;
            }
            case "REFINE" -> Intent.Kind.REFINE;
            case "CHECK_FIT" -> Intent.Kind.CHECK_FIT;
            case "IMPROVE" -> Intent.Kind.IMPROVE;
            case "HELP", "OTHER" -> Intent.Kind.HELP;
            default -> Intent.Kind.UNKNOWN;
        };
        boolean fit = kind == Intent.Kind.CHECK_FIT || kind == Intent.Kind.IMPROVE;
        return new Intent(kind,
                fit ? null : sector,
                fit ? null : enumOf(EmploymentType.class, raw.get("employmentType")),
                fit ? null : enumOf(WorkMode.class, raw.get("workMode")),
                fit ? null : enumOf(JobCategory.class, raw.get("category")),
                !fit && Boolean.TRUE.equals(raw.get("clearFilters")),
                null);
    }

    private static String text(Object o) {
        return o instanceof String s ? s.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_') : "";
    }

    private static <E extends Enum<E>> E enumOf(Class<E> type, Object value) {
        String key = text(value);
        for (E e : type.getEnumConstants()) {
            if (e.name().equals(key)) return e;
        }
        return null;
    }
}
