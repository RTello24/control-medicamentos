package mx.medicamentos.control;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Pantalla completa que aparece al sonar la alarma, incluso con el teléfono bloqueado. */
public class AlarmActivity extends Activity {

    private long at;
    private boolean test;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        load(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        load(intent);
    }

    private void load(Intent i) {
        at = i.getLongExtra(Scheduler.EXTRA_AT, 0);
        test = i.getBooleanExtra("test", false);
        render();
        if (!test && i.getBooleanExtra("preguntarMotivo", false)) {
            Ui.askReason(this, reason -> {
                StringBuilder names = new StringBuilder();
                for (Store.Med m : Scheduler.pendingAt(this, at)) {
                    Store.record(this, m, at, Store.OMITIDO, reason);
                    if (names.length() > 0) names.append(", ");
                    names.append(m.name);
                }
                afterRecord(missedText(names.toString(), reason));
            });
        }
    }

    private void render() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        root.setPadding(p, Ui.dp(this, 36), p, p);
        root.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.PRIMARIO, Ui.VERDE_OSCURO}));

        TextView hour = Ui.text(this, Scheduler.hhmm(test ? System.currentTimeMillis() : at), 64, Ui.BLANCO, true);
        hour.setGravity(Gravity.CENTER);
        root.addView(hour);
        TextView sub = Ui.text(this, test ? "Prueba de alarma" : "Es hora de tomar tu medicamento", 20, Ui.ARENA, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, Ui.dp(this, 20));
        root.addView(sub);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        if (test) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, "Si escuchas la alarma y ves esta pantalla, todo funciona bien.", 18, Ui.TINTA, false));
            list.addView(card);
        } else {
            List<Store.Entry> log = Store.entries(this);
            List<Store.Med> due = Scheduler.dueAt(this, at);
            if (due.isEmpty()) {
                LinearLayout card = Ui.card(this);
                card.addView(Ui.text(this, "No hay medicamentos programados a esta hora.", 18, Ui.TINTA, false));
                list.addView(card);
            }
            for (Store.Med m : due) list.addView(medCard(m, Store.find(log, m.id, at)));
        }

        LinearLayout bottom = Ui.row(this);
        bottom.setPadding(0, Ui.dp(this, 12), 0, 0);
        if (!test) {
            Button snooze = Ui.button(this, "Posponer 10 min", Ui.DORADO, Ui.VERDE_OSCURO);
            snooze.setOnClickListener(v -> {
                Notifier.cancel(this, at);
                Scheduler.snooze(this, at, 10);
                finish();
            });
            LinearLayout.LayoutParams lp = Ui.weight(1);
            lp.rightMargin = Ui.dp(this, 10);
            bottom.addView(snooze, lp);
        }
        Button close = Ui.button(this, test ? "Detener prueba" : "Silenciar", Ui.FONDO_BOTON, Ui.PRIMARIO);
        close.setOnClickListener(v -> {
            if (test) Notifier.cancelTest(this); else Notifier.cancel(this, at);
            finish();
        });
        bottom.addView(close, Ui.weight(1));
        root.addView(bottom);

        setContentView(root);
    }

    private LinearLayout medCard(Store.Med m, Store.Entry e) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, m.name, 24, Ui.TINTA, true));
        if (!m.dose.isEmpty()) card.addView(Ui.text(this, m.dose, 19, Ui.GRIS, false));
        if (!m.notes.isEmpty()) card.addView(Ui.text(this, m.notes, 16, Ui.GRIS, false));

        if (e != null) {
            boolean ok = Store.TOMADO.equals(e.status);
            TextView chip = Ui.chip(this, ok ? "✓ Tomado" : "✗ No tomado: " + e.reason,
                    ok ? Ui.VERDE : Ui.ROJO, ok ? Ui.VERDE_CLARO : Ui.ROJO_CLARO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 10);
            card.addView(chip, lp);
            return card;
        }

        LinearLayout r = Ui.row(this);
        Button yes = Ui.button(this, "✓ Ya lo tomé", Ui.VERDE, Ui.BLANCO);
        Button no = Ui.button(this, "✗ No lo tomé", Ui.ROJO_CLARO, Ui.ROJO);
        yes.setOnClickListener(v -> {
            Store.record(this, m, at, Store.TOMADO, "");
            afterRecord(null);
        });
        no.setOnClickListener(v -> Ui.askReason(this, reason -> {
            Store.record(this, m, at, Store.OMITIDO, reason);
            afterRecord(missedText(m.name + (m.dose.isEmpty() ? "" : " " + m.dose), reason));
        }));
        LinearLayout.LayoutParams lp = Ui.weight(1);
        lp.rightMargin = Ui.dp(this, 10);
        r.addView(yes, lp);
        r.addView(no, Ui.weight(1));
        r.setLayoutParams(Ui.marginTop(this, 12));
        card.addView(r);
        return card;
    }

    private String missedText(String meds, String reason) {
        String who = Store.patient(this).isEmpty() ? "El paciente" : Store.patient(this);
        return who + " no tomó " + meds + " de las " + Scheduler.hhmm(at) + ". Motivo: " + reason + ".";
    }

    private void afterRecord(String missed) {
        Notifier.cancelIfDone(this, at);
        render();
        boolean done = Scheduler.pendingAt(this, at).isEmpty();
        if (missed != null && Link.has(this)) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("¿Avisar a tu cuidador?")
                    .setMessage("Se abrirá WhatsApp con el mensaje listo; solo toca Enviar.")
                    .setPositiveButton("Enviar por WhatsApp", (d, w) -> {
                        Wa.open(this, Link.whatsapp(this, missed));
                        if (done) finish();
                    })
                    .setNegativeButton("Ahora no", (d, w) -> { if (done) finish(); })
                    .setCancelable(false)
                    .show();
            return;
        }
        if (done) {
            new Handler(Looper.getMainLooper()).postDelayed(this::finish, 1200);
        }
    }
}
