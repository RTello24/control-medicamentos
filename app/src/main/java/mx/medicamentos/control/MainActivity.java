package mx.medicamentos.control;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final Locale ES = new Locale("es", "MX");
    private int tab = 0;
    private LinearLayout content, banners, tabsRow;
    private TextView subtitle;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Notifier.ensureChannel(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(Ui.PRIMARIO);
        int p = Ui.dp(this, 18);
        header.setPadding(p, p, p, Ui.dp(this, 12));
        header.addView(Ui.text(this, "Mis Medicamentos", 26, Ui.BLANCO, true));
        subtitle = Ui.text(this, "", 16, Ui.ARENA, false);
        subtitle.setOnClickListener(v -> editPatient());
        header.addView(subtitle);

        tabsRow = Ui.row(this);
        tabsRow.setPadding(0, Ui.dp(this, 14), 0, 0);
        String[] names = {"Hoy", "Medicinas", "Historial", "Cuidador"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Button t = Ui.button(this, names[i], Ui.PRIMARIO, Ui.BLANCO);
            t.setTextSize(14);
            t.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            t.setOnClickListener(v -> { tab = idx; render(); });
            LinearLayout.LayoutParams lp = Ui.weight(i == 0 ? 0.8f : 1.1f);
            if (i < names.length - 1) lp.rightMargin = Ui.dp(this, 5);
            tabsRow.addView(t, lp);
        }
        header.addView(tabsRow);
        root.addView(header);
        View franja = new View(this);
        franja.setBackgroundColor(Ui.DORADO);
        root.addView(franja, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 4)));

        ScrollView sv = new ScrollView(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 40));
        banners = new LinearLayout(this);
        banners.setOrientation(LinearLayout.VERTICAL);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        inner.addView(banners);
        inner.addView(content);
        sv.addView(inner);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Scheduler.scheduleNext(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        render();
    }

    // ---------------------------------------------------------------- general

    private void render() {
        String patient = Store.patient(this);
        String date = new SimpleDateFormat("EEEE d 'de' MMMM", ES).format(new java.util.Date());
        date = date.substring(0, 1).toUpperCase(ES) + date.substring(1);
        subtitle.setText(patient.isEmpty() ? date + " · Toca para poner tu nombre" : patient + " · " + date);

        for (int i = 0; i < tabsRow.getChildCount(); i++) {
            Button t = (Button) tabsRow.getChildAt(i);
            boolean on = i == tab;
            t.setBackground(Ui.round(this, on ? Ui.DORADO : 0xFF0D5247, 12));
            t.setTextColor(on ? Ui.VERDE_OSCURO : Ui.BLANCO);
        }
        renderBanners();
        content.removeAllViews();
        if (tab == 0) renderToday();
        else if (tab == 1) renderMeds();
        else if (tab == 2) renderHistory();
        else renderCaregiver();
    }

    private void banner(String msg, String action, View.OnClickListener l) {
        LinearLayout c = Ui.card(this);
        c.setBackground(Ui.round(this, Ui.AMBAR_CLARO, 16));
        c.addView(Ui.text(this, msg, 16, Ui.AMBAR, true));
        Button b = Ui.button(this, action, Ui.AMBAR, Ui.BLANCO);
        b.setOnClickListener(l);
        c.addView(b, Ui.marginTop(this, 10));
        banners.addView(c);
    }

    private void renderBanners() {
        banners.removeAllViews();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) {
            banner("Las notificaciones están desactivadas: la alarma no podrá sonar.", "Activar notificaciones",
                    v -> openSettings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
        }
        if (Build.VERSION.SDK_INT >= 31 && Build.VERSION.SDK_INT < 33) {
            AlarmManager am = getSystemService(AlarmManager.class);
            if (!am.canScheduleExactAlarms()) {
                banner("Permite las alarmas exactas para que suene a la hora correcta.", "Permitir alarmas",
                        v -> openSettings(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName()))));
            }
        }
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
            banner("Permite la pantalla completa para que la alarma aparezca aunque el teléfono esté bloqueado.",
                    "Permitir pantalla completa",
                    v -> openSettings(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:" + getPackageName()))));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            banner("Para que la alarma no falle, quita el ahorro de batería para esta app.", "Quitar ahorro de batería",
                    v -> openSettings(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()))));
        }
    }

    private void openSettings(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private void editPatient() {
        EditText e = Ui.input(this, "Nombre del paciente", Store.patient(this));
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        new AlertDialog.Builder(this).setTitle("Nombre del paciente").setView(padded(e))
                .setPositiveButton("Guardar", (d, w) -> { Store.setPatient(this, e.getText().toString().trim()); render(); })
                .setNegativeButton("Cancelar", null).show();
    }

    private View padded(View v) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private void empty(String title, String body) {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, title, 20, Ui.TINTA, true));
        TextView t = Ui.text(this, body, 16, Ui.GRIS, false);
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(t);
        content.addView(c);
    }

    // ---------------------------------------------------------------- Hoy

    private static class Dose {
        Store.Med med;
        String time;
        long at;
    }

    private void renderToday() {
        List<Store.Med> meds = Store.meds(this);
        List<Dose> doses = new ArrayList<>();
        Calendar today = Calendar.getInstance();
        for (Store.Med m : meds) {
            if (!m.active) continue;
            for (String t : m.times) {
                Dose d = new Dose();
                d.med = m;
                d.time = t;
                d.at = Scheduler.at(t, today);
                doses.add(d);
            }
        }
        Collections.sort(doses, (a, b) -> Long.compare(a.at, b.at));

        if (doses.isEmpty()) {
            empty("Aún no hay medicamentos", "Ve a la pestaña Medicamentos y agrega el primero con sus horarios. La alarma sonará a cada hora programada.");
            Button add = Ui.button(this, "+ Agregar medicamento", Ui.PRIMARIO, Ui.BLANCO);
            add.setOnClickListener(v -> editMed(null));
            content.addView(add);
            return;
        }

        List<Store.Entry> log = Store.entries(this);
        long now = System.currentTimeMillis();
        int taken = 0;
        for (Dose d : doses) {
            Store.Entry e = Store.find(log, d.med.id, d.at);
            if (e != null && Store.TOMADO.equals(e.status)) taken++;
        }
        LinearLayout sum = Ui.card(this);
        sum.addView(Ui.text(this, taken + " de " + doses.size() + " tomas registradas como tomadas hoy", 18, Ui.TINTA, true));
        long next = Scheduler.next(this);
        if (next != Long.MAX_VALUE) {
            Calendar n = Calendar.getInstance();
            n.setTimeInMillis(next);
            boolean isToday = n.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR);
            sum.addView(Ui.text(this, "Próxima alarma: " + (isToday ? "hoy" : "mañana") + " a las " + Scheduler.hhmm(next), 16, Ui.GRIS, false));
        }
        content.addView(sum);

        for (Dose d : doses) {
            Store.Entry e = Store.find(log, d.med.id, d.at);
            LinearLayout c = Ui.card(this);
            LinearLayout top = Ui.row(this);
            TextView time = Ui.text(this, d.time, 26, Ui.PRIMARIO, true);
            time.setMinWidth(Ui.dp(this, 92));
            top.addView(time);
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(Ui.text(this, d.med.name, 20, Ui.TINTA, true));
            String detail = d.med.dose + (d.med.notes.isEmpty() ? "" : (d.med.dose.isEmpty() ? "" : " · ") + d.med.notes);
            if (!detail.isEmpty()) info.addView(Ui.text(this, detail, 15, Ui.GRIS, false));
            top.addView(info, Ui.weight(1));
            c.addView(top);

            TextView chip;
            if (e != null && Store.TOMADO.equals(e.status)) {
                chip = Ui.chip(this, "✓ Tomado a las " + Scheduler.hhmm(e.recorded), Ui.VERDE, Ui.VERDE_CLARO);
            } else if (e != null) {
                chip = Ui.chip(this, "✗ No tomado · " + e.reason, Ui.ROJO, Ui.ROJO_CLARO);
            } else if (d.at <= now) {
                chip = Ui.chip(this, "Pendiente de registrar", Ui.AMBAR, Ui.AMBAR_CLARO);
            } else {
                chip = Ui.chip(this, "Programado", Ui.PRIMARIO, Ui.FONDO_BOTON);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 10);
            c.addView(chip, lp);

            LinearLayout r = Ui.row(this);
            r.setLayoutParams(Ui.marginTop(this, 10));
            if (e == null) {
                Button yes = Ui.button(this, "✓ Lo tomé", Ui.VERDE, Ui.BLANCO);
                Button no = Ui.button(this, "✗ No lo tomé", Ui.ROJO_CLARO, Ui.ROJO);
                yes.setOnClickListener(v -> record(d, Store.TOMADO, ""));
                no.setOnClickListener(v -> Ui.askReason(this, reason -> record(d, Store.OMITIDO, reason)));
                LinearLayout.LayoutParams l1 = Ui.weight(1);
                l1.rightMargin = Ui.dp(this, 10);
                r.addView(yes, l1);
                r.addView(no, Ui.weight(1));
            } else {
                Button change = Ui.button(this, "Corregir registro", Ui.FONDO_BOTON, Ui.PRIMARIO);
                change.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle(d.med.name + " · " + d.time)
                        .setItems(new String[]{"Sí lo tomé", "No lo tomé"}, (dlg, w) -> {
                            if (w == 0) record(d, Store.TOMADO, "");
                            else Ui.askReason(this, reason -> record(d, Store.OMITIDO, reason));
                        }).setNegativeButton("Cancelar", null).show());
                r.addView(change, Ui.weight(1));
            }
            c.addView(r);
            content.addView(c);
        }
    }

    private void record(Dose d, String status, String reason) {
        Store.record(this, d.med, d.at, status, reason);
        Notifier.cancelIfDone(this, d.at);
        Toast.makeText(this, Store.TOMADO.equals(status) ? "Registrado: tomado" : "Registrado: no tomado",
                Toast.LENGTH_SHORT).show();
        render();
    }

    // ---------------------------------------------------------------- Medicamentos

    private void renderMeds() {
        Button add = Ui.button(this, "+ Agregar medicamento", Ui.PRIMARIO, Ui.BLANCO);
        add.setOnClickListener(v -> editMed(null));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 12);
        content.addView(add, lp);

        List<Store.Med> meds = Store.meds(this);
        if (meds.isEmpty()) {
            empty("Sin medicamentos", "Agrega cada medicamento con su dosis y los horarios en que debe tomarse.");
        }
        for (Store.Med m : meds) {
            LinearLayout c = Ui.card(this);
            if (!m.active) c.setAlpha(0.6f);
            c.addView(Ui.text(this, m.name, 21, Ui.TINTA, true));
            if (!m.dose.isEmpty()) c.addView(Ui.text(this, m.dose, 16, Ui.GRIS, false));
            if (!m.notes.isEmpty()) c.addView(Ui.text(this, m.notes, 15, Ui.GRIS, false));
            TextView times = Ui.text(this, "⏰ " + String.join("   ", m.times) + (m.active ? "" : "  (en pausa)"),
                    18, Ui.PRIMARIO, true);
            times.setPadding(0, Ui.dp(this, 8), 0, 0);
            c.addView(times);
            c.setOnClickListener(v -> editMed(m));
            TextView hint = Ui.text(this, "Toca para editar", 13, Ui.GRIS, false);
            hint.setGravity(Gravity.END);
            c.addView(hint);
            content.addView(c);
        }

        LinearLayout test = Ui.card(this);
        test.addView(Ui.text(this, "Probar la alarma", 18, Ui.TINTA, true));
        test.addView(Ui.text(this, "Sonará en 10 segundos. Puedes bloquear el teléfono para comprobar que aparece.", 15, Ui.GRIS, false));
        Button tb = Ui.button(this, "Probar alarma", Ui.FONDO_BOTON, Ui.PRIMARIO);
        tb.setOnClickListener(v -> {
            Scheduler.test(this, 10);
            Toast.makeText(this, "La alarma de prueba sonará en 10 segundos", Toast.LENGTH_LONG).show();
        });
        test.addView(tb, Ui.marginTop(this, 10));
        content.addView(test);
    }

    private void editMed(Store.Med original) {
        final boolean isNew = original == null;
        final List<String> times = new ArrayList<>(isNew ? new ArrayList<>() : original.times);

        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        v.setPadding(p, p / 2, p, 0);

        EditText name = Ui.input(this, "Nombre (ej. Metformina)", isNew ? "" : original.name);
        EditText dose = Ui.input(this, "Dosis (ej. 850 mg, 1 tableta)", isNew ? "" : original.dose);
        EditText notes = Ui.input(this, "Indicaciones (ej. con alimentos)", isNew ? "" : original.notes);
        v.addView(name);
        v.addView(dose);
        v.addView(notes);

        TextView lbl = Ui.text(this, "Horarios", 18, Ui.TINTA, true);
        lbl.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
        v.addView(lbl);
        LinearLayout timesBox = new LinearLayout(this);
        timesBox.setOrientation(LinearLayout.VERTICAL);
        v.addView(timesBox);

        final Runnable[] redraw = new Runnable[1];
        redraw[0] = () -> {
            timesBox.removeAllViews();
            Collections.sort(times);
            if (times.isEmpty()) timesBox.addView(Ui.text(this, "Sin horarios todavía", 15, Ui.GRIS, false));
            for (String t : new ArrayList<>(times)) {
                LinearLayout r = Ui.row(this);
                r.addView(Ui.text(this, "⏰ " + t, 20, Ui.PRIMARIO, true), Ui.weight(1));
                Button del = Ui.button(this, "Quitar", Ui.ROJO_CLARO, Ui.ROJO);
                del.setMinHeight(Ui.dp(this, 40));
                del.setOnClickListener(x -> { times.remove(t); redraw[0].run(); });
                r.addView(del);
                r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                timesBox.addView(r);
            }
        };
        redraw[0].run();

        Button addTime = Ui.button(this, "+ Agregar horario", Ui.FONDO_BOTON, Ui.PRIMARIO);
        addTime.setOnClickListener(x -> new TimePickerDialog(this, (tp, h, mi) -> {
            String t = String.format(Locale.US, "%02d:%02d", h, mi);
            if (!times.contains(t)) times.add(t);
            redraw[0].run();
        }, 8, 0, false).show());
        v.addView(addTime, Ui.marginTop(this, 8));

        Button every = Ui.button(this, "Cada cierto número de horas…", Ui.FONDO_BOTON, Ui.PRIMARIO);
        every.setOnClickListener(x -> {
            final int[] hours = {4, 6, 8, 12, 24};
            new AlertDialog.Builder(this).setTitle("¿Cada cuántas horas?")
                    .setItems(new String[]{"Cada 4 horas", "Cada 6 horas", "Cada 8 horas", "Cada 12 horas", "Una vez al día"},
                            (d, w) -> {
                                Toast.makeText(this, "Elige la hora de la primera toma", Toast.LENGTH_SHORT).show();
                                new TimePickerDialog(this, (tp, h, mi) -> {
                                    times.clear();
                                    for (int k = 0; k < 24 / hours[w]; k++) {
                                        int hh = (h + k * hours[w]) % 24;
                                        times.add(String.format(Locale.US, "%02d:%02d", hh, mi));
                                    }
                                    redraw[0].run();
                                }, 8, 0, false).show();
                            }).show();
        });
        v.addView(every, Ui.marginTop(this, 8));

        android.widget.CheckBox active = new android.widget.CheckBox(this);
        active.setText("Alarma activa");
        active.setTextSize(17);
        active.setChecked(isNew || original.active);
        v.addView(active, Ui.marginTop(this, 10));

        ScrollView sv = new ScrollView(this);
        sv.addView(v);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Nuevo medicamento" : "Editar medicamento")
                .setView(sv)
                .setPositiveButton("Guardar", null)
                .setNegativeButton("Cancelar", null);
        if (!isNew) {
            b.setNeutralButton("Eliminar", (d, w) -> new AlertDialog.Builder(this)
                    .setTitle("¿Eliminar " + original.name + "?")
                    .setMessage("Ya no sonará su alarma. El historial se conserva.")
                    .setPositiveButton("Eliminar", (d2, w2) -> {
                        List<Store.Med> list = Store.meds(this);
                        List<Store.Med> keep = new ArrayList<>();
                        for (Store.Med m : list) if (m.id != original.id) keep.add(m);
                        Store.saveMeds(this, keep);
                        Scheduler.scheduleNext(this);
                        render();
                    })
                    .setNegativeButton("Cancelar", null).show());
        }
        AlertDialog dlg = b.create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) { name.setError("Escribe el nombre"); return; }
            if (times.isEmpty()) {
                Toast.makeText(this, "Agrega al menos un horario", Toast.LENGTH_SHORT).show();
                return;
            }
            List<Store.Med> list = Store.meds(this);
            Store.Med m;
            if (isNew) {
                m = new Store.Med();
                m.id = System.currentTimeMillis();
                list.add(m);
            } else {
                m = null;
                for (Store.Med it : list) if (it.id == original.id) m = it;
                if (m == null) { m = original; list.add(m); }
            }
            m.name = n;
            m.dose = dose.getText().toString().trim();
            m.notes = notes.getText().toString().trim();
            m.times = new ArrayList<>(times);
            m.active = active.isChecked();
            Store.saveMeds(this, list);
            Scheduler.scheduleNext(this);
            dlg.dismiss();
            render();
        });
    }

    // ---------------------------------------------------------------- Historial

    private void renderHistory() {
        List<Store.Entry> log = Store.entries(this);
        List<Store.Med> meds = Store.meds(this);
        long now = System.currentTimeMillis();

        // Resumen de los últimos 7 días (incluye tomas sin registrar).
        int ok = 0, missed = 0, unregistered = 0;
        Calendar day = Calendar.getInstance();
        for (int d = 0; d < 7; d++) {
            for (Store.Med m : meds) {
                if (!m.active) continue;
                for (String t : m.times) {
                    long at = Scheduler.at(t, day);
                    if (at > now || at < m.id) continue;
                    Store.Entry e = Store.find(log, m.id, at);
                    if (e == null) unregistered++;
                }
            }
            day.add(Calendar.DAY_OF_YEAR, -1);
        }
        long weekAgo = now - 7L * 24 * 3600 * 1000;
        for (Store.Entry e : log) {
            if (e.scheduled < weekAgo || e.scheduled > now + 60000) continue;
            if (Store.TOMADO.equals(e.status)) ok++; else missed++;
        }
        int total = ok + missed + unregistered;

        LinearLayout sum = Ui.card(this);
        sum.addView(Ui.text(this, "Últimos 7 días", 15, Ui.GRIS, true));
        sum.addView(Ui.text(this, total == 0 ? "—" : Math.round(ok * 100f / total) + "% de apego", 34, Ui.PRIMARIO, true));
        LinearLayout r = Ui.row(this);
        r.addView(Ui.chip(this, "✓ " + ok + " tomadas", Ui.VERDE, Ui.VERDE_CLARO));
        TextView c2 = Ui.chip(this, "✗ " + missed + " no tomadas", Ui.ROJO, Ui.ROJO_CLARO);
        TextView c3 = Ui.chip(this, unregistered + " sin registro", Ui.AMBAR, Ui.AMBAR_CLARO);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(this, 6);
        r.addView(c2, gap);
        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(gap);
        r.addView(c3, gap2);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.addView(r);
        hs.setPadding(0, Ui.dp(this, 8), 0, 0);
        sum.addView(hs);
        Button share = Ui.button(this, "Compartir historial (médico / familiar)", Ui.PRIMARIO, Ui.BLANCO);
        share.setOnClickListener(v -> shareHistory(log));
        sum.addView(share, Ui.marginTop(this, 12));
        content.addView(sum);

        if (log.isEmpty()) {
            empty("Sin registros", "Aquí aparecerá cada toma marcada como tomada o no tomada, con su motivo.");
            return;
        }

        List<Store.Entry> sorted = new ArrayList<>(log);
        Collections.sort(sorted, (a, b) -> Long.compare(b.scheduled, a.scheduled));
        SimpleDateFormat dayFmt = new SimpleDateFormat("EEEE d 'de' MMMM", ES);
        String lastDay = "";
        LinearLayout card = null;
        int shown = 0;
        for (Store.Entry e : sorted) {
            if (shown++ >= 300) break;
            String dname = dayFmt.format(new java.util.Date(e.scheduled));
            if (!dname.equals(lastDay)) {
                lastDay = dname;
                TextView h = Ui.text(this, dname.substring(0, 1).toUpperCase(ES) + dname.substring(1), 17, Ui.TINTA, true);
                h.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, Ui.dp(this, 6));
                content.addView(h);
                card = Ui.card(this);
                content.addView(card);
            }
            boolean took = Store.TOMADO.equals(e.status);
            LinearLayout line = Ui.row(this);
            line.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            TextView t = Ui.text(this, Scheduler.hhmm(e.scheduled), 17, Ui.PRIMARIO, true);
            t.setMinWidth(Ui.dp(this, 62));
            line.addView(t);
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(Ui.text(this, e.medName + (e.dose.isEmpty() ? "" : " · " + e.dose), 16, Ui.TINTA, false));
            info.addView(Ui.text(this, took ? "✓ Tomado (" + Scheduler.hhmm(e.recorded) + ")" : "✗ No tomado: " + e.reason,
                    15, took ? Ui.VERDE : Ui.ROJO, true));
            line.addView(info, Ui.weight(1));
            card.addView(line);
        }
    }

    private void shareHistory(List<Store.Entry> log) {
        List<Store.Entry> sorted = new ArrayList<>(log);
        Collections.sort(sorted, (a, b) -> Long.compare(b.scheduled, a.scheduled));
        SimpleDateFormat f = new SimpleDateFormat("dd/MM/yyyy HH:mm", ES);
        StringBuilder sb = new StringBuilder();
        String patient = Store.patient(this);
        sb.append("Registro de medicamentos").append(patient.isEmpty() ? "" : " — " + patient).append("\n\n");
        sb.append("Medicamentos actuales:\n");
        for (Store.Med m : Store.meds(this)) {
            sb.append("• ").append(m.name);
            if (!m.dose.isEmpty()) sb.append(" ").append(m.dose);
            sb.append(" — ").append(String.join(", ", m.times));
            if (!m.notes.isEmpty()) sb.append(" (").append(m.notes).append(")");
            sb.append("\n");
        }
        sb.append("\nTomas (más recientes primero):\n");
        int n = 0;
        for (Store.Entry e : sorted) {
            if (n++ >= 500) break;
            sb.append(f.format(new java.util.Date(e.scheduled))).append(" — ").append(e.medName);
            if (!e.dose.isEmpty()) sb.append(" ").append(e.dose);
            sb.append(": ").append(Store.TOMADO.equals(e.status) ? "TOMADO" : "NO TOMADO (" + e.reason + ")").append("\n");
        }
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Registro de medicamentos")
                .putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(i, "Compartir historial"));
    }

    // ---------------------------------------------------------------- Cuidador

    private android.widget.CheckBox check(String label, boolean on) {
        android.widget.CheckBox cb = new android.widget.CheckBox(this);
        cb.setText(label);
        cb.setTextSize(16);
        cb.setTextColor(Ui.TINTA);
        cb.setChecked(on);
        cb.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        return cb;
    }

    private void askSms() {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 2);
        }
    }

    private void openWhatsapp(String text) {
        try {
            startActivity(Caregiver.whatsapp(this, text));
        } catch (Exception e) {
            Toast.makeText(this, "No se encontró WhatsApp en este teléfono", Toast.LENGTH_LONG).show();
        }
    }

    private void showReport(String title, String text) {
        TextView t = Ui.text(this, text, 15, Ui.TINTA, false);
        t.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(this);
        sv.addView(padded(t));
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(title).setView(sv)
                .setNegativeButton("Cerrar", null)
                .setNeutralButton("Compartir", (d, w) -> startActivity(Intent.createChooser(
                        new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                        "Compartir informe")));
        if (Caregiver.configured(this)) b.setPositiveButton("WhatsApp", (d, w) -> openWhatsapp(text));
        b.show();
    }

    private void renderCaregiver() {
        // --- Datos del cuidador
        LinearLayout who = Ui.card(this);
        who.addView(Ui.text(this, "Cuidador o familiar", 20, Ui.TINTA, true));
        who.addView(Ui.text(this, "Recibirá avisos si una toma no se confirma y el informe diario.", 15, Ui.GRIS, false));
        EditText name = Ui.input(this, "Nombre (ej. Ana, hija)", Caregiver.name(this));
        EditText tel = Ui.input(this, "Celular a 10 dígitos", Caregiver.phone(this));
        tel.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        who.addView(name, Ui.marginTop(this, 8));
        who.addView(tel);
        Button save = Ui.button(this, "Guardar cuidador", Ui.PRIMARIO, Ui.BLANCO);
        save.setOnClickListener(v -> {
            String d = Caregiver.digits(tel.getText().toString());
            if (d.length() < 10) { tel.setError("Escribe un celular de 10 dígitos"); return; }
            Caregiver.set(this, "nombre", name.getText().toString().trim());
            Caregiver.set(this, "tel", tel.getText().toString().trim());
            if (Caregiver.smsOn(this)) askSms();
            Scheduler.scheduleNext(this);
            Toast.makeText(this, "Cuidador guardado", Toast.LENGTH_SHORT).show();
            render();
        });
        who.addView(save, Ui.marginTop(this, 10));
        content.addView(who);

        boolean ready = Caregiver.configured(this);

        // --- Avisos
        LinearLayout av = Ui.card(this);
        av.addView(Ui.text(this, "Avisos al cuidador", 20, Ui.TINTA, true));
        final int[] opts = {0, 15, 30, 60, 120};
        final String[] labels = {"No avisar", "15 minutos", "30 minutos", "1 hora", "2 horas"};
        int cur = Caregiver.delay(this);
        String curLabel = labels[0];
        for (int i = 0; i < opts.length; i++) if (opts[i] == cur) curLabel = labels[i];
        av.addView(Ui.text(this, "Avisar si no confirma la toma después de:", 16, Ui.TINTA, false), Ui.marginTop(this, 8));
        Button delayBtn = Ui.button(this, curLabel, Ui.FONDO_BOTON, Ui.PRIMARIO);
        delayBtn.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Tiempo de espera")
                .setItems(labels, (d, w) -> { Caregiver.set(this, "espera", opts[w]); render(); }).show());
        av.addView(delayBtn, Ui.marginTop(this, 6));
        android.widget.CheckBox missed = check("Avisar en cuanto marque \"No lo tomé\"", Caregiver.onMissed(this));
        missed.setOnCheckedChangeListener((b, on) -> Caregiver.set(this, "avisarOmitida", on));
        av.addView(missed, Ui.marginTop(this, 6));
        android.widget.CheckBox sms = check("Enviar automáticamente por SMS", Caregiver.smsOn(this));
        sms.setOnCheckedChangeListener((b, on) -> { Caregiver.set(this, "sms", on); if (on) askSms(); render(); });
        av.addView(sms);
        String how = Caregiver.smsOn(this)
                ? (Caregiver.canSms(this)
                    ? "El SMS se envía solo, sin tocar nada (usa el saldo o plan del teléfono). Además verás una notificación con botón para mandarlo por WhatsApp."
                    : "Falta el permiso de SMS. Sin él, solo verás una notificación con botón para mandarlo por WhatsApp.")
                : "Verás una notificación con botón para mandar el aviso por WhatsApp (requiere un toque).";
        av.addView(Ui.text(this, how, 14, Caregiver.smsOn(this) && !Caregiver.canSms(this) ? Ui.ROJO : Ui.GRIS, false));
        if (Caregiver.smsOn(this) && !Caregiver.canSms(this)) {
            Button perm = Ui.button(this, "1. Pedir permiso de SMS", Ui.DORADO, Ui.VERDE_OSCURO);
            perm.setOnClickListener(v -> askSms());
            av.addView(perm, Ui.marginTop(this, 8));
            LinearLayout steps = new LinearLayout(this);
            steps.setOrientation(LinearLayout.VERTICAL);
            steps.setBackground(Ui.round(this, Ui.AMBAR_CLARO, 12));
            int sp = Ui.dp(this, 12);
            steps.setPadding(sp, sp, sp, sp);
            steps.addView(Ui.text(this, "Si no aparece el aviso o \"Permitir\" sale en gris (Android 15 o más reciente):", 15, Ui.AMBAR, true));
            steps.addView(Ui.text(this, "a) Toca el botón 2 para abrir la información de la app.\n"
                    + "b) Toca los 3 puntos ⋮ arriba a la derecha → \"Permitir ajustes restringidos\" y confirma con tu PIN o huella.\n"
                    + "c) Entra a Permisos → SMS → Permitir.\n"
                    + "d) Regresa a la app.", 15, Ui.TINTA, false));
            Button info = Ui.button(this, "2. Abrir información de la app", Ui.FONDO_BOTON, Ui.PRIMARIO);
            info.setOnClickListener(v -> openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))));
            steps.addView(info, Ui.marginTop(this, 10));
            av.addView(steps, Ui.marginTop(this, 10));
        }
        if (ready) {
            LinearLayout r = Ui.row(this);
            r.setLayoutParams(Ui.marginTop(this, 10));
            String test = "Prueba de Mis Medicamentos: así recibirás los avisos de " +
                    (Store.patient(this).isEmpty() ? "tu familiar" : Store.patient(this)) + ".";
            Button tSms = Ui.button(this, "Probar SMS", Ui.FONDO_BOTON, Ui.PRIMARIO);
            tSms.setOnClickListener(v -> {
                askSms();
                boolean ok = Caregiver.sendSms(this, test);
                Toast.makeText(this, ok ? "SMS de prueba enviado" : "No se pudo enviar (revisa el permiso de SMS)", Toast.LENGTH_LONG).show();
                render();
            });
            Button tWa = Ui.button(this, "Probar WhatsApp", Ui.FONDO_BOTON, Ui.PRIMARIO);
            tWa.setOnClickListener(v -> openWhatsapp(test));
            LinearLayout.LayoutParams l1 = Ui.weight(1);
            l1.rightMargin = Ui.dp(this, 8);
            r.addView(tSms, l1);
            r.addView(tWa, Ui.weight(1));
            av.addView(r);
        }
        if (!ready) av.setAlpha(0.55f);
        content.addView(av);

        // --- Informe diario
        LinearLayout inf = Ui.card(this);
        inf.addView(Ui.text(this, "Informe automático cada 24 h", 20, Ui.TINTA, true));
        inf.addView(Ui.text(this, "Resume las tomas del día: tomadas, no tomadas con su motivo y sin registrar, con el % de apego.", 15, Ui.GRIS, false));
        android.widget.CheckBox on = check("Generar informe diario", Caregiver.reportOn(this));
        on.setOnCheckedChangeListener((b, v) -> { Caregiver.set(this, "informe", v); Scheduler.scheduleReport(this); });
        inf.addView(on, Ui.marginTop(this, 6));
        Button hour = Ui.button(this, "Hora del informe: " + Caregiver.reportTime(this), Ui.FONDO_BOTON, Ui.PRIMARIO);
        hour.setOnClickListener(v -> {
            String[] hp = Caregiver.reportTime(this).split(":");
            new TimePickerDialog(this, (tp, h, mi) -> {
                Caregiver.set(this, "informeHora", String.format(Locale.US, "%02d:%02d", h, mi));
                Scheduler.scheduleReport(this);
                render();
            }, Integer.parseInt(hp[0]), Integer.parseInt(hp[1]), false).show();
        });
        inf.addView(hour, Ui.marginTop(this, 6));
        android.widget.CheckBox isms = check("Enviarlo al cuidador por SMS", Caregiver.reportSms(this));
        isms.setOnCheckedChangeListener((b, v) -> { Caregiver.set(this, "informeSms", v); if (v) askSms(); });
        inf.addView(isms);
        Button now = Ui.button(this, "Ver informe de hoy", Ui.PRIMARIO, Ui.BLANCO);
        now.setOnClickListener(v -> {
            long t = System.currentTimeMillis();
            showReport("Informe de hoy", Report.build(this, t - 24L * 3600 * 1000, t + 60000));
        });
        inf.addView(now, Ui.marginTop(this, 10));

        List<String[]> saved = Report.saved(this);
        if (!saved.isEmpty()) {
            inf.addView(Ui.text(this, "Informes anteriores", 16, Ui.TINTA, true), Ui.marginTop(this, 14));
            int n = 0;
            for (String[] rp : saved) {
                if (n++ >= 14) break;
                TextView it = Ui.text(this, "📄 " + rp[0], 16, Ui.PRIMARIO, false);
                it.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
                it.setOnClickListener(v -> showReport("Informe · " + rp[0], rp[1]));
                inf.addView(it);
            }
        }
        content.addView(inf);

        // --- Bitácora
        List<String[]> logs = Caregiver.logs(this);
        if (!logs.isEmpty()) {
            LinearLayout lg = Ui.card(this);
            lg.addView(Ui.text(this, "Últimos avisos", 18, Ui.TINTA, true));
            int n = 0;
            for (String[] l : logs) {
                if (n++ >= 10) break;
                TextView h = Ui.text(this, l[0], 14, Ui.GRIS, true);
                h.setPadding(0, Ui.dp(this, 8), 0, 0);
                lg.addView(h);
                lg.addView(Ui.text(this, l[1], 14, Ui.TINTA, false));
            }
            content.addView(lg);
        }
    }
}
