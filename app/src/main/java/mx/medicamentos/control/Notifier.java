package mx.medicamentos.control;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

import java.util.List;

/** Notificación de alarma: suena de forma insistente hasta que el paciente responde. */
public class Notifier {

    public static final String CHANNEL = "alarma_medicamentos_v1";
    public static final int TEST_ID = 999;

    public static int id(long at) {
        return (int) ((at / 60000L) % 100000000L);
    }

    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Alarmas de medicamentos",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Suena a la hora de cada toma");
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (sound == null) sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        ch.setSound(sound, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 800, 400, 800, 400, 800});
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    public static void show(Context c, long at, List<Store.Med> due, boolean test) {
        ensureChannel(c);
        int nid = test ? TEST_ID : id(at);

        StringBuilder names = new StringBuilder();
        StringBuilder lines = new StringBuilder();
        for (Store.Med m : due) {
            if (names.length() > 0) names.append(", ");
            names.append(m.name);
            lines.append("• ").append(m.name);
            if (!m.dose.isEmpty()) lines.append(" — ").append(m.dose);
            if (!m.notes.isEmpty()) lines.append(" (").append(m.notes).append(")");
            lines.append("\n");
        }
        String title = test ? "Prueba de alarma" : "Hora de tu medicamento · " + Scheduler.hhmm(at);
        String text = test ? "Así sonará la alarma. Toca para detenerla." : names.toString();

        Intent full = new Intent(c, AlarmActivity.class)
                .putExtra(Scheduler.EXTRA_AT, at)
                .putExtra("test", test)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent fullPi = PendingIntent.getActivity(c, nid, full,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(test ? text : lines.toString().trim()))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setFullScreenIntent(fullPi, true)
                .setContentIntent(fullPi)
                .setOngoing(true)
                .setAutoCancel(false)
                .setColor(0xFF1F4E79);

        if (!test) {
            Intent taken = new Intent(c, ActionReceiver.class)
                    .setAction(ActionReceiver.ACTION_TAKEN).putExtra(Scheduler.EXTRA_AT, at);
            Intent snooze = new Intent(c, ActionReceiver.class)
                    .setAction(ActionReceiver.ACTION_SNOOZE).putExtra(Scheduler.EXTRA_AT, at);
            Intent notTaken = new Intent(c, AlarmActivity.class)
                    .putExtra(Scheduler.EXTRA_AT, at).putExtra("preguntarMotivo", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int base = (nid % 10000000) * 10;
            b.addAction(new Notification.Action.Builder(null, "Ya lo tomé",
                    PendingIntent.getBroadcast(c, base + 1, taken,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
            b.addAction(new Notification.Action.Builder(null, "Posponer 10 min",
                    PendingIntent.getBroadcast(c, base + 2, snooze,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
            b.addAction(new Notification.Action.Builder(null, "No lo tomé",
                    PendingIntent.getActivity(c, base + 3, notTaken,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        }

        Notification n = b.build();
        n.flags |= Notification.FLAG_INSISTENT;
        try {
            c.getSystemService(NotificationManager.class).notify(nid, n);
        } catch (SecurityException ignored) { }
    }

    public static void cancel(Context c, long at) {
        c.getSystemService(NotificationManager.class).cancel(id(at));
    }

    public static void cancelTest(Context c) {
        c.getSystemService(NotificationManager.class).cancel(TEST_ID);
    }

    /** Apaga la alarma si ya se registraron todos los medicamentos de esa hora. */
    public static void cancelIfDone(Context c, long at) {
        if (Scheduler.pendingAt(c, at).isEmpty()) cancel(c, at);
    }
}
