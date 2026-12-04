package mx.medicamentos.control;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.telephony.SmsManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Datos del cuidador y envío de avisos (SMS automático y WhatsApp a un toque). */
public class Caregiver {

    public static final String CHANNEL = "avisos_cuidador_v1";
    private static final Locale ES = new Locale("es", "MX");

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cuidador", Context.MODE_PRIVATE);
    }

    // ---------- Ajustes ----------
    public static String name(Context c) { return p(c).getString("nombre", ""); }
    public static String phone(Context c) { return p(c).getString("tel", ""); }
    /** Minutos de espera antes de avisar si no se registra la toma (0 = no avisar). */
    public static int delay(Context c) { return p(c).getInt("espera", 30); }
    public static boolean onMissed(Context c) { return p(c).getBoolean("avisarOmitida", true); }
    public static boolean smsOn(Context c) { return p(c).getBoolean("sms", true); }
    public static boolean reportOn(Context c) { return p(c).getBoolean("informe", true); }
    public static String reportTime(Context c) { return p(c).getString("informeHora", "21:00"); }
    public static boolean reportSms(Context c) { return p(c).getBoolean("informeSms", true); }

    public static void set(Context c, String key, Object v) {
        SharedPreferences.Editor e = p(c).edit();
        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
        else if (v instanceof Integer) e.putInt(key, (Integer) v);
        else e.putString(key, String.valueOf(v));
        e.apply();
    }

    public static boolean configured(Context c) {
        return digits(phone(c)).length() >= 10;
    }

    public static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    /** Número en formato internacional para WhatsApp (México = 52 + 10 dígitos). */
    public static String waNumber(Context c) {
        String d = digits(phone(c));
        if (d.length() == 10) d = "52" + d;
        return d;
    }

    public static boolean canSms(Context c) {
        return c.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    // ---------- Envío ----------

    /** Envía un SMS al cuidador. Devuelve true si se pudo enviar. */
    public static boolean sendSms(Context c, String text) {
        if (!configured(c) || !canSms(c)) return false;
        try {
            SmsManager sm = Build.VERSION.SDK_INT >= 31
                    ? c.getSystemService(SmsManager.class) : SmsManager.getDefault();
            ArrayList<String> parts = sm.divideMessage(text);
            sm.sendMultipartTextMessage(phone(c).replaceAll("[^0-9+]", ""), null, parts, null, null);
            log(c, "SMS enviado", text);
            return true;
        } catch (Exception e) {
            log(c, "No se pudo enviar SMS", text);
            return false;
        }
    }

    /** Intent que abre WhatsApp con el chat del cuidador y el mensaje ya escrito. */
    public static Intent whatsapp(Context c, String text) {
        String n = waNumber(c);
        String url = "https://wa.me/" + (n.isEmpty() ? "" : n) + "?text=" + Uri.encode(text);
        return new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Aviso al cuidador: SMS automático (si está activo) + notificación con botón de WhatsApp. */
    public static void alert(Context c, String title, String text, int notifId) {
        boolean sent = smsOn(c) && sendSms(c, text);
        if (!sent && smsOn(c) && configured(c)) log(c, "Aviso pendiente (sin permiso de SMS)", text);
        notifyLocal(c, title, (sent ? "Se avisó por SMS a " + who(c) + ". " : "") + text, text, notifId);
    }

    public static String who(Context c) {
        String n = name(c);
        return n.isEmpty() ? "tu cuidador" : n;
    }

    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Avisos al cuidador e informes",
                NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(ch);
    }

    /** Notificación en este teléfono con botón para mandar el mismo mensaje por WhatsApp. */
    public static void notifyLocal(Context c, String title, String body, String waText, int id) {
        ensureChannel(c);
        PendingIntent open = PendingIntent.getActivity(c, id, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setColor(0xFF006657);
        if (configured(c)) {
            PendingIntent wa = PendingIntent.getActivity(c, id + 1, whatsapp(c, waText),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(null, "Enviar por WhatsApp", wa).build());
        }
        try {
            c.getSystemService(NotificationManager.class).notify(id, b.build());
        } catch (SecurityException ignored) { }
    }

    // ---------- Eventos ----------

    /** Se llama cuando el paciente marca "No lo tomé". */
    public static void onRecorded(Context c, Store.Med m, long scheduled, String status, String reason) {
        if (!Store.OMITIDO.equals(status) || !onMissed(c) || !configured(c)) return;
        String patient = Store.patient(c);
        String text = (patient.isEmpty() ? "El paciente" : patient) + " indicó que NO tomó "
                + m.name + (m.dose.isEmpty() ? "" : " " + m.dose) + " de las " + Scheduler.hhmm(scheduled)
                + ". Motivo: " + reason + ". (Mis Medicamentos)";
        alert(c, "Aviso a " + who(c), text, 7000000 + Notifier.id(scheduled) % 1000000);
    }

    /** Revisión X minutos después de la alarma: avisa si quedó sin registrar. */
    public static void onCheck(Context c, long at) {
        if (!configured(c)) return;
        List<Store.Med> pending = Scheduler.pendingAt(c, at);
        if (pending.isEmpty()) return;
        StringBuilder names = new StringBuilder();
        for (Store.Med m : pending) {
            if (names.length() > 0) names.append(", ");
            names.append(m.name);
            if (!m.dose.isEmpty()) names.append(" ").append(m.dose);
        }
        String patient = Store.patient(c);
        String text = (patient.isEmpty() ? "El paciente" : patient) + " no ha confirmado la toma de "
                + names + " programada a las " + Scheduler.hhmm(at) + " (" + delay(c)
                + " min sin respuesta). (Mis Medicamentos)";
        alert(c, "Toma sin confirmar", text, 8000000 + Notifier.id(at) % 1000000);
    }

    // ---------- Bitácora de avisos ----------

    public static void log(Context c, String kind, String text) {
        try {
            JSONArray a = new JSONArray(p(c).getString("bitacora", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("k", kind);
            o.put("x", text);
            a.put(o);
            JSONArray out = new JSONArray();
            for (int i = Math.max(0, a.length() - 30); i < a.length(); i++) out.put(a.get(i));
            p(c).edit().putString("bitacora", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static List<String[]> logs(Context c) {
        List<String[]> out = new ArrayList<>();
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", ES);
        try {
            JSONArray a = new JSONArray(p(c).getString("bitacora", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.getJSONObject(i);
                out.add(new String[]{f.format(new Date(o.getLong("t"))) + " · " + o.optString("k"), o.optString("x")});
            }
        } catch (Exception ignored) { }
        return out;
    }
}
