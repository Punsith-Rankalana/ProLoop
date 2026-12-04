package com.jobplatform.matching;

import java.time.YearMonth;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the free-text "duration" of a work-history entry into whole months. Understands "2 years 3 months", "18 months",
 * "1.5 yrs", "Jan 2022 - Mar 2024", "2021 - 2023" and "2022 - Present". Anything else gives empty: that is MISSING
 * evidence, never a guess.
 */
public final class DurationParser {

    private static final String MON = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?";
    private static final Pattern RANGE = Pattern.compile(
            "(?:" + MON + "\\s+)?(\\d{4})\\s*(?:-|\\u2013|\\u2014|to)\\s*(?:(?:" + MON + "\\s+)?(\\d{4})|(present|now|current|ongoing|today))",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern YEARS = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?|y)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MONTHS = Pattern.compile("(\\d+)\\s*(?:months?|mos?)\\b", Pattern.CASE_INSENSITIVE);
    private static final String MONTH_NAMES = "janfebmaraprmayjunjulaugsepoctnovdec";

    private DurationParser() {
    }

    public static OptionalInt months(String text, YearMonth now) {
        if (text == null || text.isBlank()) return OptionalInt.empty();

        Matcher r = RANGE.matcher(text);
        if (r.find()) {
            int startYear = Integer.parseInt(r.group(2));
            int startMonth = monthNumber(r.group(1), 1);
            YearMonth start = YearMonth.of(startYear, startMonth);
            YearMonth end;
            if (r.group(5) != null) {
                end = now;
            } else {
                int endYear = Integer.parseInt(r.group(4));
                int endMonth = monthNumber(r.group(3), r.group(1) != null ? startMonth : 1);
                end = YearMonth.of(endYear, endMonth);
            }
            int diff = (end.getYear() - start.getYear()) * 12 + (end.getMonthValue() - start.getMonthValue());
            return diff >= 0 ? OptionalInt.of(diff) : OptionalInt.empty();
        }

        double total = 0;
        boolean found = false;
        Matcher y = YEARS.matcher(text);
        while (y.find()) {
            total += Double.parseDouble(y.group(1)) * 12;
            found = true;
        }
        Matcher m = MONTHS.matcher(text);
        while (m.find()) {
            total += Integer.parseInt(m.group(1));
            found = true;
        }
        return found ? OptionalInt.of((int) Math.round(total)) : OptionalInt.empty();
    }

    private static int monthNumber(String name, int fallback) {
        if (name == null) return fallback;
        int i = MONTH_NAMES.indexOf(name.toLowerCase(Locale.ROOT).substring(0, 3));
        return i < 0 ? fallback : i / 3 + 1;
    }
}
