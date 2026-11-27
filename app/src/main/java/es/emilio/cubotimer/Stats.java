package es.emilio.cubotimer;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class Stats {
    static final long NONE = -1;
    static final long DNF = Long.MAX_VALUE;

    private Stats() {
    }

    static String fmt(long ms) {
        if (ms == NONE) return "–";
        if (ms == DNF) return "DNF";
        long cs = ms / 10;
        long m = cs / 6000;
        long s = (cs / 100) % 60;
        long c = cs % 100;
        if (m > 0) return String.format(Locale.US, "%d:%02d.%02d", m, s, c);
        return String.format(Locale.US, "%d.%02d", s, c);
    }

    /** Media WCA de los n tiempos que terminan en end (exclusivo). */
    static long avgEndingAt(List<Solve> l, int end, int n) {
        if (end < n || n <= 0) return NONE;
        long[] v = new long[n];
        for (int i = 0; i < n; i++) v[i] = l.get(end - n + i).value();
        Arrays.sort(v);
        int trim = n >= 5 ? (int) Math.ceil(n * 0.05) : 0;
        if (v[n - 1 - trim] == DNF) return DNF;
        long sum = 0;
        for (int i = trim; i < n - trim; i++) sum += v[i];
        return Math.round(sum / (double) (n - 2 * trim));
    }

    static long current(List<Solve> l, int n) {
        return avgEndingAt(l, l.size(), n);
    }

    static long best(List<Solve> l, int n) {
        long b = NONE;
        for (int end = n; end <= l.size(); end++) {
            long a = avgEndingAt(l, end, n);
            if (a != NONE && (b == NONE || a < b)) b = a;
        }
        return b;
    }

    static long bestSingle(List<Solve> l) {
        long b = NONE;
        for (Solve s : l) {
            long v = s.value();
            if (b == NONE || v < b) b = v;
        }
        return b;
    }

    static long mean(List<Solve> l) {
        long sum = 0;
        int n = 0;
        for (Solve s : l) {
            if (s.penalty == Solve.DNF) continue;
            sum += s.value();
            n++;
        }
        return n == 0 ? NONE : Math.round(sum / (double) n);
    }
}
