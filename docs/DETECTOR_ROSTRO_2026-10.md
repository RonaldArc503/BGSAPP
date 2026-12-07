# Detector y referencias de cortes — revisión del 4 de octubre de 2026

## Diagnóstico comprobado

Inicio abre `FilterFaceActivity` del módulo `:feature:facefilter`.
Existe además un flujo antiguo en `app/presentation/faceanalysis`; sus resultados
no controlan esta entrada. Se conservaron los cambios que ya estaban sin commit.

El clasificador activo ya usa coordenadas corregidas por ancho/alto de imagen,
medidas del contorno y un estado UNKNOWN. No se encontró un retorno por defecto
ROUND. Sus pruebas existentes distinguen siete formas, pero usan datos sintéticos:
no demuestran precisión en personas reales ni permiten reproducir el rostro del usuario.

Sí se encontró una debilidad reproducible en la estabilización: se comparaba solo
la muestra anterior, por lo que una variación gradual podía atravesar toda la ventana.
Tampoco se comprobaba la estabilidad del ángulo mandibular ni de la proporción del mentón.
Promediar esas lecturas podía producir proporciones que ningún fotograma mostraba realmente.
No se atribuye a esto por sí solo el fallo histórico de todos los rostros redondos.

## Cambios

- Ventana acotada: hasta 24 muestras / 1.6 segundos; mínimo cinco y 900 ms.
- Cada lectura se compara con toda la ventana: largo, frente, sienes, mandíbula,
  mentón y ángulo. Movimiento gradual, lecturas inválidas y huecos temporales reinician la ventana.
- Mediana de proporciones normalizadas: cada muestra pesa igual aunque cambie la distancia.
- El resultado agregado requiere que al menos el 75 % de las muestras individuales
  produzcan esa misma categoría. UNKNOWN cuenta como desacuerdo.
- Se conserva la salida indeterminada y el límite de ocho segundos desde la primera
  medición utilizable. Un nuevo escaneo crea una sesión nueva.
- MediaPipe entrega blendshapes de expresión; boca abierta, sonrisa marcada o labios
  fruncidos dan una instrucción real de relajar el rostro antes de medir.
  Es un control heurístico (umbral 0.35) que aún necesita calibración en dispositivo.
- No se cambiaron los prototipos ni umbrales de clasificación para forzar más etiquetas.
- Logs de debug: medidas, ratios, resultado, confianza heurística, muestras,
  progreso, aspecto de imagen y orientación. Sin fotos ni identidad; sin envíos a Firebase.

Landmarks: 10/152 (eje superior-mentón), 54/284 y 103/332 (frente),
127/356 (sienes), 234/454 y 93/323 (pómulos), 172/397 (mandíbula),
149/378 (mentón). La altura y los anchos se calculan sobre ejes perpendiculares
en coordenadas de la imagen vertical, antes del espejo visual.
MediaPipe no proporciona por sí mismo una etiqueta validada de forma facial.

## Fotos nuevas y categoría oculta

Se añadió una referencia revisada visualmente a las 26 entradas existentes:
27 entradas, 26 recomendables; la captura múltiple número 18 sigue excluida.

| ID | Referencia | Formas sugeridas |
| --- | --- | --- |
| 27 | Quiff con textura y taper — Ahmad Ebadi | Ovalado, redondo, cuadrado |

Las etiquetas describen el corte y su distribución de volumen, no la forma facial
del modelo. Son referencias externas de estilo y no trabajos atribuidos a la barbería.
En el detalle se muestra autor y enlace a la fuente.

Inventario: `art/hair/recommendation-extras.json`, con fuente, licencia,
SHA-256, etiquetas y `category=face_recommendations / galleryVisible=false`.
Las imágenes se empaquetan localmente con el catálogo exclusivo del detector.
No se publicaron en las colecciones de la galería de Firebase ni se añadieron
categorías visibles en Galería/Inicio. Funcionan sin descargar imágenes durante el escaneo.
Hace falta instalar el nuevo APK para recibir este catálogo local.

Fuentes:
- [Ahmad Ebadi](https://unsplash.com/photos/S3GxGKyGPWM)
- [Licencia Unsplash](https://unsplash.com/license)
- [Guía de proporciones de CADMEN Academy](https://academy.cadmen.ca/post/barber-hairstyle-for-face-shape)
- [Coordenadas normalizadas de MediaPipe](https://github.com/google-ai-edge/mediapipe/blob/master/docs/solutions/face_mesh.md)

## Archivos de esta intervención

- `feature/facefilter/.../FaceProportions.kt`: estabilización.
- `feature/facefilter/.../FilterFaceManager.kt`: expresión, concordancia y logs.
- `feature/facefilter/.../HaircutPhotoCatalog.kt`: tres referencias y créditos.
- `feature/facefilter/.../FilterFaceScreen.kt`: enlace al crédito de cada foto nueva.
- `feature/facefilter/src/test/.../StabilityRegressionTest.kt`: seis pruebas nuevas.
- `feature/facefilter/src/test/.../RecommendationTest.kt`: inventario y créditos.
- `feature/facefilter/src/main/assets/haircuts/hombre-27.jpg`.
- `art/hair/recommendation-extras.json`.
- `tools/recommendations/verify-apk.ps1`: verificación del catálogo ampliado.
- Esta documentación y enlace desde `docs/CORTES_POR_ROSTRO.md`.

## Verificación y límites

Pruebas: `gradlew.bat :feature:facefilter:testDebugUnitTest :app:testDebugUnitTest`.
APK: `gradlew.bat :app:assembleDebug`.
Inventario empaquetado: `tools/recommendations/verify-apk.ps1`.

Las seis regresiones nuevas cubren deriva gradual, ángulo variable, muestras inválidas,
cambios de distancia, desacuerdo cerca de fronteras y coordenadas en 36 combinaciones
de aspecto/espejo/roll/escala. Las pruebas anteriores cubren siete categorías e indeterminado.

No había dispositivo ADB conectado. Falta validar cámara, rendimiento y resultados con
personas reales bajo varias luces y distancias. No se afirma un porcentaje de precisión.
La siguiente mejora de precisión requiere muestras consentidas y etiquetadas con un
criterio consistente, evaluación por forma y revisión del barbero; variar thresholds
sin esos datos no mide una mejora real.
