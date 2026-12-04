package mx.medicamentos.control;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Programa la siguiente alarma con AlarmManager (suena aunque la app esté cerrada). */
public class Scheduler {

    public static final String ACTION_ALARM = "mx.medicamentos.control.ALARMA";
    public static final String ACTION_SNOOZE = "mx.medicamentos.control.POSPUESTA";
    public static final String ACTION_TEST = "mx.medicamentos.control.PRUEBA";
    public static final String ACTION_CHECK = "mx.medicamentos.control.REVISAR";
    public static final String ACTION_REPORT = "mx.medicamentos.control.INFORME";
    public static final String EXTRA_AT = "at";

    /** Hora "HH:mm" en el día indicado por base, en milisegundos. */
    public static long at(String hhmm, Calendar base) {
        Calendar c = (Calendar) base.clone();
        String[] p = hhmm.split(":");
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(p[0]));
        c.set(Calendar.MINUTE, Integer.parseInt(p[1]));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static String hhmm(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(java.util.Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** Medicamentos activos que tienen toma a la hora (HH:mm) de este momento. */
    public static List<Store.Med> dueAt(Context c, long at) {
        String key = hhmm(at);
        List<Store.Med> out = new ArrayList<>();
        for (Store.Med m : Store.meds(c)) {
            if (m.active && m.times.contains(key)) out.add(m);
        }
        return out;
    }

    /** Igual que dueAt pero solo los que aún no se registran. */
    public static List<Store.Med> pendingAt(Context c, long at) {
        List<Store.Entry> log = Store.entries(c);
        List<Store.Med> out = new ArrayList<>();
        for (Store.Med m : dueAt(c, at)) {
            if (Store.find(log, m.id, at) == null) out.add(m);
        }
        return out;
    }

    public static long next(Context c) {
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE;
        Calendar today = Calendar.getInstance();
        for (Store.Med m : Store.meds(c)) {
            if (!m.active) continue;
            for (String t : m.times) {
                for (int d = 0; d <= 1; d++) {
                    Calendar day = (Calendar) today.clone();
                    day.add(Calendar.DAY_OF_YEAR, d);
                    long ms = at(t, day);
                    if (ms > now + 1000) {
                        if (ms < best) best = ms;
                        break;
                    }
                }
            }
        }
        return best;
    }

    public static void scheduleNext(Context c) {
        scheduleReport(c);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long best = next(c);
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_ALARM);
        if (best == Long.MAX_VALUE) {
            PendingIntent old = PendingIntent.getBroadcast(c, 0, i,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (old != null) am.cancel(old);
            return;
        }
        i.putExtra(EXTRA_AT, best);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setExact(c, am, best, pi);
    }

    public static void snooze(Context c, long at, int minutes) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_SNOOZE).putExtra(EXTRA_AT, at);
        int code = 1000 + (int) ((at / 60000L) % 100000L);
        PendingIntent pi = PendingIntent.getBroadcast(c, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setExact(c, am, System.currentTimeMillis() + minutes * 60000L, pi);
    }

    public static void test(Context c, int seconds) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_TEST);
        PendingIntent pi = PendingIntent.getBroadcast(c, 999, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setExact(c, am, System.currentTimeMillis() + seconds * 1000L, pi);
    }

    public static final String ACTION_POLL = "mx.medicamentos.control.SINCRONIZAR";
    public static final String ACTION_PREPORT = "mx.medicamentos.control.RESUMEN_PACIENTE";

    /** Paciente: 30 min después de la alarma, si sigue sin registrar, sugiere avisar al cuidador. */
    public static void scheduleCheck(Context c, long at) {
        if (!Link.has(c)) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_CHECK).putExtra(EXTRA_AT, at);
        int code = 5000000 + (int) ((at / 60000L) % 1000000L);
        PendingIntent pi = PendingIntent.getBroadcast(c, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setQuiet(am, at + 30 * 60000L, pi);
    }

    /** Cuidador: informe a su hora. Paciente con cuidador: recordatorio a las 21:00 para enviar su resumen. */
    public static void scheduleReport(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        boolean care = Mode.caregiver(c);
        Intent caregiverI = new Intent(c, AlarmReceiver.class).setAction(ACTION_REPORT);
        Intent patientI = new Intent(c, AlarmReceiver.class).setAction(ACTION_PREPORT);
        boolean on = care ? Care.reportOn(c) : Link.has(c);
        Intent use = care ? caregiverI : patientI;
        Intent other = care ? patientI : caregiverI;
        PendingIntent old = PendingIntent.getBroadcast(c, 3, other,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (old != null) am.cancel(old);
        if (!on) {
            PendingIntent cur = PendingIntent.getBroadcast(c, 3, use,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (cur != null) am.cancel(cur);
            return;
        }
        String hour = care ? Care.reportTime(c) : "21:00";
        Calendar day = Calendar.getInstance();
        long when = at(hour, day);
        if (when <= System.currentTimeMillis() + 1000) {
            day.add(Calendar.DAY_OF_YEAR, 1);
            when = at(hour, day);
        }
        use.putExtra(EXTRA_AT, when);
        PendingIntent pi = PendingIntent.getBroadcast(c, 3, use,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setQuiet(am, when, pi);
    }

    /** Cuidador: revisa por Bluetooth a sus pacientes cada cierto tiempo. */
    public static void schedulePoll(Context c, int minutes) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_POLL);
        PendingIntent pi = PendingIntent.getBroadcast(c, 4, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!Mode.caregiver(c) || Care.patients(c).isEmpty()) {
            am.cancel(pi);
            return;
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60000L, pi);
    }

    private static void setQuiet(AlarmManager am, long when, PendingIntent pi) {
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    private static void setExact(Context c, AlarmManager am, long when, PendingIntent pi) {
        PendingIntent show = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }
}
