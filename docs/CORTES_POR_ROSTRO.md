> Actualización: [detector, catálogo ampliado y pruebas de octubre](DETECTOR_ROSTRO_2026-10.md). El comportamiento descrito abajo es histórico.

# Cortes por forma de rostro

## Comportamiento

Inicio → **Cortes para mi rostro** abre la cámara frontal y una galería local debajo.
La estimación necesita al menos un segundo, cinco muestras y un rostro frontal,
completo y a distancia suficiente. Se exige mayoría del 65 % en una ventana de
dos segundos; pequeñas variaciones de categoría no reinician el temporizador.
Al obtener el resultado se detiene la inferencia y se conserva la forma hasta
**Volver a analizar** o salir. La cámara mantiene su vista previa; las fotos siguen
visibles al bajar la cabeza o apartarse. Antes de completar, la pérdida de rostro,
dos personas o mala orientación impiden confirmar una forma. Tres segundos de
ambigüedad terminan en una elección manual; ocho segundos desde la primera muestra
utilizable limitan el intento incluso con interrupciones de encuadre. No se fuerza
una categoría cuando no hay consenso. Se permite corregir la forma. Las fotografías
se amplían al tocarlas, mostrando nombre,
descripción y motivo; el detalle conserva la forma que se usó al abrirlo.

El análisis sigue siendo una heurística geométrica orientativa de seis categorías;
no es un clasificador entrenado/validado con un conjunto de rostros etiquetados.
El parámetro de confianza de MediaPipe sirve para detectar presencia/seguimiento,
no mide la certeza de la forma facial. Las pruebas sintéticas no demuestran exactitud
en personas reales. Textura, densidad, largo, peinado y criterio del barbero pueden
cambiar la conveniencia de una recomendación.

La cámara, landmarks y resultado permanecen en memoria del dispositivo. Se liberan
al salir o pasar la aplicación al fondo. Las fotos del catálogo están incluidas en
el APK (aproximadamente 1.8 MB en total) y no necesitan peticiones de red. No se
envía la forma detectada a Cloudinary ni Firebase. El flujo original de Análisis
facial permanece separado.

## Revisión editorial de las 26 referencias

Se revisaron visualmente las cuatro hojas en `art/recommendations/review-*.jpg`.
Se clasificó el corte visible: volumen superior, largo de los laterales, flequillo
y dirección del peinado. Los nombres son descripciones editoriales aproximadas.
La cara del modelo no determina las etiquetas. Un corte admite varias formas.

La foto 18 es una captura con varias imágenes y controles; se documenta pero nunca
se recomienda. Las vistas posteriores 9 y 10 muestran menos información frontal.
Las fotos 5, 10, 20 y 25 conservan texto, iconos o marcas del material original;
no se editaron para simular fotos propias. Las 26 fuentes proceden del inventario
existente, `art/hair/reference-catalog.json`; esto no acredita titularidad/licencia
y no se añadieron fotografías de terceros desde búsquedas web.

| Foto | Corte observado | Formas recomendadas |
| --- | --- | --- |
| 1 | Corte militar con degradado | Ovalado, Cuadrado |
| 2 | Corto texturizado con degradado | Ovalado, Cuadrado, Redondo |
| 3 | Crop texturizado | Ovalado, Cuadrado, Alargado |
| 4 | Crop con flequillo lateral | Ovalado, Cuadrado, Alargado |
| 5 | Cresta corta texturizada | Ovalado, Redondo, Cuadrado |
| 6 | Rizos con degradado | Ovalado, Redondo, Cuadrado, Mandíbula ancha |
| 7 | Rizos con taper bajo | Ovalado, Cuadrado, Mandíbula ancha |
| 8 | Ondulado con raya lateral | Ovalado, Diamante, Mandíbula ancha |
| 9 | Ondulado corto con degradado | Ovalado, Cuadrado |
| 10 | Rizos cortos con degradado medio | Ovalado, Redondo, Cuadrado |
| 11 | Quiff ondulado | Ovalado, Redondo |
| 12 | Corto clásico con taper | Ovalado, Cuadrado, Alargado |
| 13 | Peinado lateral corto | Ovalado, Cuadrado, Alargado |
| 14 | Ondulado con largo en nuca | Ovalado, Diamante, Mandíbula ancha, Alargado |
| 15 | Rapado con degradado alto | Ovalado, Cuadrado |
| 16 | Mullet con quiff | Ovalado, Redondo, Mandíbula ancha |
| 17 | Mullet corto texturizado | Ovalado, Cuadrado |
| 18 | Captura de galería | Excluida: captura de la galería |
| 19 | Peinado hacia atrás con taper | Ovalado, Diamante, Mandíbula ancha |
| 20 | Capas onduladas con largo en nuca | Ovalado, Diamante, Mandíbula ancha, Alargado |
| 21 | Peinado lateral con degradado bajo | Ovalado, Redondo, Cuadrado |
| 22 | Quiff con raya lateral | Ovalado, Diamante, Mandíbula ancha, Redondo |
| 23 | Corto uniforme con degradado | Ovalado, Cuadrado |
| 24 | Quiff corto con degradado alto | Ovalado, Redondo, Cuadrado |
| 25 | Quiff lateral corto | Ovalado, Redondo, Cuadrado |
| 26 | Flequillo largo texturizado | Ovalado, Diamante, Mandíbula ancha, Alargado |

Las etiquetas se basan en convenciones de estilismo para equilibrar volumen y
proporciones. Son sugerencias estéticas y no una garantía de resultado. Referencias
consultadas durante la planificación:

- GQ, guía del barbero Matty Conrad: https://www.youtube.com/watch?v=zXIofF28eYk
- University of Kentucky, Face Shape and Hair Care:
  https://publications.mgcafe.uky.edu/sites/publications.ca.uky.edu/files/fcs2847.pdf

## Mantenimiento

- `HaircutPhotoCatalog.kt`: ID estable de galería, URL de procedencia, descripción,
  formas compatibles y referencia a archivo local. Una lista vacía excluye una foto.
- `StableMorphology.kt`: consenso por mayoría temporal. Rechaza intervalos grandes
  y marcas de tiempo fuera de orden; tolera ruido de categoría y limita la ambigüedad.
- `FilterFaceManager.kt`: CameraX/MediaPipe y control de calidad de encuadre.
- Se conserva el nombre interno `:feature:facefilter` y su Activity para evitar
  migraciones ajenas al cambio; su interfaz pública ya no menciona filtros.
- Recursos AR y código anterior recuperables en `art/retired-facefilter`; fuera del APK.
- `tools/recommendations/prepare-catalog.ps1`: descarga reproducible del inventario
  existente y hojas de revisión. No sube ni modifica recursos remotos.
- Para nuevas fotos se requiere revisión editorial e inclusión explícita del recurso.
  No se clasifican automáticamente futuras subidas del panel.

## Verificación

Comandos:

```powershell
.\gradlew.bat :feature:facefilter:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug
.\tools\recommendations\verify-apk.ps1
```

Resultado final con la corrección del bucle: BUILD SUCCESSFUL; 43 pruebas (10 del módulo y
33 de app), cero fallos. Lint del módulo: cero errores, 10 advertencias, entre ellas
la biblioteca MediaPipe 0.10.21 ya existente sin alineación de 16 KB. Esta actualización
no migra esa dependencia; su compatibilidad con dispositivos de páginas de 16 KB
requiere una actualización aparte. Se verificó el APK final por SHA-256 de las fotos
y se confirmó la ausencia de los recursos AR.

El entorno Windows necesitó iniciar Gradle con
`JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true -Djdk.net.unixdomain.tmpdir=C:\Windows\Temp`
y `--no-daemon` por un fallo de sockets locales de Java. Estas opciones se usaron
sólo en el proceso de verificación, sin cambiar la configuración global.

Las pruebas cubren exclusión estricta por forma, cobertura, IDs/URLs del inventario,
archivos JPEG locales, consenso temporal, pérdida de señal, corrección manual,
medidas inválidas y orientación. El verificador de APK contrasta fotos por SHA-256,
modelo facial offline y ausencia de recursos AR.

Validación física pendiente: permisos aceptados/denegados/bloqueados, recuperación
desde Ajustes, cámara frontal, distintas personas y formas, giros, dos caras,
entrada/salida rápida, bloqueo/reanudación, fotos ampliadas, navegación sin conexión,
textos grandes, fluidez y estabilidad de la clasificación.

Se conectó posteriormente un Redmi Note 9 Pro: instalación mediante `adb install -r`
exitosa, conservando datos. Apertura desde Inicio y estado sin rostro confirmados
por la jerarquía de accesibilidad; sin errores de `GuerreroRecommendations` ni
`AndroidRuntime` en el proceso. La observación de cámara no usa capturas: el script
`inspect-device.ps1` devuelve sólo controles, presencia de galería y errores de carga,
sin emitir la forma facial, y elimina el XML temporal del dispositivo tras leerlo.

Durante la prueba de la primera versión el usuario reportó reinicios continuos.
La inspección detectó la transición a un resultado seguida de pérdida del mismo.
Se corrigió el flujo para completar una sola vez, conservar las fotos y requerir
una acción explícita para iniciar otra medición. Se agregaron regresiones para
pequeñas variaciones de categoría y para conservar el resultado sin seguimiento.
