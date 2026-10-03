# Filtros 3D basados en referencias de hombre

> Documento histórico. Esta experiencia fue sustituida por fotos de cortes según
> la forma de rostro. Implementación actual: [CORTES_POR_ROSTRO.md](CORTES_POR_ROSTRO.md).
> Código y recursos retirados: `art/retired-facefilter`, fuera del APK.

## Alcance

Implementación exclusiva en `:feature:facefilter`; se conservan las clases, pantallas y pruebas del análisis facial de `:app`. La galería se consultó en modo lectura, con el mismo endpoint de `GalleryViewModel`. No se modificó Firebase ni se subieron fotos de cámara.

La categoría `hombre` contenía 26 referencias activas. Los números de esta tabla corresponden a `art/hair/reference-catalog.json`, una instantánea ordenada por ID, y no al orden de la galería en vivo.

| Estilo | Referencias hombre |
| --- | --- |
| Mid Fade | 12, 21 |
| Crop texturizado | 3, 4 |
| Quiff | 11, 19 |
| Rizos + Fade | 6, 10 |
| Peinado lateral | 13, 22 |
| Pompadour | 24, 19 |
| Buzz Cut | 1, 15, 23 |
| Barba degradada | 2, 25 |

Las mallas, fibras, normales, rugosidad y texturas se generan originalmente con Blender. Las fotografías sólo orientan silueta/dirección/volumen y no están incluidas en el APK como texturas o miniaturas. Las escenas de autoría usan un maniquí de referencia; éste no se exporta dentro de los peinados.

## Comportamiento de la app

- Carrusel con miniaturas locales, etiquetas Sugerido y prioridad según proporciones del rostro.
- Estimación orientativa estabilizada con diez resultados frontales consecutivos. Se corrige la relación de aspecto antes de medir distancias; no hay porcentajes de confianza inventados.
- Corrección manual del tipo de rostro, selección libre de cualquier corte y combinación independiente de barba.
- Comparación con Original y ajustes de tamaño/altura del cabello.
- Mensajes visibles durante carga o fallo de un modelo, y logs `GuerreroFaceFilter` sin biometría.
- Calvo retirado del catálogo y su segmentador ya no se inicializa en este flujo. El antiguo archivo de overlay experimental queda sin uso.
- Pivote anatómico común, proyección ortográfica ajustada al viewport y cuaternión reflejado para la cámara frontal. No se escala cada modelo por su bounding box.
- Malla invisible de profundidad para ocultar cabello virtual al lado posterior de la cabeza.
- Ocultación ante pérdida de rostro, antigüedad de 450 ms, yaw >48°, pitch >32° o roll >35°.
- Una imagen en inferencia a la vez; bitmap retenido hasta el callback LIVE_STREAM. Se liberan tareas al cerrar y sólo se desvinculan los use cases de esta pantalla.
- En memoria gráfica sólo permanecen el corte activo, la barba opcional y la malla de profundidad.
- Fibras con alpha MASK (corte 0.42), no BLEND, para evitar ordenación incorrecta de tarjetas transparentes. La exportación aplica este ajuste; para exportar manualmente desde los `.blend`, ejecutar después `build_assets.py -- --finalize-only`.
- Cámara en SurfaceView y render en capa media, debajo de los controles Compose; MSAA 4x para bordes del material.

## Regenerar y revisar

Desde la raíz del proyecto, con Blender en la ruta instalada:

```powershell
& 'C:\Program Files\Blender Foundation\Blender 5.2\blender.exe' --background --python tools\hair-assets\build_assets.py
& 'C:\Program Files\Blender Foundation\Blender 5.2\5.2\python\bin\python.exe' tools\hair-assets\validate_assets.py
& 'C:\Program Files\Blender Foundation\Blender 5.2\blender.exe' --background --python tools\hair-assets\verify_import.py
.\tools\hair-assets\create-review-sheet.ps1
```

`-- --only quiff` regenera un estilo; `-- --no-render` omite renders. La generación normal entrega ocho `.blend`, nueve `.glb`, ocho miniaturas y tres ángulos por estilo. `verify_import.py` importa de nuevo los GLB y renderiza los archivos realmente exportados. `catalog-review.jpg` reúne el resultado.

## Validación y límites

La suite incluye siete pruebas nuevas de proyección, espejo, cuaternión, pérdida de tracking, geometría inválida, proporción de imagen y ranking; además de las 33 pruebas existentes de `:app`.

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :feature:facefilter:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --offline
```

Los GLB se verifican con texturas embebidas, máximo 1K, menos de 20k triángulos por modelo y menos de 4 MiB por archivo. `art/hair/validation.json` contiene mediciones reales.

Prueba física parcial (2026-09-29): APK instalado conservando datos en Redmi Note 9 Pro, Android 12 / API 31. Se abrió Filtro Rostro desde Inicio; se observaron cámara, detección de rostro, sugerencia Ovalado y modelos sobre el rostro, incluidos cabello y barba combinados. Los logs confirmaron carga de recursos. La observación reveló que el 3D tapaba controles y que BLEND producía parches en la barba. Se corrigieron el orden de superficies y los materiales a MASK, y se recompilaron las pruebas. El teléfono se desconectó antes de instalar esta última corrección: su resultado visual en el dispositivo sigue pendiente, no se da por validado.

Pendiente de validación física completa: confirmar las dos correcciones anteriores, encaje en distintas cabezas, giros, pérdida/retorno de rostro, permisos, reanudación, cambio rápido de estilos, FPS y temperatura. Compilar y renderizar en Blender no demuestra el resultado final de CameraX/Filament en el dispositivo. Las capturas privadas de cámara no forman parte del catálogo ni de los recursos del proyecto.

El acabado es una primera biblioteca procedural y requiere aprobación visual en cámara antes de considerarse realismo final. La oclusión de profundidad oculta el cabello VIRTUAL detrás de la cara; no borra cabello REAL de la imagen. En cortes más cortos que el cabello original, éste puede sobresalir. Resolverlo completamente exige reconstruir las zonas que el pelo tapa, fuera del antiguo experimento calvo. La app explica este límite al seleccionar cortes cortos.

El clasificador es una heurística de proporciones, no un diagnóstico ni una garantía estética. Las recomendaciones se deben contrastar con textura, densidad, preferencias y criterio del barbero. Los ajustes y resultados de la nueva pantalla viven sólo durante la sesión.
