package com.jobplatform.matching;

import java.util.*;
import java.util.function.Function;

/** Merges several ranked lists fairly (first of each, then second of each...), without duplicates, up to a limit. */
public final class RoundRobin {

    private RoundRobin() {
    }

    public static <T> List<T> merge(List<List<T>> lists, int limit, Function<T, String> idOf) {
        List<T> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int longest = lists.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < longest && out.size() < limit; i++) {
            for (List<T> l : lists) {
                if (i < l.size() && out.size() < limit && seen.add(idOf.apply(l.get(i)))) {
                    out.add(l.get(i));
                }
            }
        }
        return out;
    }
}
