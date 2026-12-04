# Mis Medicamentos

App Android para controlar la toma de medicamentos.

- Registra cada medicamento con dosis, indicaciones y horarios (o "cada N horas").
- Alarma que suena a cada hora, aunque la app esté cerrada o el teléfono bloqueado.
- Desde la alarma: **Ya lo tomé**, **No lo tomé** (con motivo) o **Posponer 10 min**.
- Pestaña *Hoy* con el estado de cada toma y *Historial* con % de apego y opción de compartirlo.
- **Modo cuidador**: el cuidador instala la misma app, elige "Soy cuidador" y se vincula con el paciente por
  Bluetooth (código de 6 números). Ve las tomas de hoy, el historial, recibe avisos y un informe cada 24 h.
- Sin internet ni servidores: los datos viajan por **Bluetooth** cuando los celulares están cerca, o dentro de
  los mensajes de **WhatsApp a un toque** que envía el paciente (el cuidador los comparte con su app).
- El paciente no ve los datos del cuidador.

## Descargar

En la sección **Releases** de este repositorio está `MisMedicamentos.apk`. GitHub lo compila
automáticamente cada vez que se sube un cambio a `main` (pestaña *Actions*).

Nota: `app/firma.keystore` es una llave de firma de uso personal (contraseña `android`) para que cada
versión nueva se instale encima de la anterior sin borrar los datos. No la uses para publicar en Play Store.
