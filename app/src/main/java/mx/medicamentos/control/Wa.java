package mx.medicamentos.control;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** WhatsApp a un toque y el bloque de datos que viaja dentro del mensaje. */
public class Wa {

    public static final String MARK = "#MM1:";

    public static String encode(JSONObject data) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            GZIPOutputStream gz = new GZIPOutputStream(bos);
            gz.write(data.toString().getBytes(StandardCharsets.UTF_8));
            gz.close();
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP | Base64.URL_SAFE);
        } catch (Exception e) {
            return "";
        }
    }

    /** Busca el bloque de datos en un texto compartido. Devuelve null si no hay. */
    public static JSONObject decode(String text) {
        if (text == null) return null;
        int i = text.indexOf(MARK);
        if (i < 0) return null;
        int start = i + MARK.length();
        int end = start;
        while (end < text.length() && !Character.isWhitespace(text.charAt(end))) end++;
        try {
            byte[] raw = Base64.decode(text.substring(start, end), Base64.NO_WRAP | Base64.URL_SAFE);
            GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(raw));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = gz.read(buf)) > 0) out.write(buf, 0, n);
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    /** Mensaje legible + datos para que la app del cuidador se actualice. */
    public static String withData(String readable, JSONObject data) {
        return readable + "\n\n— Datos para la app Mis Medicamentos del cuidador (no editar) —\n"
                + MARK + encode(data);
    }

    public static String intl(String phone) {
        String d = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (d.length() == 10) d = "52" + d;
        return d;
    }

    /** Abre el chat de ese número con el texto escrito. */
    public static Intent toNumber(String phone, String text) {
        return new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/" + intl(phone) + "?text=" + Uri.encode(text)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Abre WhatsApp para elegir a quién enviar el texto. */
    public static Intent pick(String text) {
        return new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
                .setPackage("com.whatsapp")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static void open(Context c, Intent i) {
        try {
            c.startActivity(i);
        } catch (Exception e) {
            try {
                Intent any = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, i.getStringExtra(Intent.EXTRA_TEXT) != null
                                ? i.getStringExtra(Intent.EXTRA_TEXT) : String.valueOf(i.getData()));
                c.startActivity(Intent.createChooser(any, "Enviar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e2) {
                Toast.makeText(c, "No se encontró WhatsApp en este teléfono", Toast.LENGTH_LONG).show();
            }
        }
    }
}
