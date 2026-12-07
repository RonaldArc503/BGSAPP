# Programa de Lealtad

## Implementación publicada sin Cloud Functions

El QR contiene solamente `GBL1:<token-aleatorio>` generado con 256 bits aleatorios. La app usa transacciones de Firestore y las reglas publicadas validan el rol guardado en `users/{uid}.role`.

- `client` solo puede leer su propia cuenta, QR, historial y recompensa.
- `barber` y `admin` pueden buscar un QR, confirmar una visita y canjear una recompensa.
- Las reglas también aceptan los valores existentes en mayúsculas: `BARBER` y `ADMIN`.

La transacción de visita crea el movimiento `EARN`, incrementa el ciclo y actualiza la cuenta de forma atómica. Las reglas exigen esos documentos en la misma operación, usan la hora del servidor y bloquean una segunda visita del mismo cliente durante 24 horas. Dos barberos que intenten registrar a la vez no pueden incrementar el progreso dos veces.

Al completar la meta se crea una recompensa `AVAILABLE` y el movimiento `REWARD_UNLOCKED`. El canje cambia una sola vez la recompensa a `REDEEMED`, registra `REWARD_REDEEMED` y crea el nuevo ciclo. No se despliega Cloud Functions en esta versión.

Datos usados: `loyaltyPrograms/default`, `loyaltyAccounts/{clientId}`, `cycles`, `transactions` y `rewards` como subcolecciones de cada cuenta. Para publicar cambios de seguridad se usa:

```powershell
firebase deploy --only firestore:rules --project guerreroba
```

## Diseño histórico con Cloud Functions (no desplegado)

El QR contiene solamente `GBL1:<token-aleatorio>`. No incluye nombre, correo, progreso ni una recompensa. La app cliente solo lee su propia cuenta; todas las mutaciones pasan por Cloud Functions autenticadas.

Las funciones leen el rol desde `users/{uid}.role`, normalizado en minúsculas:

- `client`: consulta su tarjeta, QR, historial y recompensa.
- `barber`: busca QR, confirma una visita y canjea una recompensa.
- `admin`: funciones de `barber` y `adjustLoyaltyVisit` para una corrección trazable.

`registerLoyaltyVisit` usa una transacción de Firestore. Crea un bloqueo diario en `loyaltyDaily/{clientId}_{YYYY-MM-DD}` junto con el movimiento `EARN`; dos dispositivos no pueden pasar la validación a la vez. La fecha se calcula para `America/El_Salvador` y las marcas de tiempo usan el servidor.

## Reglas del Programa de Lealtad (7 Cortes)

- **Meta total del ciclo**: 7 visitas / sellos completados.
- **Premio (7° visita)**: Al registrar el corte 7, el cliente desbloquea automáticamente un **CORTE TOTALMENTE GRATIS**.
- **Canje de premio**: Al canjear el corte gratis, se completa el ciclo actual y se inicia automáticamente un nuevo ciclo de 7 sellos.
- **Límite diario de escaneo**:
  - Solo se puede registrar **1 visita al día por cliente** (requiere al menos 24 horas entre registros conforme a `firestore.rules`).
  - La app valida en el escáner si el cliente ya registró hoy y muestra feedback claro en pantalla con la hora de su último registro, inhabilitando el botón de confirmación duplicada.
- **Micro-interacciones y UI**:
  - Tarjeta VIP digital con efecto shimmer metálico dorado.
  - 7 ranuras de sellos organizadas estéticamente (fila de 4 y fila de 3 con el sello 7 destacado con corona `GRATIS`).
  - Animación de halo pulsante en el siguiente sello pendiente (`+1`).
  - Partículas flotantes doradas tipo confeti al completar los 7 cortes o tener el corte gratis listo para canjear.
  - Barra de progreso animada con copys motivacionales por nivel (Clásico, VIP, Leyenda).

## Despliegue pendiente

Las correcciones de seguridad del 28 de octubre están implementadas localmente. La implementación vigente de Lealtad usa transacciones de Firestore; Render gestiona IA y fotografías. No se debe desplegar `functions/`.

El despliegue de las reglas debe coordinarse con la actualización Android y el backend de fotografías, porque los APK anteriores escribían las fotos directamente. Ver `security-2026-10-28/IMPLEMENTACION.md` para la configuración, rotación de credenciales y validación previa. El comando correspondiente a las reglas es:

```powershell
firebase deploy --only firestore:rules --project guerreroba
```

El rol `barber` se asigna al personal desde una cuenta administradora; los clientes no pueden elevarse mediante las reglas.

## Panel web separado

El panel `GB Admin` debe consumir las mismas colecciones para auditoría y añadir pantallas para roles, programa, correcciones y consulta de movimientos. No se creó dentro de Android.
