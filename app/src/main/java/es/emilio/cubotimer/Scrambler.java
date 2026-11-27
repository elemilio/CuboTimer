package es.emilio.cubotimer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Scrambler {
    static final String[] PUZZLES = {
            "2x2", "3x3", "4x4", "5x5", "6x6", "7x7",
            "3x3 OH", "3x3 BLD", "Pyraminx", "Skewb", "Megaminx"
    };

    private static final String[] SUFFIX = {"", "'", "2"};

    private Scrambler() {
    }

    static String scramble(String puzzle, Random r) {
        switch (puzzle) {
            case "2x2": return nxn(2, 11, r);
            case "4x4": return nxn(4, 40, r);
            case "5x5": return nxn(5, 60, r);
            case "6x6": return nxn(6, 80, r);
            case "7x7": return nxn(7, 100, r);
            case "Pyraminx": return pyraminx(r);
            case "Skewb": return skewb(r);
            case "Megaminx": return megaminx(r);
            default: return nxn(3, 20, r);
        }
    }

    static float textSize(String puzzle) {
        switch (puzzle) {
            case "2x2": case "3x3": case "3x3 OH": case "3x3 BLD":
            case "Pyraminx": case "Skewb":
                return 20f;
            case "4x4": return 17f;
            case "5x5": return 15f;
            default: return 13f;
        }
    }

    private static String nxn(int n, int len, Random r) {
        String[] faces = n == 2 ? new String[]{"R", "U", "F"} : new String[]{"U", "D", "R", "L", "F", "B"};
        int[] axis = n == 2 ? new int[]{0, 1, 2} : new int[]{0, 0, 1, 1, 2, 2};
        int maxDepth = n <= 3 ? 1 : n / 2;
        List<int[]> run = new ArrayList<>();
        int curAxis = -1;
        StringBuilder sb = new StringBuilder();
        int count = 0;
        while (count < len) {
            int f = r.nextInt(faces.length);
            int d = 1 + r.nextInt(maxDepth);
            if (axis[f] == curAxis) {
                boolean dup = false;
                for (int[] m : run) if (m[0] == f && m[1] == d) { dup = true; break; }
                if (dup) continue;
            } else {
                run.clear();
                curAxis = axis[f];
            }
            run.add(new int[]{f, d});
            if (sb.length() > 0) sb.append(' ');
            if (d >= 3) sb.append(d);
            sb.append(faces[f]);
            if (d >= 2) sb.append('w');
            sb.append(SUFFIX[r.nextInt(3)]);
            count++;
        }
        return sb.toString();
    }

    private static String pyraminx(Random r) {
        String[] m = {"U", "L", "R", "B"};
        StringBuilder sb = new StringBuilder();
        int last = -1;
        for (int i = 0; i < 10; ) {
            int f = r.nextInt(4);
            if (f == last) continue;
            last = f;
            if (sb.length() > 0) sb.append(' ');
            sb.append(m[f]).append(r.nextBoolean() ? "" : "'");
            i++;
        }
        String[] tips = {"u", "l", "r", "b"};
        for (String t : tips) {
            int k = r.nextInt(3);
            if (k == 0) continue;
            sb.append(' ').append(t).append(k == 1 ? "" : "'");
        }
        return sb.toString();
    }

    private static String skewb(Random r) {
        String[] m = {"R", "U", "L", "B"};
        StringBuilder sb = new StringBuilder();
        int last = -1;
        for (int i = 0; i < 9; ) {
            int f = r.nextInt(4);
            if (f == last) continue;
            last = f;
            if (sb.length() > 0) sb.append(' ');
            sb.append(m[f]).append(r.nextBoolean() ? "" : "'");
            i++;
        }
        return sb.toString();
    }

    private static String megaminx(Random r) {
        StringBuilder sb = new StringBuilder();
        for (int line = 0; line < 7; line++) {
            if (line > 0) sb.append('\n');
            for (int i = 0; i < 5; i++) {
                sb.append("R").append(r.nextBoolean() ? "++" : "--").append(' ');
                sb.append("D").append(r.nextBoolean() ? "++" : "--").append(' ');
            }
            sb.append(r.nextBoolean() ? "U" : "U'");
        }
        return sb.toString();
    }
}
