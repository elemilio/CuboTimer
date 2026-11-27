package es.emilio.cubotimer;

import org.json.JSONException;
import org.json.JSONObject;

final class Solve {
    static final int OK = 0, PLUS2 = 1, DNF = 2;

    long ms;
    int penalty;
    final long date;
    final String scramble;

    Solve(long ms, int penalty, long date, String scramble) {
        this.ms = ms;
        this.penalty = penalty;
        this.date = date;
        this.scramble = scramble;
    }

    /** Tiempo efectivo para estadísticas (DNF = infinito). */
    long value() {
        if (penalty == DNF) return Stats.DNF;
        return penalty == PLUS2 ? ms + 2000 : ms;
    }

    String display() {
        if (penalty == DNF) return "DNF";
        String t = Stats.fmt(value());
        return penalty == PLUS2 ? t + "+" : t;
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("t", ms);
            o.put("p", penalty);
            o.put("d", date);
            o.put("s", scramble);
        } catch (JSONException ignored) {
        }
        return o;
    }

    static Solve fromJson(JSONObject o) {
        return new Solve(o.optLong("t"), o.optInt("p"), o.optLong("d"), o.optString("s", ""));
    }
}
