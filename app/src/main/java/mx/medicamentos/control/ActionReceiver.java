package mx.medicamentos.control;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Botones de la notificación: "Ya lo tomé" y "Posponer". */
public class ActionReceiver extends BroadcastReceiver {
    public static final String ACTION_TAKEN = "mx.medicamentos.control.TOMADO";
    public static final String ACTION_SNOOZE = "mx.medicamentos.control.POSPONER";

    @Override
    public void onReceive(Context c, Intent intent) {
        long at = intent.getLongExtra(Scheduler.EXTRA_AT, 0);
        if (at == 0) return;
        if (ACTION_TAKEN.equals(intent.getAction())) {
            for (Store.Med m : Scheduler.pendingAt(c, at)) {
                Store.record(c, m, at, Store.TOMADO, "");
            }
            Notifier.cancel(c, at);
        } else if (ACTION_SNOOZE.equals(intent.getAction())) {
            Notifier.cancel(c, at);
            Scheduler.snooze(c, at, 10);
        }
    }
}
