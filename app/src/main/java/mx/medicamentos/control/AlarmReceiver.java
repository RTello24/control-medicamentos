package mx.medicamentos.control;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.List;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (Scheduler.ACTION_TEST.equals(action)) {
            Notifier.show(c, System.currentTimeMillis(), new java.util.ArrayList<>(), true);
            return;
        }
        long at = intent.getLongExtra(Scheduler.EXTRA_AT, 0);
        if (Scheduler.ACTION_CHECK.equals(action)) {
            if (at > 0) Caregiver.onCheck(c, at);
            return;
        }
        if (Scheduler.ACTION_REPORT.equals(action)) {
            Report.runDaily(c, at > 0 ? at : System.currentTimeMillis());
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
