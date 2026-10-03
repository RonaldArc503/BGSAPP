"""Reimport exported GLBs and render the actual transport assets for visual QA."""
import sys
from pathlib import Path
import bpy
from mathutils import Vector

sys.path.insert(0,str(Path(__file__).resolve().parent))
import build_assets as build

for name in build.STYLES:
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(build.MODELS/(name+'.glb')))
    models=[o for o in bpy.context.scene.objects if o.type=='MESH']
    assert models,name
    assert sum(len(o.data.polygons) for o in models)<20000
    build.mannequin();camera=build.setup_render()
    bpy.context.scene.cycles.samples=16
    bpy.context.scene.render.threads_mode='FIXED'
    bpy.context.scene.render.threads=4
    camera.location=build.vec((1.75,.48,3.60))
    camera.rotation_euler=(Vector(build.vec((0,.10,0)))-camera.location).to_track_quat('-Z','Y').to_euler()
    bpy.context.scene.render.filepath=str(build.ART/'renders'/(name+'-glb-check.png'))
    bpy.ops.render.render(write_still=True)
    bpy.data.images['Render Result'].save_render(str(build.PREVIEWS/(name+'.png')))
    print('ROUNDTRIP_PASS',name,flush=True)
