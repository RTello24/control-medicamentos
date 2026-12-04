package mx.medicamentos.control;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Conexión Bluetooth directa entre el teléfono del paciente y el del cuidador. */
public class Bt {

    public static final UUID ID = UUID.fromString("6f1c2a8e-3b5d-4e7a-9c11-5a7d2b9e4f30");

    public static BluetoothAdapter adapter(Context c) {
        BluetoothManager bm = c.getSystemService(BluetoothManager.class);
        return bm == null ? null : bm.getAdapter();
    }

    /** Permisos necesarios: el paciente se hace visible, el cuidador busca. */
    public static String[] perms(boolean caregiver) {
        List<String> p = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            p.add(Manifest.permission.BLUETOOTH_CONNECT);
            if (caregiver) p.add(Manifest.permission.BLUETOOTH_SCAN);
            else p.add(Manifest.permission.BLUETOOTH_ADVERTISE);
        } else if (caregiver) {
            p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        return p.toArray(new String[0]);
    }

    public static boolean granted(Context c, boolean caregiver) {
        for (String s : perms(caregiver)) {
            if (c.checkSelfPermission(s) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    public static String name(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null || n.isEmpty() ? d.getAddress() : n;
        } catch (SecurityException e) {
            return d.getAddress();
        }
    }

    /** Envía una petición y espera la respuesta (bloqueante: llamar fuera del hilo principal). */
    public static JSONObject request(Context c, BluetoothDevice dev, JSONObject req) throws Exception {
        BluetoothAdapter ad = adapter(c);
        if (ad != null) {
            try { ad.cancelDiscovery(); } catch (SecurityException ignored) { }
        }
        BluetoothSocket s = dev.createRfcommSocketToServiceRecord(ID);
        try {
            s.connect();
            OutputStream out = s.getOutputStream();
            out.write((req.toString() + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null) throw new Exception("Sin respuesta");
            return new JSONObject(line);
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }
}
