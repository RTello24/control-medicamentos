package mx.medicamentos.control;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pantalla del CUIDADOR: sus pacientes vinculados y su información. */
public class CaregiverActivity extends Activity {

    private static final Locale ES = new Locale("es", "MX");
    private LinearLayout content;
    private TextView subtitle;
    private boolean syncing;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Care.ensureChannel(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(Ui.PRIMARIO);
        int p = Ui.dp(this, 18);
        header.setPadding(p, p, p, Ui.dp(this, 14));
        header.addView(Ui.text(this, "Mis pacientes", 26, Ui.BLANCO, true));
        subtitle = Ui.text(this, "", 16, Ui.ARENA, false);
        header.addView(subtitle);
        root.addView(header);
        View franja = new View(this);
        franja.setBackgroundColor(Ui.DORADO);
        root.addView(franja, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 4)));

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 40));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Scheduler.schedulePoll(this, 1);
        Scheduler.scheduleReport(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        syncNow(false);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        render();
    }

    // ------------------------------------------------------------ pantalla

    private void render() {
        String me = Care.name(this);
        subtitle.setText("Modo cuidador" + (me.isEmpty() ? "" : " · " + me));
        content.removeAllViews();

        if (me.isEmpty() || Wa.intl(Care.tel(this)).length() < 12) {
            renderSetup();
            return;
        }

        LinearLayout actions = Ui.row(this);
        Button link = Ui.button(this, "+ Vincular paciente", Ui.PRIMARIO, Ui.BLANCO);
        link.setOnClickListener(v -> startLink());
        Button sync = Ui.button(this, syncing ? "Buscando…" : "Actualizar", Ui.DORADO, Ui.VERDE_OSCURO);
        sync.setOnClickListener(v -> syncNow(true));
        LinearLayout.LayoutParams l1 = Ui.weight(1.3f);
        l1.rightMargin = Ui.dp(this, 8);
        actions.addView(link, l1);
        actions.addView(sync, Ui.weight(1));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.bottomMargin = Ui.dp(this, 12);
        content.addView(actions, alp);

        List<Care.Patient> list = Care.patients(this);
        if (list.isEmpty()) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "Aún no tienes pacientes", 20, Ui.TINTA, true));
            c.addView(Ui.text(this, "1. En el celular del paciente: pestaña Medicamentos → \"Vincular a mi cuidador\". Aparecerá un código.\n"
                    + "2. Aquí: toca \"+ Vincular paciente\", elige su celular y escribe el código.\n\n"
                    + "Los dos celulares deben estar cerca y con Bluetooth encendido.", 16, Ui.GRIS, false));
            content.addView(c);
        }
        for (Care.Patient pt : list) content.addView(patientCard(pt));

        LinearLayout tip = Ui.card(this);
        tip.setBackground(Ui.round(this, Ui.AMBAR_CLARO, 16));
        tip.addView(Ui.text(this, "¿El paciente está lejos?", 17, Ui.AMBAR, true));
        tip.addView(Ui.text(this, "Cuando te llegue un mensaje suyo de Mis Medicamentos por WhatsApp, mantenlo presionado → Compartir (o Reenviar ⋮ Compartir) → Mis Medicamentos. Su información se actualizará aquí.", 15, Ui.TINTA, false));
        Button paste = Ui.button(this, "Pegar mensaje copiado", Ui.FONDO_BOTON, Ui.PRIMARIO);
        paste.setOnClickListener(v -> pasteDialog());
        tip.addView(paste, Ui.marginTop(this, 10));
        content.addView(tip);

        renderSettings();

        List<String[]> saved = Report.saved(this);
        if (!saved.isEmpty()) {
            LinearLayout inf = Ui.card(this);
            inf.addView(Ui.text(this, "Informes diarios anteriores", 18, Ui.TINTA, true));
            int n = 0;
            for (String[] rp : saved) {
                if (n++ >= 20) break;
                String first = rp[1].contains("Paciente: ") ? rp[1].substring(rp[1].indexOf("Paciente: ") + 10).split("\n")[0] : "";
                TextView it = Ui.text(this, "📄 " + rp[0] + (first.isEmpty() ? "" : " · " + first), 16, Ui.PRIMARIO, false);
                it.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
                it.setOnClickListener(v -> showText("Informe · " + rp[0], rp[1], null));
                inf.addView(it);
            }
            content.addView(inf);
        }

        TextView sw = Ui.text(this, "Cambiar este celular a modo paciente", 14, Ui.GRIS, false);
        sw.setGravity(Gravity.CENTER);
        sw.setPadding(0, Ui.dp(this, 16), 0, 0);
        sw.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("¿Cambiar a modo paciente?")
                .setMessage("Este celular dejará de mostrar a tus pacientes (sus datos se conservan si vuelves al modo cuidador).")
                .setPositiveButton("Cambiar", (d, w) -> {
                    Mode.set(this, Mode.PACIENTE);
                    startActivity(new Intent(this, MainActivity.class));
                    finish();
                }).setNegativeButton("Cancelar", null).show());
        content.addView(sw);
    }

    private void renderSetup() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "Tus datos de cuidador", 20, Ui.TINTA, true));
        c.addView(Ui.text(this, "Tu número de WhatsApp lo usa la app del paciente para enviarte avisos a un toque. El paciente no lo verá en su pantalla.", 15, Ui.GRIS, false));
        EditText name = Ui.input(this, "Tu nombre (ej. Ana, hija)", Care.name(this));
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText tel = Ui.input(this, "Tu WhatsApp a 10 dígitos", Care.tel(this));
        tel.setInputType(InputType.TYPE_CLASS_PHONE);
        c.addView(name, Ui.marginTop(this, 8));
        c.addView(tel);
        Button save = Ui.button(this, "Continuar", Ui.PRIMARIO, Ui.BLANCO);
        save.setOnClickListener(v -> {
            if (name.getText().toString().trim().isEmpty()) { name.setError("Escribe tu nombre"); return; }
            if (Wa.intl(tel.getText().toString()).length() < 12) { tel.setError("Escribe 10 dígitos"); return; }
            Care.set(this, "nombre", name.getText().toString().trim());
            Care.set(this, "tel", tel.getText().toString().trim());
            render();
        });
        c.addView(save, Ui.marginTop(this, 10));
        content.addView(c);
    }

    private LinearLayout patientCard(Care.Patient pt) {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, pt.label(), 22, Ui.TINTA, true));
        String upd = pt.lastSync == 0 ? "Sin datos todavía" : "Actualizado " + when(pt.dataAt()) + " · " + pt.via;
        c.addView(Ui.text(this, upd, 14, pt.token.isEmpty() && pt.mac.length() > 0 ? Ui.ROJO : Ui.GRIS, false));

        List<Store.Med> meds = pt.meds();
        List<Store.Entry> log = pt.log();
        long now = System.currentTimeMillis();
        long dataAt = pt.dataAt();

        // Tomas de hoy
        List<Object[]> doses = new ArrayList<>();
        Calendar today = Calendar.getInstance();
        for (Store.Med m : meds) {
            if (!m.active) continue;
            for (String t : m.times) doses.add(new Object[]{Scheduler.at(t, today), m, t});
        }
        Collections.sort(doses, (a, b) -> Long.compare((Long) a[0], (Long) b[0]));
        int ok = 0, due = 0;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (Object[] d : doses) {
            long at = (Long) d[0];
            Store.Med m = (Store.Med) d[1];
            Store.Entry e = Store.find(log, m.id, at);
            String status;
            int fg, bg;
            if (e != null && Store.TOMADO.equals(e.status)) {
                status = "✓ Tomado " + Scheduler.hhmm(e.recorded); fg = Ui.VERDE; bg = Ui.VERDE_CLARO; ok++; due++;
            } else if (e != null) {
                status = "✗ No tomado: " + e.reason; fg = Ui.ROJO; bg = Ui.ROJO_CLARO; due++;
            } else if (at > now) {
                status = "Programado"; fg = Ui.PRIMARIO; bg = Ui.FONDO_BOTON;
            } else if (at <= dataAt) {
                status = "Sin confirmar"; fg = Ui.AMBAR; bg = Ui.AMBAR_CLARO; due++;
            } else {
                status = "Sin datos aún"; fg = Ui.GRIS; bg = Ui.FONDO_BOTON;
            }
            LinearLayout r = Ui.row(this);
            r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            TextView tt = Ui.text(this, (String) d[2], 17, Ui.PRIMARIO, true);
            tt.setMinWidth(Ui.dp(this, 60));
            r.addView(tt);
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(Ui.text(this, m.name + (m.dose.isEmpty() ? "" : " · " + m.dose), 16, Ui.TINTA, false));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.topMargin = Ui.dp(this, 3);
            info.addView(Ui.chip(this, status, fg, bg), clp);
            r.addView(info, Ui.weight(1));
            list.addView(r);
        }
        if (doses.isEmpty()) {
            list.addView(Ui.text(this, "Sin medicamentos registrados.", 15, Ui.GRIS, false));
        } else {
            TextView h = Ui.text(this, "Hoy: " + ok + " de " + due + " tomas ya debidas confirmadas", 16, Ui.TINTA, true);
            h.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
            c.addView(h);
        }
        c.addView(list);

        LinearLayout r1 = Ui.row(this);
        r1.setLayoutParams(Ui.marginTop(this, 10));
        Button hist = Ui.button(this, "Historial", Ui.FONDO_BOTON, Ui.PRIMARIO);
        hist.setOnClickListener(v -> showText("Historial · " + pt.label(), history(pt), null));
        Button rep = Ui.button(this, "Informe de hoy", Ui.FONDO_BOTON, Ui.PRIMARIO);
        rep.setOnClickListener(v -> {
            String txt = Care.report(pt, System.currentTimeMillis());
            showText("Informe de hoy", txt, txt);
        });
        LinearLayout.LayoutParams lp = Ui.weight(1);
        lp.rightMargin = Ui.dp(this, 8);
        r1.addView(hist, lp);
        r1.addView(rep, Ui.weight(1));
        c.addView(r1);

        LinearLayout r2 = Ui.row(this);
        r2.setLayoutParams(Ui.marginTop(this, 8));
        Button wa = Ui.button(this, pt.phone.isEmpty() ? "Agregar su WhatsApp" : "Escribirle por WhatsApp",
                Ui.VERDE, Ui.BLANCO);
        wa.setOnClickListener(v -> {
            if (pt.phone.isEmpty()) editPhone(pt);
            else Wa.open(this, Wa.toNumber(pt.phone, "Hola " + pt.label() + ", "));
        });
        wa.setOnLongClickListener(v -> { editPhone(pt); return true; });
        Button del = Ui.button(this, "Desvincular", Ui.ROJO_CLARO, Ui.ROJO);
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("¿Desvincular a " + pt.label() + "?")
                .setMessage("Dejarás de ver su información en este celular.")
                .setPositiveButton("Desvincular", (d, w) -> { Care.remove(this, pt.pid); render(); })
                .setNegativeButton("Cancelar", null).show());
        LinearLayout.LayoutParams lp2 = Ui.weight(1.4f);
        lp2.rightMargin = Ui.dp(this, 8);
        r2.addView(wa, lp2);
        r2.addView(del, Ui.weight(1));
        c.addView(r2);
        return c;
    }

    private String when(long t) {
        if (t <= 0) return "—";
        Calendar a = Calendar.getInstance();
        Calendar b = Calendar.getInstance();
        b.setTimeInMillis(t);
        if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)) {
            return "hoy " + Scheduler.hhmm(t);
        }
        return new SimpleDateFormat("d MMM HH:mm", ES).format(new Date(t));
    }

    private String history(Care.Patient pt) {
        List<Store.Entry> log = new ArrayList<>(pt.log());
        if (log.isEmpty()) return "Aún no hay tomas registradas.";
        Collections.sort(log, (a, b) -> Long.compare(b.scheduled, a.scheduled));
        SimpleDateFormat f = new SimpleDateFormat("EEE d MMM HH:mm", ES);
        StringBuilder sb = new StringBuilder();
        int ok = 0, no = 0;
        long week = System.currentTimeMillis() - 7L * 24 * 3600 * 1000;
        for (Store.Entry e : log) {
            if (e.scheduled >= week) { if (Store.TOMADO.equals(e.status)) ok++; else no++; }
        }
        if (ok + no > 0) {
            sb.append("Últimos 7 días: ").append(ok).append(" tomadas, ").append(no)
                    .append(" no tomadas (").append(Math.round(ok * 100f / (ok + no))).append("% de las registradas)\n\n");
        }
        for (Store.Entry e : log) {
            sb.append(Store.TOMADO.equals(e.status) ? "✓ " : "✗ ").append(f.format(new Date(e.scheduled)))
                    .append(" · ").append(e.medName);
            if (!Store.TOMADO.equals(e.status)) sb.append(" — ").append(e.reason);
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private void showText(String title, String text, String shareText) {
        TextView t = Ui.text(this, text, 15, Ui.TINTA, false);
        t.setTextIsSelectable(true);
        int p = Ui.dp(this, 20);
        t.setPadding(p, p / 2, p, 0);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(title).setView(sv)
                .setNegativeButton("Cerrar", null);
        if (shareText != null) b.setPositiveButton("Compartir por WhatsApp", (d, w) -> Wa.open(this, Wa.pick(shareText)));
        b.show();
    }

    private void editPhone(Care.Patient pt) {
        EditText e = Ui.input(this, "WhatsApp del paciente (10 dígitos)", pt.phone);
        e.setInputType(InputType.TYPE_CLASS_PHONE);
        new AlertDialog.Builder(this).setTitle("WhatsApp de " + pt.label()).setView(pad(e))
                .setPositiveButton("Guardar", (d, w) -> {
                    pt.phone = e.getText().toString().trim();
                    Care.update(this, pt);
                    render();
                }).setNegativeButton("Cancelar", null).show();
    }

    private View pad(View v) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private void pasteDialog() {
        EditText e = Ui.input(this, "Pega aquí el mensaje completo", "");
        e.setMinLines(3);
        new AlertDialog.Builder(this).setTitle("Pegar mensaje de WhatsApp").setView(pad(e))
                .setPositiveButton("Actualizar", (d, w) -> {
                    String n = Care.importText(this, e.getText().toString());
                    Toast.makeText(this, n == null ? "Ese mensaje no trae datos de Mis Medicamentos"
                            : "Información de " + n + " actualizada", Toast.LENGTH_LONG).show();
                    render();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void renderSettings() {
        LinearLayout s = Ui.card(this);
        s.addView(Ui.text(this, "Avisos e informe", 18, Ui.TINTA, true));
        s.addView(Ui.text(this, "Este celular revisa por Bluetooth cada 20 minutos a los pacientes cercanos.", 14, Ui.GRIS, false));

        final int[] opts = {0, 15, 30, 60, 120};
        final String[] labels = {"No avisar", "15 minutos", "30 minutos", "1 hora", "2 horas"};
        String cur = labels[0];
        for (int i = 0; i < opts.length; i++) if (opts[i] == Care.delay(this)) cur = labels[i];
        s.addView(Ui.text(this, "Avisarme si no confirma una toma después de:", 16, Ui.TINTA, false), Ui.marginTop(this, 10));
        Button delay = Ui.button(this, cur, Ui.FONDO_BOTON, Ui.PRIMARIO);
        delay.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Tiempo de espera")
                .setItems(labels, (d, w) -> { Care.set(this, "espera", opts[w]); render(); }).show());
        s.addView(delay, Ui.marginTop(this, 6));

        android.widget.CheckBox rep = new android.widget.CheckBox(this);
        rep.setText("Informe automático cada 24 h");
        rep.setTextSize(16);
        rep.setChecked(Care.reportOn(this));
        rep.setOnCheckedChangeListener((b, on) -> { Care.set(this, "informe", on); Scheduler.scheduleReport(this); });
        s.addView(rep, Ui.marginTop(this, 8));
        Button hour = Ui.button(this, "Hora del informe: " + Care.reportTime(this), Ui.FONDO_BOTON, Ui.PRIMARIO);
        hour.setOnClickListener(v -> {
            String[] hp = Care.reportTime(this).split(":");
            new TimePickerDialog(this, (tp, h, mi) -> {
                Care.set(this, "informeHora", String.format(Locale.US, "%02d:%02d", h, mi));
                Scheduler.scheduleReport(this);
                render();
            }, Integer.parseInt(hp[0]), Integer.parseInt(hp[1]), false).show();
        });
        s.addView(hour, Ui.marginTop(this, 6));

        Button me = Ui.button(this, "Mi nombre y WhatsApp", Ui.FONDO_BOTON, Ui.PRIMARIO);
        me.setOnClickListener(v -> {
            Care.set(this, "nombre", "");
            render();
        });
        s.addView(me, Ui.marginTop(this, 8));
        content.addView(s);
    }

    // ------------------------------------------------------------ Bluetooth

    private boolean ensureBt() {
        if (!Bt.granted(this, true)) {
            requestPermissions(Bt.perms(true), 5);
            return false;
        }
        BluetoothAdapter ad = Bt.adapter(this);
        if (ad == null) {
            Toast.makeText(this, "Este celular no tiene Bluetooth", Toast.LENGTH_LONG).show();
            return false;
        }
        try {
            if (!ad.isEnabled()) {
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                return false;
            }
        } catch (SecurityException e) {
            return false;
        }
        return true;
    }

    private void syncNow(boolean manual) {
        if (syncing || Care.patients(this).isEmpty()) return;
        if (manual && !ensureBt()) return;
        if (!manual && !Bt.granted(this, true)) return;
        syncing = true;
        if (manual) render();
        new Thread(() -> {
            int n = Care.syncAll(this);
            runOnUiThread(() -> {
                syncing = false;
                if (manual) {
                    Toast.makeText(this, n == 0
                            ? "No se encontró a ningún paciente cerca (revisa que su Bluetooth esté encendido)"
                            : "Actualizado: " + n + (n == 1 ? " paciente" : " pacientes"), Toast.LENGTH_LONG).show();
                }
                if (!isFinishing()) render();
            });
        }).start();
    }

    private void startLink() {
        if (!ensureBt()) return;
        BluetoothAdapter ad = Bt.adapter(this);
        final List<BluetoothDevice> devices = new ArrayList<>();
        final ArrayAdapter<String> names = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        try {
            Set<BluetoothDevice> bonded = ad.getBondedDevices();
            if (bonded != null) for (BluetoothDevice d : bonded) {
                devices.add(d);
                names.add(Bt.name(d) + "  (ya emparejado)");
            }
        } catch (SecurityException ignored) { }

        ListView lv = new ListView(this);
        lv.setAdapter(names);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p / 2, p, 0);
        box.addView(Ui.text(this, "Elige el celular del paciente. Debe estar mostrando su código de vinculación. Buscando celulares cercanos…", 15, Ui.GRIS, false));
        box.addView(lv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 320)));

        BroadcastReceiver found = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null) return;
                for (BluetoothDevice x : devices) if (x.getAddress().equals(d.getAddress())) return;
                devices.add(0, d);
                names.insert(Bt.name(d), 0);
            }
        };
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(found, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(found, f);
        try { ad.startDiscovery(); } catch (SecurityException ignored) { }

        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Vincular paciente").setView(box)
                .setNegativeButton("Cancelar", null).create();
        dlg.setOnDismissListener(x -> {
            try { unregisterReceiver(found); } catch (Exception ignored) { }
            try { ad.cancelDiscovery(); } catch (SecurityException ignored) { }
        });
        lv.setOnItemClickListener((parent, view, pos, id) -> {
            BluetoothDevice d = devices.get(pos);
            dlg.dismiss();
            askCode(d);
        });
        dlg.show();
    }

    private void askCode(BluetoothDevice d) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText code = Ui.input(this, "Código de 6 números", "");
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText phone = Ui.input(this, "WhatsApp del paciente (opcional)", "");
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        box.addView(code);
        box.addView(phone);
        new AlertDialog.Builder(this).setTitle("Código que aparece en " + Bt.name(d)).setView(pad(box))
                .setPositiveButton("Vincular", (x, w) -> {
                    AlertDialog wait = new AlertDialog.Builder(this).setTitle("Conectando…")
                            .setMessage("Si aparece una solicitud de emparejamiento Bluetooth, acéptala en los dos celulares.")
                            .setCancelable(false).show();
                    String c = code.getText().toString().trim();
                    String ph = phone.getText().toString().trim();
                    new Thread(() -> {
                        String err = Care.linkBt(this, d, c, ph);
                        runOnUiThread(() -> {
                            wait.dismiss();
                            if (err == null) {
                                Toast.makeText(this, "¡Paciente vinculado!", Toast.LENGTH_LONG).show();
                                Scheduler.schedulePoll(this, 20);
                            } else {
                                new AlertDialog.Builder(this).setTitle("No se pudo vincular").setMessage(err)
                                        .setPositiveButton("Entendido", null).show();
                            }
                            render();
                        });
                    }).start();
                }).setNegativeButton("Cancelar", null).show();
    }
}
