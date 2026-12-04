package mx.medicamentos.control;

import android.content.Context;

/** Este teléfono es del paciente o del cuidador. */
public class Mode {
    public static final String PACIENTE = "paciente";
    public static final String CUIDADOR = "cuidador";

    public static String get(Context c) {
        String m = c.getSharedPreferences("modo", Context.MODE_PRIVATE).getString("modo", "");
        if (m.isEmpty() && !Store.meds(c).isEmpty()) {
            // Quien ya usaba la app antes de esta versión es paciente.
            set(c, PACIENTE);
            return PACIENTE;
        }
        return m;
    }

    public static void set(Context c, String m) {
        c.getSharedPreferences("modo", Context.MODE_PRIVATE).edit().putString("modo", m).apply();
    }

    public static boolean caregiver(Context c) { return CUIDADOR.equals(get(c)); }
}
