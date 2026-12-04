package mx.medicamentos.control;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.List;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        long at = intent.getLongExtra(Scheduler.EXTRA_AT, 0);

        // ---- Celular del cuidador
        if (Scheduler.ACTION_POLL.equals(action) || Scheduler.ACTION_REPORT.equals(action)) {
            final PendingResult pr = goAsync();
            final boolean report = Scheduler.ACTION_REPORT.equals(action);
            final long when = at > 0 ? at : System.currentTimeMillis();
            new Thread(() -> {
                try {
                    Care.syncAll(c);
                    if (report) {
                        Care.dailyReport(c, when);
                        Scheduler.scheduleReport(c);
                    }
                } catch (Exception ignored) {
                } finally {
                    if (!report) Scheduler.schedulePoll(c, 20);
                    pr.finish();
                }
            }).start();
            return;
        }

        // ---- Celular del paciente
        if (Scheduler.ACTION_TEST.equals(action)) {
            Notifier.show(c, System.currentTimeMillis(), new java.util.ArrayList<>(), true);
            return;
        }
        if (Scheduler.ACTION_CHECK.equals(action)) {
            if (at > 0) Link.onCheck(c, at);
            return;
        }
        if (Scheduler.ACTION_PREPORT.equals(action)) {
            Link.onDaily(c, at > 0 ? at : System.currentTimeMillis());
            Scheduler.scheduleReport(c);
            return;
        }
        if (at > 0) {
            List<Store.Med> due = Scheduler.pendingAt(c, at);
            if (!due.isEmpty()) {
                Notifier.show(c, at, due, false);
                if (Scheduler.ACTION_ALARM.equals(action)) Scheduler.scheduleCheck(c, at);
            }
        }
        if (Scheduler.ACTION_ALARM.equals(action)) Scheduler.scheduleNext(c);
    }
}
