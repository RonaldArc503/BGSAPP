# Fase 5A — captura facial local

> Actualización posterior solicitada por el usuario: la captura ahora es automática
> sobre el mismo frame que completa los 700 ms de estabilidad. Se retiró el botón.
> El resultado incluye una estimación experimental de forma y medidas relativas.
> EstimateFaceShape es una heurística local con prototipos provisionales, no un
> clasificador entrenado ni validado. Admite resultado ambiguo; no asigna porcentajes
> de confianza. Convierte las coordenadas a unidades comunes usando las dimensiones
> del frame, evitando que la relación de aspecto altere las medidas.
> Se apaga la cámara al entrar en ANALYZING y el resultado permanece hasta repetir/salir.
> Las secciones siguientes describen el alcance original de 5A; las referencias a
> captura manual y ausencia de estimación fueron sustituidas por esta actualización.

## Alcance

Home → Analizar mi rostro → permiso de cámara → guía → captura manual → Captura completada.
El menú inferior sigue siendo Home, Servicios, Galería y Perfil.
No se clasifica la forma del rostro ni se recomiendan cortes.
No se escribe en Firebase, disco, galería del teléfono ni logs con datos faciales.

## Archivos

Nuevos:
- domain/face/FaceGeometry.kt: modelos propios, orientación, transformación de espejo y validación.
- data/face/FaceLandmarkerDataSource.kt: única instancia MediaPipe por sesión.
- presentation/faceanalysis/FaceCameraSession.kt: propietario de CameraX y ejecución serial.
- presentation/faceanalysis/FaceAnalysisViewModel.kt: estado de UI y geometría capturada en memoria.
- assets/face_landmarker.task: modelo oficial incluido en el APK.
- test/.../domain/face/FaceValidatorTest.kt: pruebas matemáticas y temporales.
- Este documento.

Modificados:
- presentation/faceanalysis/FaceAnalysisScreen.kt: sustituye la maqueta anterior.
- presentation/home/HomeScreen.kt: acceso a captura.
- navigation/AppNavigation.kt: entrada y regreso.
- AndroidManifest.xml: permiso CAMERA, cámara opcional.
- app/build.gradle.kts: dependencias fijadas.

Las rutas Kotlin anteriores son relativas a app/src/main/java/com/ronaldcolocho/guerrerobarbershop.

## Dependencias y modelo

- CameraX camera-camera2, camera-lifecycle y camera-view: 1.4.2 (estable).
- MediaPipe tasks-vision: 0.10.21 (versión publicada sin sufijo alpha/beta).
- No se agrega OpenCV, dependencia directa TensorFlow ni librería de animaciones.
- Modelo: https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task
- Tamaño: 3,758,596 bytes.
- SHA-256: 64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff
- Guía oficial: https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker/android
- Transformaciones CameraX: https://developer.android.com/media/camera/camerax/transform-output
- Releases CameraX: https://developer.android.com/jetpack/androidx/releases/camera

## Arquitectura y recursos

FaceAnalysisScreen observa FaceAnalysisViewModel. CameraSurface conserva PreviewView con remember y
crea FaceCameraSession en DisposableEffect cuando está RESUMED y tiene permiso. La sesión entrega
eventos de estado y captura al ViewModel; no le pasa Activity, PreviewView ni NavController.
FaceCameraSession usa FaceLandmarkerDataSource y FaceValidator (Kotlin independiente de Android).

CameraX enlaza Preview e ImageAnalysis al Lifecycle, con cámara frontal y KEEP_ONLY_LATEST.
El ejecutor de un único hilo inicializa, ejecuta y cierra MediaPipe en modo VIDEO síncrono con
timestamps monotónicos. Se aceptan como máximo unos 10 frames/s: sin análisis simultáneos.
Todos los caminos de ImageAnalysis cierran ImageProxy en finally, incluidos frames descartados.
Los bitmaps intermedios se reciclan después de cerrar MPImage.
Al salir/pausar se quita el analizador, se desenlazan SOLO los dos use cases propios, se retira
el observador de CameraState y se encola el cierre del detector detrás de la inferencia pendiente.
Una bandera atómica invalida callbacks pendientes. El executor se apaga sin bloquear el hilo principal.
El resultado de la sesión se descarta al salir o pausar.

## Coordenadas

PreviewView usa FILL_CENTER. Un UseCaseGroup comparte su ViewPort entre Preview e ImageAnalysis,
de forma que CameraX calcula el mismo recorte de sensor para ambas resoluciones.
El analizador recorta con ImageProxy.cropRect y rota con imageInfo.rotationDegrees antes de detectar.
Los landmarks quedan normalizados al bitmap recortado y vertical, sin espejo.
La UI aplica xPreview = (1 - xDetector) * anchoVista e yPreview = yDetector * altoVista:
el espejo solo se aplica una vez, para coincidir con la preview frontal.
Los puntos de ojos, nariz, contorno y mentón se dibujan para facilitar la validación física.
Cambios de dimensiones de configuración recrean la sesión y el ViewPort.
Las pruebas unitarias cubren el espejo; la coincidencia real del recorte/rotación entre dispositivos
todavía debe verificarse en hardware.

## Estado y captura

INITIALIZING, NO_FACE, MULTIPLE_FACES, TOO_FAR, TOO_CLOSE, MOVE_LEFT, MOVE_RIGHT, MOVE_UP,
MOVE_DOWN, LOOK_STRAIGHT, HOLD_STILL, READY, CAPTURING, ANALYZING, CAPTURED, ERROR.

MediaPipe detecta hasta dos caras para poder rechazar múltiples personas. Se retienen todos los
landmarks entregados por el modelo, la bounding box normalizada, ancho/alto del frame recortado,
timestamp, rotación y orientación estimada (yaw/pitch/roll).
La orientación se extrae de la matriz de transformación, eliminando la escala uniforme.
Los umbrales relativos son configurados en FaceValidator y requieren calibración física:
altura .36–.82, ancho mínimo .23, centro x .40–.60 y centro y .39–.61.
Tolerancias: yaw/pitch 18°, roll 12°. Un ancla de movimiento requiere 700 ms estables.
Un intervalo sin frames >350 ms reinicia estabilidad; la UI revoca READY si no recibe datos >900 ms.
Las instrucciones se suavizan durante 180 ms; un frame inválido revoca READY inmediatamente.

El botón solo se habilita en READY. Una bandera evita múltiples solicitudes; el siguiente frame
se valida nuevamente antes de copiarlo a memoria. Si el usuario se movió, vuelve a la guía.
Se conserva un solo bitmap en la sesión y la geometría en el ViewModel.
La transición ANALYZING de 650 ms es presentación, no clasificación simulada.
CAPTURED muestra únicamente confirmación y Repetir análisis.

## UX

Permiso solicitado solo mediante botón, nueva solicitud cuando Android permite, acceso a ajustes
ante rechazo permanente y revisión del permiso al volver al foreground.
Guía ovalada con exterior atenuado, centro transparente, borde respiratorio, línea suave,
puntos discretos, progreso de estabilidad técnica y transición de instrucciones con AnimatedContent.
El borde aumenta su confirmación al llegar a READY y detiene el barrido.
Entrada del overlay con opacidad; transición de análisis ligera y check al finalizar.
Los colores proceden del tema.

## Verificación

Ejecutado: .\gradlew.bat assembleDebug testDebugUnitTest --offline --console=plain
Resultado: BUILD SUCCESSFUL.
Pruebas: ausencia/multiplicidad, tamaño pequeño/grande, cuatro desplazamientos, tres ángulos,
validez inicial, tiempo insuficiente, READY a 700 ms, interrupción de frames, movimiento,
revocación de READY, espejo frontal y extracción de pose con escala.

Pendiente manual (no equivale a prueba física realizada):
1. Android físico: permitir, rechazar, rechazar permanentemente y volver desde ajustes.
2. Cámara frontal: comprobar ojos/nariz/mentón sobre los puntos reales; mover a ambos lados.
3. Rotación y distintas relaciones de pantalla; comprobar que no se deforma la imagen.
4. Luz cotidiana, baja luz, fondo claro/oscuro y gafas: comprobar instrucciones y recuperación.
5. Inclinar/girar la cabeza, acercarse/alejarse, otra persona en cuadro y movimiento.
6. READY estable, doble toque, movimiento justo al pulsar, repetir captura.
7. Entrar/salir rápidamente, bloquear, background/foreground y cámara ocupada.
8. Medir temperatura, fluidez y latencia en dispositivo de gama media/baja.

## Límites y siguiente fase

La detección no es reconocimiento de identidad. La orientación y los umbrales son aproximados,
sin validación clínica. Los landmarks de la parte superior del rostro no representan la línea
real de cabello; la frente completa puede estar oculta.
El código mantiene pequeñas imágenes temporales a resolución de análisis; perfilar asignaciones
y tolerancias con hardware antes de publicar.
Para 5B: consumir FaceGeometry, definir proporciones normalizadas y comprobarlas con ejemplos
consentidos y pruebas. No inventar clasificaciones o recomendaciones en 5A.
