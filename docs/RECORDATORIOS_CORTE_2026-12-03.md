# Recordatorios de corte con humor

## Comportamiento implementado

El cliente puede activar o pausar los avisos en **Mi Perfil → Que no se pierda el flow**. Están pausados hasta que el cliente los activa y concede el permiso Android. Los recibe en el teléfono desde el que los activa; activar otro teléfono lo convierte en el receptor de esa cuenta.

La referencia es el último corte confirmado por el personal mediante lealtad: movimiento `EARN` o `REWARD_REDEEMED` con fecha de servidor. Subir una foto en Mis Cortes no inicia una campaña. Los servicios existentes de lealtad cuentan como corte; establecer `services/{id}.countsAsHaircut=false` excluye servicios solo de barba/faciales. Un ajuste administrativo excluye la visita corregida. Si el último movimiento no es un corte válido, se revisan hasta 30 movimientos recientes para conservar el corte anterior; si no se encuentra uno, no se envía un aviso.

Se usa el día calendario de America/El_Salvador. El corte es el día 0. Se envía un aviso los días **6, 7, 8 y 11**, con silencio los días 9 y 10 y sin más mensajes tras el día 11. El siguiente corte confirmado genera otra campaña automáticamente, incluso si se registra desde otro dispositivo o corresponde a un premio canjeado. Una pausa se conserva aunque haya otro corte.

Los textos son:

| Día | Mensaje |
| --- | --- |
| 6 | Tu corte todavía tiene flow… ¿le damos mantenimiento? |
| 7 | Ese degradado ya está intentando convertirse en bosque. Tu barbero puede ayudar. |
| 8 | Tu silla sigue aquí. El corte no se va a retocar solo 😏 |
| 11 | Ya veo que me cambiaste por otro barbero… aquí te guardamos la silla. |

No se recuperan los días omitidos durante una pausa, sin conexión o cuando el trabajo programado no se ejecutó. Reanudar permite solo el aviso del día que corresponda y los futuros. Nunca se repite un aviso ya reclamado para el mismo corte/día. Hay horario de silencio: solo se consideran avisos entre 10:00 y 18:59 de El Salvador.

## Envío y controles

GitHub Actions ejecuta `npm run reminders` diariamente. El proceso pagina `cutReminders` en lotes de 100 y consulta los movimientos de lealtad confirmados. Render atiende las preferencias y la validación; no mantiene listeners de servidor ni timers dentro del web service.

La exclusión mutua usa un documento determinista por corte/día en `cutReminders/{uid}/deliveries/{key}`. Se reclama antes de llamar a FCM. Una respuesta incierta de FCM no se reintenta para ese aviso: se prioriza evitar bromas repetidas, aunque un fallo transitorio pueda ocasionar la pérdida de ese aviso. Los fallos se contabilizan, se continúa con otras cuentas y el proceso termina con error si hubo fallos de servicio.

FCM envía solamente datos identificadores, con caducidad de cuatro horas. Android los procesa con WorkManager, consulta `POST /api/reminders/validate` y muestra el texto únicamente si sigue vigente el corte, el día, el teléfono elegido, la revisión de preferencias y el estado activo del cliente. Esto evita mostrar avisos viejos tras un corte nuevo o una pausa. Android también comprueba permiso, pausa local, sesión, horario y duplicados persistidos. No se promete entrega a una hora exacta: depende de FCM, conexión y restricciones Android.

El aviso incluye **Pausar recordatorios**. La pausa se aplica inmediatamente en ese teléfono, borra el aviso visible y se sincroniza con Render. Si no hay conexión, WorkManager reintenta; el perfil indica que está pendiente de sincronizar. Al cerrar sesión, se cancelan trabajos locales y los mensajes de otra cuenta no se muestran. Los tokens no se incluyen en logs ni son legibles por otros usuarios. Solamente Render escribe preferencias y reclamaciones; Firestore permite al cliente leer su propia preferencia.

## Activación del servicio real

Estado de despliegue al 3 de diciembre de 2026: Firebase ya tiene publicada la regla privada de `cutReminders`, conservando las demás reglas de producción para mantener compatibilidad con el APK anterior. FCM HTTP v1 está habilitado. El backend está publicado en la rama `codex/recordatorios-corte`, pero aún falta activar esa versión en Render y distribuir la app. No se han enviado notificaciones reales.

1. Publicar el backend con los endpoints nuevos `POST /api/reminders/preferences` y `POST /api/reminders/validate`, y las reglas Firestore con el acceso privado a `cutReminders`.
2. Habilitar Firebase Cloud Messaging HTTP v1 para el mismo proyecto Android y conceder a la cuenta de servicio del backend permiso para enviar FCM. Reutilizar la configuración Firebase Admin existente; no introducir credenciales en el APK.
3. Usar `.github/workflows/cut-reminders.yml` desde la rama predeterminada del repositorio público, con el ejecutor estándar `ubuntu-latest`. Programación diaria **`0 16 * * *`**: 10:00 en El Salvador. Configurar el secreto `FIREBASE_SERVICE_ACCOUNT` y la variable `HAIRCUT_REMINDERS_ENABLED=true`. GitHub puede retrasar la ejecución. No crear un cron de pago en Render: el usuario lo rechazó. Las operaciones de Firestore conservan sus cuotas habituales.
4. Distribuir la app actualizada y validar el permiso y la recepción con una cuenta de prueba y el flujo real de lealtad antes de habilitarlo a usuarios. Si el backend exige App Check, registrar también el dispositivo de prueba o usar la app de distribución configurada.

El backend, las reglas y la app deben activarse de manera coordinada con las mejoras previas de seguridad. No desplegar `functions/`: esta implementación usa Render y FCM.

## Pruebas locales

```powershell
$env:AUDIT_BACKEND='C:\Users\HP VICTUS\Desktop\microservicio-render'
$env:AUDIT_OUTPUT='docs/reminders-2026-12-03'
node tools/audit/firebase-audit.cjs
```

El script usa exclusivamente Firestore Emulator en `demo-guerrero-audit` y FCM simulado. Prueba los cuatro días, horario, final de campaña, reinicio por corte/canje, pausa/reanudación, mensajes antiguos, correcciones, servicios excluidos, dispositivos, carreras entre dos trabajos, tokens inválidos, autorización, privacidad de tokens y paginación con más de 200 cuentas. Conserva además las pruebas previas de seguridad y concurrencia.

Las pruebas Android de `CutReminderPolicyTest` cubren calendario y horario independientemente de la zona del dispositivo. La recepción real mediante FCM, permiso y botones debe validarse con backend y tarea diaria desplegados.

### Resultado de validación

- `:app:assembleDebug`, `:app:testDebugUnitTest`, `:feature:facefilter:testDebugUnitTest` y `:app:lintDebug`: ejecución satisfactoria.
- 78 pruebas unitarias Android: cero fallos.
- 24 pruebas del backend, con integración Firestore y FCM simulado: todas aprobadas, ninguna omitida.
- 19 comprobaciones explícitas de reglas: todas con el resultado esperado, incluyendo privacidad de tokens y prohibición de fabricar avisos desde el cliente.
- Lint: cero errores, 64 advertencias y una sugerencia.
- APK debug generado en `app/build/outputs/apk/debug/app-debug.apk`. No se instaló ni publicó. No se ejecutó una entrega real por FCM ni se creó el cron de Render.

Evidencia local: `docs/reminders-2026-12-03/emulator-results.json`, `backend-tests.txt` y `validation-summary.json`.

Referencias: [FCM Android](https://firebase.google.com/docs/cloud-messaging/android/receive-messages), [facturación de GitHub Actions](https://docs.github.com/en/billing/concepts/product-billing/github-actions).
