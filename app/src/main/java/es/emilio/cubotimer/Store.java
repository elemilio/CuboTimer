package es.emilio.cubotimer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

final class Store {
    private final SharedPreferences p;

    Store(Context c) {
        p = c.getSharedPreferences("cubotimer", Context.MODE_PRIVATE);
    }

    List<Solve> load(String puzzle) {
        List<Solve> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("s_" + puzzle, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Solve.fromJson(a.getJSONObject(i)));
        } catch (JSONException ignored) {
        }
        return out;
    }

    void save(String puzzle, List<Solve> l) {
        JSONArray a = new JSONArray();
        for (Solve s : l) a.put(s.toJson());
        p.edit().putString("s_" + puzzle, a.toString()).apply();
    }

    boolean flag(String k, boolean def) {
        return p.getBoolean(k, def);
    }

    void setFlag(String k, boolean v) {
        p.edit().putBoolean(k, v).apply();
    }

    String str(String k, String def) {
        return p.getString(k, def);
    }

    void setStr(String k, String v) {
        p.edit().putString(k, v).apply();
    }
}
