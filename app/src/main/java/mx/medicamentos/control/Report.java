package mx.medicamentos.control;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Informe de las tomas en un periodo (normalmente las últimas 24 horas). */
public class Report {

    private static final Locale ES = new Locale("es", "MX");

    private static class Row {
        long at;
        String line;
    }

    /** Informe del paciente de este teléfono. */
    public static String build(Context c, long from, long to) {
        return build(Store.meds(c), Store.entries(c), Store.patient(c), from, to, System.currentTimeMillis());
    }

    /**
     * Arma el informe. "now" es el momento hasta el que hay datos confiables
     * (para el cuidador: la última vez que recibió datos del paciente).
     */
    public static String build(List<Store.Med> meds, List<Store.Entry> log, String patient,
                               long from, long to, long now) {
        List<Row> rows = new ArrayList<>();
        int ok = 0, missed = 0, none = 0;
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(to);
        for (int d = 0; d < 2; d++) {
            for (Store.Med m : meds) {
                if (!m.active) continue;
                for (String t : m.times) {
                    long at = Scheduler.at(t, day);
                    if (at < from || at >= to || at > now || at < m.id - 60000) continue;
                    Store.Entry e = Store.find(log, m.id, at);
                    Row r = new Row();
                    r.at = at;
                    String med = m.name + (m.dose.isEmpty() ? "" : " " + m.dose);
                    if (e == null) {
                        none++;
                        r.line = "? " + t + " " + med + " — sin registrar";
                    } else if (Store.TOMADO.equals(e.status)) {
                        ok++;
                        r.line = "✓ " + t + " " + med + " — tomado (" + Scheduler.hhmm(e.recorded) + ")";
                    } else {
                        missed++;
                        r.line = "✗ " + t + " " + med + " — NO tomado: " + e.reason;
                    }
                    rows.add(r);
                }
            }
            day.add(Calendar.DAY_OF_YEAR, -1);
        }
        Collections.sort(rows, (a, b) -> Long.compare(a.at, b.at));

        int total = ok + missed + none;
        SimpleDateFormat f = new SimpleDateFormat("EEEE d 'de' MMMM, HH:mm", ES);
        StringBuilder sb = new StringBuilder();
        sb.append("INFORME DIARIO · Mis Medicamentos\n");
        if (patient != null && !patient.isEmpty()) sb.append("Paciente: ").append(patient).append("\n");
        sb.append("Periodo: últimas 24 h al ").append(f.format(new Date(Math.min(to, now)))).append("\n");
        if (total == 0) {
            sb.append("\nNo hubo tomas programadas en este periodo.");
            return sb.toString();
        }
        sb.append("Apego: ").append(Math.round(ok * 100f / total)).append("% (")
                .append(ok).append(" de ").append(total).append(" tomas)\n");
        sb.append("Tomadas: ").append(ok).append(" · No tomadas: ").append(missed)
                .append(" · Sin registrar: ").append(none).append("\n\n");
        for (Row r : rows) sb.append(r.line).append("\n");
        return sb.toString().trim();
    }

    // ---------- Informes guardados (en el teléfono del cuidador) ----------

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("informes", Context.MODE_PRIVATE);
    }

    public static void save(Context c, long at, String text) {
        try {
            JSONArray a = new JSONArray(p(c).getString("lista", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", at);
            o.put("x", text);
            a.put(o);
            JSONArray out = new JSONArray();
            for (int i = Math.max(0, a.length() - 90); i < a.length(); i++) out.put(a.get(i));
            p(c).edit().putString("lista", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Informes guardados, del más reciente al más antiguo: {fecha, texto}. */
    public static List<String[]> saved(Context c) {
        List<String[]> out = new ArrayList<>();
        SimpleDateFormat f = new SimpleDateFormat("EEE d MMM, HH:mm", ES);
        try {
            JSONArray a = new JSONArray(p(c).getString("lista", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.getJSONObject(i);
                out.add(new String[]{f.format(new Date(o.getLong("t"))), o.optString("x")});
            }
        } catch (Exception ignored) { }
        return out;
    }
}
