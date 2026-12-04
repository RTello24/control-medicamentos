package mx.medicamentos.control;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** Recibe un mensaje de WhatsApp compartido (Compartir → Mis Medicamentos) en el celular del cuidador. */
public class ImportActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String text = getIntent() == null ? null : getIntent().getStringExtra(Intent.EXTRA_TEXT);
        if (!Mode.caregiver(this)) {
            Toast.makeText(this, "Esto se usa en el celular del cuidador (modo cuidador).", Toast.LENGTH_LONG).show();
        } else {
            String n = Care.importText(this, text);
            Toast.makeText(this, n == null ? "Ese mensaje no trae datos de Mis Medicamentos"
                    : "Información de " + n + " actualizada", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, CaregiverActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        }
        finish();
    }
}
