package mx.medicamentos.control;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Guarda medicamentos y registros de tomas en el teléfono (sin internet). */
public class Store {

    public static final String TOMADO = "TOMADO";
    public static final String OMITIDO = "OMITIDO";

    public static class Med {
        public long id;
        public String name = "";
        public String dose = "";
        public String notes = "";
        public List<String> times = new ArrayList<>();
        public boolean active = true;
    }

    public static class Entry {
        public long medId;
        public String medName = "";
        public String dose = "";
        public long scheduled;
        public String status = TOMADO;
        public String reason = "";
        public long recorded;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("datos", Context.MODE_PRIVATE);
    }

    // ---------- Medicamentos ----------

    public static List<Med> meds(Context c) {
        List<Med> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("meds", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Med m = new Med();
                m.id = o.getLong("id");
                m.name = o.optString("name", "");
                m.dose = o.optString("dose", "");
                m.notes = o.optString("notes", "");
                m.active = o.optBoolean("active", true);
                JSONArray t = o.optJSONArray("times");
                if (t != null) for (int j = 0; j < t.length(); j++) m.times.add(t.getString(j));
                Collections.sort(m.times);
                out.add(m);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void saveMeds(Context c, List<Med> list) {
        JSONArray a = new JSONArray();
        try {
            for (Med m : list) {
                JSONObject o = new JSONObject();
                o.put("id", m.id);
                o.put("name", m.name);
                o.put("dose", m.dose);
                o.put("notes", m.notes);
                o.put("active", m.active);
                JSONArray t = new JSONArray();
                for (String s : m.times) t.put(s);
                o.put("times", t);
                a.put(o);
            }
        } catch (Exception ignored) { }
        prefs(c).edit().putString("meds", a.toString()).apply();
    }

    public static Med med(Context c, long id) {
        for (Med m : meds(c)) if (m.id == id) return m;
        return null;
    }

    // ---------- Registros ----------

    public static List<Entry> entries(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("log", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.medId = o.getLong("m");
                e.medName = o.optString("n", "");
                e.dose = o.optString("d", "");
                e.scheduled = o.getLong("s");
                e.status = o.optString("st", TOMADO);
                e.reason = o.optString("r", "");
                e.recorded = o.optLong("rec", e.scheduled);
                out.add(e);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void saveEntries(Context c, List<Entry> list) {
        // Conserva los 3000 registros más recientes.
        int from = Math.max(0, list.size() - 3000);
        JSONArray a = new JSONArray();
        try {
            for (int i = from; i < list.size(); i++) {
                Entry e = list.get(i);
                JSONObject o = new JSONObject();
                o.put("m", e.medId);
                o.put("n", e.medName);
                o.put("d", e.dose);
                o.put("s", e.scheduled);
                o.put("st", e.status);
                o.put("r", e.reason);
                o.put("rec", e.recorded);
                a.put(o);
            }
        } catch (Exception ignored) { }
        prefs(c).edit().putString("log", a.toString()).commit();
    }

    public static Entry find(List<Entry> list, long medId, long scheduled) {
        for (Entry e : list) if (e.medId == medId && e.scheduled == scheduled) return e;
        return null;
    }

    /** Registra (o corrige) si se tomó una dosis programada. */
    public static void record(Context c, Med m, long scheduled, String status, String reason) {
        List<Entry> list = entries(c);
        Entry old = find(list, m.id, scheduled);
        if (old != null) list.remove(old);
        Entry e = new Entry();
        e.medId = m.id;
        e.medName = m.name;
        e.dose = m.dose;
        e.scheduled = scheduled;
        e.status = status;
        e.reason = reason == null ? "" : reason;
        e.recorded = System.currentTimeMillis();
        list.add(e);
        saveEntries(c, list);
        Caregiver.onRecorded(c, m, scheduled, status, e.reason);
    }

    // ---------- Ajustes ----------

    public static String patient(Context c) {
        return prefs(c).getString("paciente", "");
    }

    public static void setPatient(Context c, String name) {
        prefs(c).edit().putString("paciente", name).apply();
    }
}
