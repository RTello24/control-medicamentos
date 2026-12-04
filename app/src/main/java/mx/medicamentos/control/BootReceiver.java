package mx.medicamentos.control;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Vuelve a programar todo al reiniciar el teléfono o cambiar la hora. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (Mode.caregiver(c)) {
            Scheduler.schedulePoll(c, 2);
            Scheduler.scheduleReport(c);
        } else {
            Scheduler.scheduleNext(c);
            BtService.start(c);
        }
    }
}
