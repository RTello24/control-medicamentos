package mx.medicamentos.control;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Utilidades para construir la interfaz con letras grandes y botones claros. */
public class Ui {

    public static final int PRIMARIO = 0xFF006657;
    public static final int TINTA = 0xFF10312B;
    public static final int GRIS = 0xFF5E625F;
    public static final int VERDE = 0xFF235B4E;
    public static final int VERDE_CLARO = 0xFFDCEDE8;
    public static final int ROJO = 0xFF9F2241;
    public static final int ROJO_CLARO = 0xFFF5E1E6;
    public static final int AMBAR = 0xFF7A5A2B;
    public static final int AMBAR_CLARO = 0xFFF3EBDD;
    public static final int BLANCO = 0xFFFFFFFF;
    public static final int FONDO_BOTON = 0xFFEFE7D7;
    public static final int DORADO = 0xFFBC955C;
    public static final int ARENA = 0xFFDDC9A3;
    public static final int VERDE_OSCURO = 0xFF10312B;

    public static final String[] MOTIVOS = {
            "Lo olvidé",
            "Me sentí mal / efectos secundarios",
            "Se me terminó el medicamento",
            "No lo traía conmigo",
            "Estaba dormido(a)",
            "Indicación del médico",
            "Otro motivo…"
    };

    public interface OnText { void run(String s); }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static Button button(Context c, String s, int bg, int fg) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(round(c, bg, 12));
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setStateListAnimator(null);
        return b;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(c, BLANCO, 16));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 12);
        l.setLayoutParams(lp);
        l.setElevation(dp(c, 1));
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams marginTop(Context c, int dpTop) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, dpTop);
        return lp;
    }

    public static TextView chip(Context c, String s, int fg, int bg) {
        TextView t = text(c, s, 14, fg, true);
        t.setBackground(round(c, bg, 20));
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        return t;
    }

    public static EditText input(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    /** Pregunta por qué no se tomó el medicamento. */
    public static void askReason(final Activity a, final OnText done) {
        new AlertDialog.Builder(a)
                .setTitle("¿Por qué no lo tomaste?")
                .setItems(MOTIVOS, (d, which) -> {
                    if (which == MOTIVOS.length - 1) {
                        final EditText e = input(a, "Escribe el motivo", "");
                        int p = dp(a, 20);
                        LinearLayout box = new LinearLayout(a);
                        box.setPadding(p, p / 2, p, 0);
                        box.addView(e, new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                        new AlertDialog.Builder(a)
                                .setTitle("Otro motivo")
                                .setView(box)
                                .setPositiveButton("Guardar", (d2, w2) -> {
                                    String s = e.getText().toString().trim();
                                    done.run(s.isEmpty() ? "Otro motivo" : s);
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    } else {
                        done.run(MOTIVOS[which]);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
