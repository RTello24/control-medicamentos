package mx.medicamentos.control;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Lado del PACIENTE: cuidadores vinculados (guardados de forma interna, el paciente
 * no ve sus datos), código de vinculación y datos que se comparten.
 */
public class Link {

    public static final String CHANNEL = "cuidador_paciente_v1";
    private static final long DIA = 24L * 3600 * 1000;

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("vinculo", Context.MODE_PRIVATE);
    }

    private static JSONArray list(Context c) {
        try { return new JSONArray(p(c).getString("cuidadores", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private static void saveList(Context c, JSONArray a) {
        p(c).edit().putString("cuidadores", a.toString()).apply();
    }

    public static int count(Context c) { return list(c).length(); }

    public static boolean has(Context c) { return count(c) > 0; }

    public static void revokeAll(Context c) {
        saveList(c, new JSONArray());
        BtService.stop(c);
    }

    // ---------- Código de vinculación ----------

    public static String newCode(Context c) {
        String code = String.format(java.util.Locale.US, "%06d", new SecureRandom().nextInt(1000000));
        p(c).edit().putString("codigo", code).putLong("codigoExpira", System.currentTimeMillis() + 15 * 60000L).apply();
        return code;
    }

    private static boolean codeOk(Context c, String code) {
        String saved = p(c).getString("codigo", "");
        long exp = p(c).getLong("codigoExpira", 0);
        return !saved.isEmpty() && saved.equals(code) && System.currentTimeMillis() < exp;
    }

    public static boolean linking(Context c) {
        return System.currentTimeMillis() < p(c).getLong("codigoExpira", 0);
    }

    // ---------- Datos que recibe el cuidador ----------

    public static JSONObject data(Context c, int days) {
        JSONObject o = new JSONObject();
        try {
            o.put("pid", Store.patientId(c));
            o.put("name", Store.patient(c));
            o.put("meds", Store.medsArray(Store.meds(c)));
            o.put("log", Store.entriesArray(Store.entries(c), System.currentTimeMillis() - days * DIA));
            o.put("at", System.currentTimeMillis());
        } catch (Exception ignored) { }
        return o;
    }

    /** Atiende una petición Bluetooth del cuidador. */
    public static JSONObject handle(Context c, JSONObject req) {
        JSONObject r = new JSONObject();
        try {
            String type = req.optString("t");
            String cid = req.optString("cid");
            JSONArray a = list(c);
            if ("link".equals(type)) {
                if (!codeOk(c, req.optString("code"))) {
                    r.put("ok", false);
                    r.put("error", "El código no coincide o ya venció. Genera uno nuevo en el celular del paciente.");
                    return r;
                }
                String token = UUID.randomUUID().toString();
                JSONArray out = new JSONArray();
                for (int i = 0; i < a.length(); i++) {
                    if (!cid.equals(a.getJSONObject(i).optString("cid"))) out.put(a.get(i));
                }
                JSONObject cg = new JSONObject();
                cg.put("cid", cid);
                cg.put("name", req.optString("name"));
                cg.put("tel", req.optString("tel"));
                cg.put("token", token);
                out.put(cg);
                saveList(c, out);
                p(c).edit().putLong("codigoExpira", 0).apply();
                r.put("ok", true);
                r.put("token", token);
                r.put("data", data(c, 30));
                return r;
            }
            if ("sync".equals(type)) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject cg = a.getJSONObject(i);
                    if (cid.equals(cg.optString("cid")) && cg.optString("token").equals(req.optString("token"))) {
                        // El cuidador puede actualizar su nombre o WhatsApp.
                        if (!req.optString("tel").isEmpty()) cg.put("tel", req.optString("tel"));
                        if (!req.optString("name").isEmpty()) cg.put("name", req.optString("name"));
                        saveList(c, a);
                        r.put("ok", true);
                        r.put("data", data(c, 30));
                        return r;
                    }
                }
                r.put("ok", false);
                r.put("error", "Este cuidador ya no tiene acceso. Vuelve a vincularlo.");
                r.put("revoked", true);
                return r;
            }
            r.put("ok", false);
            r.put("error", "Petición desconocida");
        } catch (Exception e) {
            try { r.put("ok", false); r.put("error", "Error"); } catch (Exception ignored) { }
        }
        return r;
    }

    // ---------- WhatsApp a un toque hacia el cuidador ----------

    private static List<String> phones(Context c) {
        List<String> out = new ArrayList<>();
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) {
            String t = a.optJSONObject(i) == null ? "" : a.optJSONObject(i).optString("tel");
            if (Wa.intl(t).length() >= 12) out.add(t);
        }
        return out;
    }

    /** Intent de WhatsApp con el aviso y los datos para la app del cuidador. */
    public static Intent whatsapp(Context c, String readable) {
        String text = Wa.withData(readable, data(c, 7));
        List<String> ph = phones(c);
        if (ph.size() == 1) return Wa.toNumber(ph.get(0), text);
        return Wa.pick(text);
    }

    /** Pregunta al paciente si quiere avisar a su cuidador. */
    public static void offer(Activity a, String readable) {
        if (!has(a)) return;
        new AlertDialog.Builder(a)
                .setTitle("¿Avisar a tu cuidador?")
                .setMessage("Se abrirá WhatsApp con el mensaje listo; solo toca Enviar.")
                .setPositiveButton("Enviar por WhatsApp", (d, w) -> Wa.open(a, whatsapp(a, readable)))
                .setNegativeButton("Ahora no", null)
                .show();
    }

    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Mensajes para tu cuidador",
                NotificationManager.IMPORTANCE_DEFAULT));
    }

    /** Notificación con botón "Enviar a mi cuidador por WhatsApp". */
    public static void notifyOffer(Context c, String title, String body, String readable, int id) {
        if (!has(c)) return;
        ensureChannel(c);
        PendingIntent open = PendingIntent.getActivity(c, id, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent wa = PendingIntent.getActivity(c, id + 1, whatsapp(c, readable),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setColor(0xFF006657)
                .addAction(new Notification.Action.Builder(null, "Enviar a mi cuidador por WhatsApp", wa).build())
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify(id, n);
        } catch (SecurityException ignored) { }
    }

    /** 30 minutos después de una alarma sin respuesta. */
    public static void onCheck(Context c, long at) {
        List<Store.Med> pending = Scheduler.pendingAt(c, at);
        if (pending.isEmpty() || !has(c)) return;
        StringBuilder names = new StringBuilder();
        for (Store.Med m : pending) {
            if (names.length() > 0) names.append(", ");
            names.append(m.name).append(m.dose.isEmpty() ? "" : " " + m.dose);
        }
        String who = Store.patient(c).isEmpty() ? "El paciente" : Store.patient(c);
        String readable = who + " no ha confirmado la toma de " + names + " de las " + Scheduler.hhmm(at) + ".";
        notifyOffer(c, "No has confirmado tu medicamento",
                "No registraste " + names + " de las " + Scheduler.hhmm(at) + ". Regístralo en la app o avisa a tu cuidador.",
                readable, 8000000 + Notifier.id(at) % 1000000);
    }

    /** Recordatorio diario para mandar el resumen al cuidador. */
    public static void onDaily(Context c, long at) {
        if (!has(c)) return;
        String text = Report.build(c, at - DIA, at + 60000);
        notifyOffer(c, "Resumen del día para tu cuidador",
                "Toca el botón para enviar el resumen de tus tomas de hoy por WhatsApp.",
                text, 6000000 + Notifier.id(at) % 1000000);
    }
}
