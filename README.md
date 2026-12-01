# Mis Medicamentos

App Android para controlar la toma de medicamentos.

- Registra cada medicamento con dosis, indicaciones y horarios (o "cada N horas").
- Alarma que suena a cada hora, aunque la app esté cerrada o el teléfono bloqueado.
- Desde la alarma: **Ya lo tomé**, **No lo tomé** (con motivo) o **Posponer 10 min**.
- Pestaña *Hoy* con el estado de cada toma y *Historial* con % de apego y opción de compartirlo.
- Los datos se guardan solo en el teléfono.

## Descargar

En la sección **Releases** de este repositorio está `MisMedicamentos.apk`. GitHub lo compila
automáticamente cada vez que se sube un cambio a `main` (pestaña *Actions*).

Nota: `app/firma.keystore` es una llave de firma de uso personal (contraseña `android`) para que cada
versión nueva se instale encima de la anterior sin borrar los datos. No la uses para publicar en Play Store.
