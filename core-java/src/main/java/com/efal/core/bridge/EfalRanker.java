package com.efal.core.bridge;

/**
 * Single ranking entry point. Uses the Rust batch scorer when libefal_rust is
 * loaded; otherwise runs the same formula in Java so scores never disagree.
 */
public final class EfalRanker {
    private EfalRanker() {}

    public static double rankOne(
            long likes,
            long comments,
            long shares,
            double watchRatio,
            boolean verified,
            long ageSeconds,
            double affinity
    ) {
        if (EfalNativeBridge.isRustReady()) {
            return EfalNativeBridge.computeRustRankScore(
                    likes, comments, shares, watchRatio, verified, ageSeconds, affinity);
        }
        return javaFallback(likes, comments, shares, watchRatio, verified, ageSeconds, affinity);
    }

    public static double[] rankBatch(
            long[] likes,
            long[] comments,
            long[] shares,
            double[] watchRatio,
            boolean[] verified,
            long[] ageSeconds,
            double[] affinity
    ) {
        int n = likes.length;
        if (comments.length != n || shares.length != n || watchRatio.length != n
                || verified.length != n || ageSeconds.length != n || affinity.length != n) {
            throw new IllegalArgumentException("rankBatch: all arrays must have the same length");
        }
        double[] out = new double[n];
        if (n == 0) return out;

        if (EfalNativeBridge.isRustReady()) {
            EfalNativeBridge.computeRustRankScoresBatch(
                    likes, comments, shares, watchRatio, verified, ageSeconds, affinity, out);
            return out;
        }
        for (int i = 0; i < n; i++) {
            out[i] = javaFallback(likes[i], comments[i], shares[i], watchRatio[i],
                    verified[i], ageSeconds[i], affinity[i]);
        }
        return out;
    }

    /** Mirrors core-rust/src/ranking.rs exactly. */
    static double javaFallback(
            long likes,
            long comments,
            long shares,
            double watchRatio,
            boolean verified,
            long ageSeconds,
            double affinity
    ) {
        double cleanWatch = Double.isFinite(watchRatio) ? clamp(watchRatio, 0.0, 1.0) : 0.0;
        double cleanAffinity = Double.isFinite(affinity) ? clamp(affinity, 0.25, 4.0) : 1.0;

        double velocity = Math.max(0, likes)
                + Math.max(0, comments) * 3.2
                + Math.max(0, shares) * 4.5;
        double watchMult = 1.0 + cleanWatch * 0.70;
        double verifiedMult = verified ? 1.15 : 1.0;
        double ageHours = Math.max(0, ageSeconds) / 3600.0;
        double gravity = 1.0 / Math.pow(1.0 + ageHours, 1.45);

        double score = velocity * watchMult * verifiedMult * cleanAffinity * gravity;
        return (Double.isFinite(score) && score >= 0.0) ? score : 0.0;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
