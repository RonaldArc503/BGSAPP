# Catálogo original de cortes — Guerrero

Siete cortes y una barba creados mediante Blender, con referencias visuales de la categoría `hombre` del catálogo que consume `GalleryViewModel`.

- `fade.glb` — Mid Fade
- `textured_crop.glb` — Crop texturizado
- `quiff.glb` — Quiff
- `curly_fade.glb` — Rizos + Fade
- `side_part.glb` — Peinado lateral
- `pompadour.glb` — Pompadour
- `buzz_cut.glb` — Buzz Cut
- `beard_fade.glb` — Barba degradada
- `head_occluder.glb` — soporte de profundidad invisible, no seleccionable

Contrato: glTF +Y arriba, +Z hacia el frente; origen en el punto medio de los pómulos 234/454; ancho entre pómulos = 1 unidad. Mantener el origen y dimensiones originales: NO usar `scaleToUnits` ni recentrar cada bounding box. La altura facial de referencia entre frente y mentón es 1.16 unidades. El encaje individual se calibra en el teléfono.

Cada estilo tiene menos de 20.000 triángulos, imágenes PNG embebidas de hasta 1024 píxeles, materiales PBR, fibras y transparencias. No hay texturas externas, geometría de clientes ni fotografías empaquetadas en los filtros. `head_occluder` recibe `colorWrite=false` y `depthWrite=true` en Filament.

Fuentes editables: `art/hair/*.blend`. Generador reproducible: `tools/hair-assets/build_assets.py`. Detalle de referencias, conteos y tamaños: `art/hair/reference-catalog.json`, `manifest.json` y `validation.json`.

Las miniaturas están en `assets/previews`. El modo calvo no forma parte del catálogo.
