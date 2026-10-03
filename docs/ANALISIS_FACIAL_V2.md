# Análisis facial y recomendaciones V2

## Resultado implementado

El flujo conserva CameraX y MediaPipe en el dispositivo. Las imágenes, landmarks,
proporciones y forma estimada viven únicamente durante la sesión y nunca se entregan
al almacenamiento local, Firebase, Cloudinary ni servicios externos.

El resultado ya no presenta la puntuación interna del clasificador como un porcentaje
de certeza. Muestra una coincidencia geométrica textual, una forma secundaria cuando
existe ambigüedad y permite que la persona corrija la forma antes de recomendar estilos.

## Perfil y ranking

El perfil capilar es declarado por la persona e incluye textura, densidad, largo actual,
largo deseado, mantenimiento, preferencias y restricciones. Guardarlo es opcional y,
si se activa, se conserva exclusivamente en `SharedPreferences` del dispositivo.

`HaircutRecommendationEngine` usa un catálogo tipado y ordena los estilos por:

- compatibilidad con la forma aproximada o corregida;
- textura y densidad declaradas;
- estilo y mantenimiento deseados;
- largo actual;
- exclusiones como sin rapado, sin flequillo o sin volumen alto.

Cada recomendación explica sus coincidencias, mantenimiento, largo mínimo y posibles
adaptaciones. El catálogo puede migrarse más adelante a contenido remoto versionado,
pero el ranking debe continuar recibiendo solo información no biométrica.

## Mapeo facial multibanda

La clasificación ya no depende solamente de largo, frente, pómulos y una anchura de
mandíbula. `FaceMeasurementsExtractor` proyecta el contorno sobre el eje superior del
rostro–mentón para compensar una pequeña inclinación y mide seis bandas bilaterales:
frente, sienes, pómulos, mandíbula superior, mandíbula inferior y mentón.

El overlay dibuja los 36 segmentos del óvalo oficial de MediaPipe, ojos, nariz, eje de
simetría y las seis líneas usadas para medir. La cámara no guarda una fotografía: estas
líneas se generan desde landmarks temporales y desaparecen al salir o repetir.

El clasificador pondera más la forma del contorno que el largo visible e incluye reglas
de elegibilidad. Por ejemplo, `ROUND` pierde puntuación si la mandíbula es demasiado
ancha, demasiado estrecha, la frente es estrecha o existe un estrechamiento fuerte.
Los resultados cercanos permanecen como `UNDETERMINED` en vez de forzar una etiqueta.

## Feedback y métricas

Se puede registrar selección, apertura de servicios, gusto/rechazo con motivo,
resultado posterior con valoración y validación profesional con ajustes. La versión
actual guarda solamente contadores agregados locales; no guarda texto libre, usuario,
forma facial, medidas, foto ni landmarks.

Antes de sincronizar métricas con un servidor se necesita un consentimiento separado,
reglas de retención, esquema anónimo y revisión de seguridad. Esta versión no realiza
esa sincronización.

## Protocolo de calibración pendiente

No se deben modificar los prototipos o umbrales con ejemplos inventados. Para calibrar:

1. Reclutar participantes adultos con consentimiento explícito y revocable.
2. Probar distintos dispositivos, iluminación, gafas, barba, texturas y peinados.
3. Obtener etiquetas independientes de al menos tres barberos por ejemplo.
4. Medir acuerdo entre evaluadores antes de definir una etiqueta de referencia.
5. Separar datos de calibración y evaluación; no ajustar usando el conjunto final.
6. Medir tasa de resultado indeterminado, corrección manual y acuerdo por condición.
7. Borrar imágenes y geometría siguiendo el consentimiento y el plazo acordado.
8. Mantener siempre `UNDETERMINED` cuando la evidencia sea ambigua.

## Señal de expresión y calibración

MediaPipe entrega blendshapes y la sesión registra `expressionScore` en los logs de
diagnóstico. `FaceValidator` admite un umbral configurable y tiene cobertura unitaria,
pero la sesión productiva no lo activa todavía: primero se deben reunir valores reales
de expresión neutra, sonrisa, boca abierta, gafas y barba. Esto evita rechazar capturas
válidas usando un umbral inventado.

## Validación física requerida

- Recopilar `expressionScore` y calibrar la guía `Relaja el rostro` con expresión neutra,
  sonrisa y boca abierta antes de activar el umbral productivo.
- Verificar que gafas, barba y luz cotidiana no bloqueen capturas válidas.
- Revisar el ranking con cada combinación de preferencias y restricciones.
- Comprobar el scroll, diálogos y botones en pantallas pequeñas y con fuente grande.
- Cerrar y abrir la app para verificar el consentimiento de preferencias locales.
- Confirmar que repetir/salir elimina el resultado facial de memoria.
- Medir latencia, temperatura y memoria en equipos de gama media y baja.

La compilación y las pruebas unitarias no sustituyen estas verificaciones en hardware.
