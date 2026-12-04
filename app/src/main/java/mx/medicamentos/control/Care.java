package mx.medicamentos.control;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Lado del CUIDADOR: pacientes vinculados, sincronización, avisos e informes. */
public class Care {

    public static final String CHANNEL = "avisos_cuidador_v2";
    private static final long H = 3600L * 1000;

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cuidador2", Context.MODE_PRIVATE);
    }

    // ---------- Ajustes del cuidador ----------
    public static String myId(Context c) {
        String id = p(c).getString("cid", "");
        if (id.isEmpty()) {
            id = UUID.randomUUID().toString();
            p(c).edit().putString("cid", id).apply();
        }
        return id;
    }
    public static String name(Context c) { return p(c).getString("nombre", ""); }
    public static String tel(Context c) { return p(c).getString("tel", ""); }
    public static int delay(Context c) { return p(c).getInt("espera", 30); }
    public static boolean reportOn(Context c) { return p(c).getBoolean("informe", true); }
    public static String reportTime(Context c) { return p(c).getString("informeHora", "21:00"); }

    public static void set(Context c, String key, Object v) {
        SharedPreferences.Editor e = p(c).edit();
        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
        else if (v instanceof Integer) e.putInt(key, (Integer) v);
        else e.putString(key, String.valueOf(v));
        e.apply();
    }

    // ---------- Pacientes ----------

    public static class Patient {
        public String pid = "", name = "", mac = "", token = "", phone = "", via = "";
        public long lastSync;
        public JSONObject data = new JSONObject();

        public List<Store.Med> meds() { return Store.medsFrom(data.optJSONArray("meds")); }
        public List<Store.Entry> log() { return Store.entriesFrom(data.optJSONArray("log")); }
        public long dataAt() { return data.optLong("at", 0); }
        public String label() { return name.isEmpty() ? "Paciente" : name; }
    }

    public static synchronized List<Patient> patients(Context c) {
        List<Patient> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("pacientes", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Patient pt = new Patient();
                pt.pid = o.optString("pid");
                pt.name = o.optString("name");
                pt.mac = o.optString("mac");
                pt.token = o.optString("token");
                pt.phone = o.optString("phone");
                pt.via = o.optString("via");
                pt.lastSync = o.optLong("last");
                JSONObject d = o.optJSONObject("data");
                if (d != null) pt.data = d;
                out.add(pt);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static synchronized void save(Context c, List<Patient> list) {
        JSONArray a = new JSONArray();
        try {
            for (Patient pt : list) {
                JSONObject o = new JSONObject();
                o.put("pid", pt.pid);
                o.put("name", pt.name);
                o.put("mac", pt.mac);
                o.put("token", pt.token);
                o.put("phone", pt.phone);
                o.put("via", pt.via);
                o.put("last", pt.lastSync);
                o.put("data", pt.data);
                a.put(o);
            }
        } catch (Exception ignored) { }
        p(c).edit().putString("pacientes", a.toString()).commit();
    }

    public static Patient find(List<Patient> list, String pid) {
        for (Patient pt : list) if (pt.pid.equals(pid)) return pt;
        return null;
    }

    public static synchronized void update(Context c, Patient changed) {
        List<Patient> list = patients(c);
        Patient old = find(list, changed.pid);
        if (old != null) list.set(list.indexOf(old), changed); else list.add(changed);
        save(c, list);
    }

    public static synchronized void remove(Context c, String pid) {
        List<Patient> list = patients(c);
        Patient old = find(list, pid);
        if (old != null) list.remove(old);
        save(c, list);
    }

    private static void apply(Context c, Patient pt, JSONObject data, String via) {
        pt.data = data;
        String n = data.optString("name");
        if (!n.isEmpty()) pt.name = n;
        pt.lastSync = System.currentTimeMillis();
        pt.via = via;
        update(c, pt);
        checkAlerts(c, pt);
    }

    // ---------- Bluetooth ----------

    /** Vincula por Bluetooth. Devuelve null si salió bien o el mensaje de error. Bloqueante. */
    public static String linkBt(Context c, BluetoothDevice dev, String code, String patientPhone) {
        try {
            JSONObject req = new JSONObject();
            req.put("t", "link");
            req.put("code", code);
            req.put("cid", myId(c));
            req.put("name", name(c));
            req.put("tel", tel(c));
            JSONObject r = Bt.request(c, dev, req);
            if (!r.optBoolean("ok")) return r.optString("error", "No se pudo vincular");
            JSONObject data = r.optJSONObject("data");
            if (data == null) return "Respuesta incompleta";
            List<Patient> list = patients(c);
            Patient pt = find(list, data.optString("pid"));
            if (pt == null) {
                pt = new Patient();
                pt.pid = data.optString("pid");
            }
            pt.mac = dev.getAddress();
            pt.token = r.optString("token");
            if (patientPhone != null && !patientPhone.isEmpty()) pt.phone = patientPhone;
            apply(c, pt, data, "Bluetooth");
            return null;
        } catch (SecurityException e) {
            return "Falta el permiso de Bluetooth";
        } catch (Exception e) {
            return "No se pudo conectar. Verifica que el celular del paciente esté cerca, con Bluetooth "
                    + "encendido y en la pantalla de vincular.";
        }
    }

    /** Actualiza por Bluetooth a todos los pacientes cercanos. Devuelve cuántos respondieron. Bloqueante. */
    public static int syncAll(Context c) {
        BluetoothAdapter ad = Bt.adapter(c);
        if (ad == null || !Bt.granted(c, true)) return 0;
        try { if (!ad.isEnabled()) return 0; } catch (SecurityException e) { return 0; }
        int ok = 0;
        for (Patient pt : patients(c)) {
            if (pt.mac.isEmpty() || pt.token.isEmpty()) continue;
            try {
                JSONObject req = new JSONObject();
                req.put("t", "sync");
                req.put("cid", myId(c));
                req.put("token", pt.token);
                req.put("name", name(c));
                req.put("tel", tel(c));
                JSONObject r = Bt.request(c, ad.getRemoteDevice(pt.mac), req);
                if (r.optBoolean("ok") && r.optJSONObject("data") != null) {
                    apply(c, pt, r.getJSONObject("data"), "Bluetooth");
                    ok++;
                } else if (r.optBoolean("revoked")) {
                    pt.token = "";
                    pt.via = "Acceso retirado por el paciente";
                    update(c, pt);
                }
            } catch (Exception ignored) { }
        }
        return ok;
    }

    // ---------- WhatsApp ----------

    /** Importa los datos de un mensaje de WhatsApp compartido. Devuelve el nombre del paciente o null. */
    public static String importText(Context c, String text) {
        JSONObject data = Wa.decode(text);
        if (data == null || data.optString("pid").isEmpty()) return null;
        List<Patient> list = patients(c);
        Patient pt = find(list, data.optString("pid"));
        if (pt == null) {
            pt = new Patient();
            pt.pid = data.optString("pid");
        } else if (pt.dataAt() > data.optLong("at")) {
            return pt.label(); // ya teníamos datos más recientes
        }
        apply(c, pt, data, "WhatsApp");
        return pt.label();
    }

    // ---------- Avisos ----------

    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Avisos de tus pacientes",
                NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    public static void notify(Context c, String title, String body, Intent action, String actionLabel, int id) {
        ensureChannel(c);
        PendingIntent open = PendingIntent.getActivity(c, id, new Intent(c, CaregiverActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setColor(0xFF006657);
        if (action != null) {
            PendingIntent pi = PendingIntent.getActivity(c, id + 1, action,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(null, actionLabel, pi).build());
        }
        try {
            c.getSystemService(NotificationManager.class).notify(id, b.build());
        } catch (SecurityException ignored) { }
    }

    private static int nid(String key) {
        return 9000000 + (key.hashCode() & 0x7fffff);
    }

    /** Revisa si hay tomas omitidas o sin confirmar que todavía no se avisaron. */
    public static synchronized void checkAlerts(Context c, Patient pt) {
        Set<String> sent = new HashSet<>(p(c).getStringSet("avisados", new HashSet<>()));
        long now = System.currentTimeMillis();
        long dataAt = pt.dataAt();
        List<Store.Entry> log = pt.log();
        List<Store.Med> meds = pt.meds();
        boolean changed = false;

        for (Store.Entry e : log) {
            if (!Store.OMITIDO.equals(e.status) || e.scheduled < now - 24 * H) continue;
            String key = "o|" + pt.pid + "|" + e.medId + "|" + e.scheduled;
            if (sent.contains(key)) continue;
            sent.add(key);
            changed = true;
            String med = e.medName + (e.dose.isEmpty() ? "" : " " + e.dose);
            Intent wa = pt.phone.isEmpty() ? null : Wa.toNumber(pt.phone,
                    "Hola, vi que no tomaste tu " + e.medName + " de las " + Scheduler.hhmm(e.scheduled) + ". ¿Todo bien?");
            notify(c, pt.label() + " no tomó su medicamento",
                    med + " de las " + Scheduler.hhmm(e.scheduled) + ". Motivo: " + e.reason,
                    wa, "Escribirle por WhatsApp", nid(key));
        }

        int delay = delay(c);
        if (delay > 0) {
            Calendar today = Calendar.getInstance();
            for (int d = 0; d < 2; d++) {
                for (Store.Med m : meds) {
                    if (!m.active) continue;
                    for (String t : m.times) {
                        long at = Scheduler.at(t, today);
                        if (at < m.id || at < now - 12 * H || at + delay * 60000L > dataAt) continue;
                        if (Store.find(log, m.id, at) != null) continue;
                        String key = "p|" + pt.pid + "|" + m.id + "|" + at;
                        if (sent.contains(key)) continue;
                        sent.add(key);
                        changed = true;
                        Intent wa = pt.phone.isEmpty() ? null : Wa.toNumber(pt.phone,
                                "Hola, ¿ya tomaste tu " + m.name + " de las " + t + "?");
                        notify(c, pt.label() + " no ha confirmado su toma",
                                m.name + (m.dose.isEmpty() ? "" : " " + m.dose) + " de las " + t
                                        + " sigue sin confirmarse después de " + delay + " min.",
                                wa, "Escribirle por WhatsApp", nid(key));
                    }
                }
                today.add(Calendar.DAY_OF_YEAR, -1);
            }
        }

        if (changed) {
            // Limpia avisos viejos para que la lista no crezca sin límite.
            Set<String> keep = new HashSet<>();
            for (String k : sent) {
                try {
                    long at = Long.parseLong(k.substring(k.lastIndexOf('|') + 1));
                    if (at > now - 72 * H) keep.add(k);
                } catch (Exception ignored) { }
            }
            p(c).edit().putStringSet("avisados", keep).apply();
        }
    }

    // ---------- Informe diario ----------

    public static String report(Patient pt, long at) {
        long dataAt = pt.dataAt();
        String txt = Report.build(pt.meds(), pt.log(), pt.label(), at - 24 * H, at + 60000, Math.max(dataAt, 1));
        if (dataAt > 0 && dataAt < at - 30 * 60000L) {
            txt += "\n\n(Datos recibidos hasta las " + Scheduler.hhmm(dataAt)
                    + "; las tomas posteriores aún no llegan a este teléfono.)";
        }
        return txt;
    }

    public static void dailyReport(Context c, long at) {
        for (Patient pt : patients(c)) {
            String txt = report(pt, at);
            Report.save(c, at, txt);
            notify(c, "Informe diario · " + pt.label(), txt, Wa.pick(txt), "Compartir por WhatsApp",
                    nid("informe|" + pt.pid));
        }
    }
}
