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

/** Informe de las últimas 24 horas. */
public class Report {

    private static final Locale ES = new Locale("es", "MX");

    private static class Row {
        long at;
        String line;
    }

    /** Arma el informe de las tomas programadas entre from y to. */
    public static String build(Context c, long from, long to) {
        List<Store.Entry> log = Store.entries(c);
        List<Row> rows = new ArrayList<>();
        int ok = 0, missed = 0, none = 0;
        long now = System.currentTimeMillis();

        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(to);
        for (int d = 0; d < 2; d++) {
            for (Store.Med m : Store.meds(c)) {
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
        String patient = Store.patient(c);
        SimpleDateFormat f = new SimpleDateFormat("EEEE d 'de' MMMM, HH:mm", ES);
        StringBuilder sb = new StringBuilder();
        sb.append("INFORME DIARIO · Mis Medicamentos\n");
        if (!patient.isEmpty()) sb.append("Paciente: ").append(patient).append("\n");
        sb.append("Periodo: últimas 24 h al ").append(f.format(new Date(to))).append("\n");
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

    /** Se ejecuta una vez al día a la hora configurada. */
    public static void runDaily(Context c, long at) {
        String text = build(c, at - 24L * 3600 * 1000, at + 60000);
        save(c, at, text);
        boolean sent = Caregiver.reportSms(c) && Caregiver.smsOn(c) && Caregiver.sendSms(c, text);
        String body = (sent ? "Enviado por SMS a " + Caregiver.who(c) + ".\n\n" : "") + text;
        Caregiver.notifyLocal(c, "Informe diario listo", body, text, 6000000 + Notifier.id(at) % 1000000);
    }

    // ---------- Informes guardados ----------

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
            for (int i = Math.max(0, a.length() - 60); i < a.length(); i++) out.put(a.get(i));
            p(c).edit().putString("lista", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Lista de informes guardados, del más reciente al más antiguo: {fecha, texto}. */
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
