package mx.medicamentos.control;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Lado del PACIENTE: espera conexiones Bluetooth del celular del cuidador y le entrega
 * los medicamentos y tomas. Corre en segundo plano con una notificación discreta.
 */
public class BtService extends Service {

    private static final String CHANNEL = "conexion_bt_v1";
    private volatile boolean running;
    private volatile BluetoothServerSocket server;
    private Thread loop;

    public static void start(Context c) {
        if (Mode.caregiver(c)) return;
        if (!Link.has(c) && !Link.linking(c)) return;
        if (!Bt.granted(c, false)) return;
        try {
            c.startForegroundService(new Intent(c, BtService.class));
        } catch (Exception ignored) { }
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, BtService.class)); } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!foreground()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (loop == null) {
            running = true;
            loop = new Thread(this::listen, "bt-paciente");
            loop.start();
        }
        return START_STICKY;
    }

    private boolean foreground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Conexión con el cuidador",
                    NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Mis Medicamentos")
                .setContentText("Listo para compartir tus tomas por Bluetooth")
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(11, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } else {
                startForeground(11, n);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void listen() {
        while (running) {
            if (!Link.has(this) && !Link.linking(this)) {
                running = false;
                stopSelf();
                return;
            }
            BluetoothAdapter ad = Bt.adapter(this);
            try {
                if (ad == null || !ad.isEnabled()) {
                    Thread.sleep(30000);
                    continue;
                }
                server = ad.listenUsingRfcommWithServiceRecord("MisMedicamentos", Bt.ID);
                while (running) {
                    BluetoothSocket s = server.accept();
                    new Thread(() -> serve(s), "bt-atiende").start();
                }
            } catch (Exception e) {
                closeServer();
                try { Thread.sleep(15000); } catch (InterruptedException ie) { return; }
            }
        }
    }

    private void serve(BluetoothSocket s) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null) return;
            JSONObject resp = Link.handle(this, new JSONObject(line));
            OutputStream out = s.getOutputStream();
            out.write((resp.toString() + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            Thread.sleep(500);
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    private void closeServer() {
        BluetoothServerSocket sv = server;
        server = null;
        if (sv != null) {
            try { sv.close(); } catch (Exception ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        closeServer();
        if (loop != null) loop.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
