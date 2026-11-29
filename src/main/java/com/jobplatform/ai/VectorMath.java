package com.jobplatform.ai;

/** Small vector helpers for similarity search. */
public final class VectorMath {

    private VectorMath() {
    }

    public static double dot(double[] a, double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    public static double norm(double[] v) {
        return Math.sqrt(dot(v, v));
    }

    /** Returns a unit-length copy. A zero vector is returned unchanged (as a copy). */
    public static double[] normalize(double[] v) {
        double length = norm(v);
        double[] copy = new double[v.length];
        if (length == 0.0) {
            return copy;
        }
        for (int i = 0; i < v.length; i++) {
            copy[i] = v[i] / length;
        }
        return copy;
    }

    /**
     * Cosine similarity, -1 to 1. Returns 0 if either vector is missing, empty,
     * has a different length, or has zero length.
     */
    public static double cosine(double[] a, double[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double na = norm(a);
        double nb = norm(b);
        if (na == 0.0 || nb == 0.0) {
            return 0.0;
        }
        return dot(a, b) / (na * nb);
    }

    /**
     * Keeps the first {@code dims} values, then rescales to unit length.
     * This is the correct way to shorten Matryoshka-style embeddings, and it also
     * protects us if the API ignores the requested output size.
     */
    public static double[] truncateAndNormalize(double[] v, int dims) {
        if (dims > 0 && v.length > dims) {
            double[] cut = new double[dims];
            System.arraycopy(v, 0, cut, 0, dims);
            return normalize(cut);
        }
        return normalize(v);
    }
}
