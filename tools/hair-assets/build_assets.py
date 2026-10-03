"""Original procedural grooming for Guerrero. Run with Blender --background --python.

Canonical model frame: +X right, +Y up, +Z face forward; 1 unit = cheek width.
Origin = midpoint of landmarks 234/454 at cheek plane. No customer mesh/textures.
All geometry and strand textures generated here. Gallery photos are references only.
"""
import argparse
import json
import math
import random
import struct
import sys
from pathlib import Path

import bpy
import bmesh
import numpy as np
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / 'art' / 'hair'
ASSETS = ROOT / 'feature/facefilter/src/main/assets'
MODELS = ASSETS / 'models'
PREVIEWS = ASSETS / 'previews'
for directory in (ART, MODELS, PREVIEWS, ART / 'textures', ART / 'renders'):
    directory.mkdir(parents=True, exist_ok=True)

STYLES = {
    'pompadour': dict(title='Pompadour', lift=.23, sweep=.38, side=.03, fade=.48, refs=[24, 19], seed=21),
    'fade': dict(title='Mid Fade', lift=.055, sweep=.13, side=.04, fade=.59, refs=[12, 21], seed=22),
    'quiff': dict(title='Quiff', lift=.19, sweep=.29, side=.11, fade=.39, refs=[11, 19], seed=23),
    'buzz_cut': dict(title='Buzz Cut', lift=.003, sweep=.02, side=0, fade=.65, refs=[1, 15, 23], seed=24),
    'textured_crop': dict(title='Crop texturizado', lift=.075, sweep=-.19, side=.025, fade=.59, refs=[3, 4], seed=25),
    'curly_fade': dict(title='Rizos + Fade', lift=.13, sweep=.1, side=0, fade=.58, refs=[6, 10], seed=26),
    'side_part': dict(title='Peinado lateral', lift=.11, sweep=.16, side=.24, fade=.29, refs=[13, 22], seed=27),
    'beard_fade': dict(title='Barba degradada', lift=0, sweep=0, side=0, fade=0, refs=[2, 25], seed=28),
}


def vec(p):
    return (p[0], -p[2], p[1])


def mesh_object(name, vertices, faces, uvs=None):
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([vec(p) for p in vertices], [], faces)
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    if uvs:
        layer = mesh.uv_layers.new(name='UVMap')
        for poly in mesh.polygons:
            for li in poly.loop_indices:
                layer.data[li].uv = uvs[mesh.loops[li].vertex_index]
    for poly in mesh.polygons:
        poly.use_smooth = True
    return obj


def save_texture(name, rgba):
    h, w, _ = rgba.shape
    image = bpy.data.images.new(name, width=w, height=h, alpha=True)
    if 'normal' in name or 'roughness' in name:
        image.colorspace_settings.name = 'Non-Color'
    image.pixels.foreach_set(rgba.astype(np.float32).reshape(-1))
    image.filepath_raw = str(ART / 'textures' / (name + '.png'))
    image.file_format = 'PNG'
    image.save()
    image.pack()
    return image


def strand_textures():
    rng = np.random.default_rng(20260929)
    w, h = 512, 1024
    u, v = np.meshgrid(np.linspace(0, 1, w), np.linspace(0, 1, h))
    alpha = np.zeros((h, w))
    shade = np.zeros((h, w))
    for j in range(42):
        center = (j + .5) / 42
        curve = center + .005 * np.sin(v * 5 + rng.uniform(0, 6)) * v
        width = rng.uniform(.0024, .0044) * (1 - .48*v)
        strand = np.exp(-((u-curve)/width)**4)
        tip = rng.uniform(.78, 1)
        strand *= np.clip((tip-v)*40, 0, 1)
        strand *= np.clip(v*60, 0, 1)
        alpha = np.maximum(alpha, strand)
        shade = np.maximum(shade, strand*rng.uniform(.45, 1.0))
    # Finer flyaways at each edge and distinct, tapered fibers within each card.
    shade *= .9 + .1*np.sin(v*32 + u*9)
    rgba = np.zeros((h,w,4))
    rgba[:,:,:3] = np.array([.115,.073,.048])[None,None,:] * (.6+shade[:,:,None])
    rgba[:,:,3] = alpha
    color = save_texture('strand_atlas', rgba)
    nx = -np.gradient(alpha, axis=1)*.9
    ny = -np.gradient(alpha, axis=0)*.5
    norm = np.stack((nx,ny,np.ones_like(nx)), axis=-1)
    norm /= np.linalg.norm(norm,axis=-1,keepdims=True)
    normal = save_texture('strand_normal',np.dstack((norm*.5+.5,np.ones_like(nx))))
    rough = .56 + .18*(1-shade)
    roughness = save_texture('strand_roughness',np.dstack((rough,rough,rough,np.ones_like(rough))))
    return color, normal, roughness


def material(name, color=None, texture=None, normal=None, roughness=None, alpha=False):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes.get('Principled BSDF')
    bsdf.inputs['Base Color'].default_value = color or (.045,.027,.018,1)
    bsdf.inputs['Roughness'].default_value = .82
    bsdf.inputs['Specular IOR Level'].default_value = .18
    bsdf.inputs['Metallic'].default_value = 0
    if texture:
        image = nodes.new('ShaderNodeTexImage'); image.image = texture
        links.new(image.outputs['Color'],bsdf.inputs['Base Color'])
        if alpha:
            links.new(image.outputs['Alpha'],bsdf.inputs['Alpha'])
    if normal:
        normal.colorspace_settings.name = 'Non-Color'
        image = nodes.new('ShaderNodeTexImage'); image.image = normal
        n = nodes.new('ShaderNodeNormalMap'); n.inputs['Strength'].default_value = .38
        links.new(image.outputs['Color'],n.inputs['Color']); links.new(n.outputs['Normal'],bsdf.inputs['Normal'])
    if roughness:
        roughness.colorspace_settings.name = 'Non-Color'
        image = nodes.new('ShaderNodeTexImage'); image.image = roughness
        links.new(image.outputs['Color'],bsdf.inputs['Roughness'])
    if alpha:
        mat.surface_render_method = 'DITHERED'
        mat.use_transparency_overlap = False
    mat.use_backface_culling = False
    return mat


def scalp_texture(key, config):
    rng = np.random.default_rng(config['seed'])
    n = 1024
    u,v = np.meshgrid(np.linspace(0,1,n),np.linspace(0,1,n))
    # UV v = crown(0)..hairline/nape(1); gradual density, no painted skin.
    fade_start = .38 + (1-config['fade'])*.37
    density = np.clip((.985-v)/max(.04,1-fade_start),0,1)**1.8
    noise = rng.random((n,n))
    fibers = .5+.5*np.sin(u*2400 + 1.8*np.sin(v*12+u*11))
    base = (.022+ .042*fibers + .012*noise)
    rgba = np.zeros((n,n,4))
    rgba[:,:,:3] = base[:,:,None]*np.array([1.0,.72,.51])
    # Tiny discrete stubble transitions to a continuous top, never a solid skin cap.
    rgba[:,:,3] = np.where(noise<density, np.clip(density*2,0,1),0)
    rgba[:,:,3] = np.maximum(rgba[:,:,3],np.clip((density-.60)*2.5,0,1))
    color = save_texture(key+'_scalp',rgba)
    nx = np.cos(u*2400 + 1.8*np.sin(v*12+u*11))*.48
    nz = np.sqrt(1-nx*nx)
    normal = save_texture(key+'_scalp_normal',np.dstack((nx*.5+.5,np.full_like(nx,.5),nz*.5+.5,np.ones_like(nx))))
    return color, normal


def hair_surface(x,z,cfg):
    radius = (x/.535)**2 + ((z+.08)/.56)**2
    base = .22 + .53*math.sqrt(max(.0,1-radius))
    front = (z+.64)/1.12
    lift = cfg['lift'] * (math.sin(math.pi*max(0,min(1,front)))**.8)
    if cfg['title']=='Pompadour': lift *= .7+.65*front
    if cfg['title']=='Quiff': lift *= .55+front
    return base+lift


def scalp(cfg,mat):
    vs,fs,uvs=[],[],[]
    rows,cols=22,64
    for row in range(rows+1):
        t=row/rows
        for col in range(cols+1):
            angle=col/cols*math.tau
            front=(math.cos(angle)+1)/2
            boundary=2.35-1.14*(front**2.8)
            phi=.018 + t*boundary
            x=.537*math.sin(phi)*math.sin(angle)
            z=-.08+.565*math.sin(phi)*math.cos(angle)
            y=.22+.53*math.cos(phi)
            if phi<1.2:
                y+=cfg['lift']*.72*max(0,1-phi/1.2)
            vs.append((x,y,z));uvs.append((col/cols,t))
    for row in range(rows):
        for col in range(cols):
            a=row*(cols+1)+col;fs.append((a,a+1,a+cols+2,a+cols+1))
    obj=mesh_object('Fade base',vs,fs,uvs);obj.data.materials.append(mat)
    return obj


def cards(cfg, mat, curly=False, thin=False):
    rng=random.Random(cfg['seed']+(190 if thin else 0))
    vs,fs,uvs=[],[],[]
    count=(250 if curly else 500) if thin else (360 if curly else 480)
    segments=(8 if curly else 5) if thin else (12 if curly else 8)
    for i in range(count):
        phi=rng.uniform(0,math.tau)
        radius=math.sqrt(rng.random())*(.96 if curly else .998)
        x0=.533*radius*math.sin(phi);z0=-.08+.558*radius*math.cos(phi)
        length=cfg['sweep']*rng.uniform(.6,1.2)
        xshift=cfg['side']*rng.uniform(.5,1.2)
        width=rng.uniform(.018,.043) if not curly else rng.uniform(.012,.023)
        if thin: width=rng.uniform(.0008,.0018)
        start=len(vs)
        rotation=rng.uniform(0,math.tau)
        curl_radius=rng.uniform(.030,.055)
        for j in range(segments+1):
            t=j/segments
            if curly:
                a=rotation+t*math.tau*1.3
                x=x0+curl_radius*(math.cos(a)-math.cos(rotation))
                z=z0-.065*t+.012*math.sin(a)
                y=hair_surface(x0,z0,cfg)+.058+curl_radius*math.sin(a)+.02*t
                dx=-math.sin(a);dz=math.cos(a)
            else:
                x=x0+xshift*t
                z=z0-length*t
                rr=(x/.525)**2+((z+.08)/.55)**2
                if rr>.994:
                    ratio=math.sqrt(.994/rr);x*=ratio;z=-.08+(z+.08)*ratio
                y=hair_surface(x,z,cfg)+(.028 if thin else .014)+rng.uniform(0,.002)+.018*math.sin(t*math.pi)
                if cfg['sweep']<0:
                    # Small irregular forward fringe, a distinctive crop silhouette.
                    y-=.045*t*t*max(0,(z-.20)/.3)
                dx=xshift;dz=-length
            norm=math.sqrt(dx*dx+dz*dz) or 1
            crossx=-dz/norm;crossz=dx/norm
            taper=.92-.60*t**3
            for side in (-1,1):
                vx=x+crossx*width*.5*side*taper
                vz=z+crossz*width*.5*side*taper
                # Curvature across each card keeps normals close to the scalp surface.
                dy=hair_surface(vx,vz,cfg)-hair_surface(x,z,cfg)
                vs.append((vx,y+dy,vz));uvs.append(((side+1)/2,t))
        for j in range(segments):
            a=start+j*2;fs.append((a,a+1,a+3,a+2))
    obj=mesh_object('Fine silhouette fibers' if thin else 'Groom hair cards',vs,fs,uvs);obj.data.materials.append(mat)
    return obj


def beard(mat):
    rng=random.Random(28)
    vs,fs,uvs=[],[],[]
    for i in range(940):
        a=rng.uniform(-1.48,1.48);t0=rng.uniform(0,1)
        side=abs(math.sin(a))
        top=-.39+.40*side**1.5
        bottom=-.72+.19*side
        y0=top*(1-t0)+bottom*t0
        x0=.49*math.sin(a)
        z0=.010+.455*math.cos(a)
        width=rng.uniform(.018,.035)
        length=rng.uniform(.035,.085)*(1-.6*side)
        start=len(vs)
        for j in range(6):
            t=j/5
            y=y0-length*t
            x=x0*(1-.04*t)
            z=z0+.012+.018*math.sin(t*math.pi)
            for sign in (-1,1):
                vs.append((x+sign*width*.5,y,z));uvs.append(((sign+1)/2,t))
        for j in range(5):
            a0=start+j*2;fs.append((a0,a0+1,a0+3,a0+2))
    # Moustache leaves the mouth opening clear.
    for sign in (-1,1):
        for i in range(60):
            start=len(vs);x0=sign*rng.uniform(.025,.20);y0=rng.uniform(-.22,-.27)
            for j in range(6):
                t=j/5;x=x0+sign*.04*t;y=y0-.05*t
                for edge in (-1,1):
                    vs.append((x+edge*.009,y,.448-.12*abs(x)))
                    uvs.append(((edge+1)/2,t))
            for j in range(5):
                a0=start+j*2;fs.append((a0,a0+1,a0+3,a0+2))
    obj=mesh_object('Beard groom',vs,fs,uvs);obj.data.materials.append(mat)
    return obj


def beard_base():
    rng=np.random.default_rng(401)
    u,v=np.meshgrid(np.linspace(0,1,512),np.linspace(0,1,512))
    noise=rng.random((512,512))
    density=np.clip(v*6,0,1)*np.clip((1-v)*10,0,1)
    rgba=np.zeros((512,512,4));rgba[:,:,:3]=np.array([.032,.022,.016])
    rgba[:,:,3]=density*(.72+.28*noise)
    tex=save_texture('beard_density',rgba)
    vs,fs,uvs=[],[],[]
    cols,rows=64,12
    for row in range(rows+1):
        t=row/rows
        for col in range(cols+1):
            a=-1.48+2.96*col/cols;side=abs(math.sin(a))
            top=-.39+.40*side**1.5;bottom=-.72+.19*side
            vs.append((.486*math.sin(a),top*(1-t)+bottom*t,.009+.453*math.cos(a)))
            uvs.append((col/cols,t))
    for row in range(rows):
        for col in range(cols):
            k=row*(cols+1)+col;fs.append((k,k+cols+1,k+cols+2,k+1))
    obj=mesh_object('Beard density foundation',vs,fs,uvs)
    obj.data.materials.append(material('Beard soft root',texture=tex,alpha=True))
    return obj


def ellipsoid(name,center,radii,mat,segments=48,rings=32):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments,ring_count=rings,location=vec(center))
    obj=bpy.context.object;obj.name=name
    obj.scale=(radii[0],radii[2],radii[1])
    bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    obj.data.materials.append(mat)
    for polygon in obj.data.polygons:polygon.use_smooth=True
    return obj


def mannequin():
    skin=material('Display mannequin - not exported',(.28,.215,.16,1))
    eyes=material('Eye recess',(.025,.02,.018,1))
    objects=[]
    objects.append(ellipsoid('Display head',(0,-.025,-.10),(.508,.78,.515),skin))
    objects.append(ellipsoid('Jaw',(0,-.38,.005),(.405,.33,.40),skin))
    objects.append(ellipsoid('Neck',(0,-.90,-.13),(.245,.36,.245),skin))
    objects.append(ellipsoid('Shoulders',(0,-1.22,-.12),(.84,.21,.39),skin))
    objects.append(ellipsoid('Nose',(0,.06,.405),(.082,.18,.13),skin))
    for sign in (-1,1):
        objects.append(ellipsoid('Ear',(sign*.51,-.01,-.02),(.075,.19,.073),skin))
        objects.append(ellipsoid('Eye',(sign*.195,.21,.38),(.087,.028,.024),eyes))
        objects.append(ellipsoid('Brow',(sign*.195,.28,.383),(.10,.024,.032),eyes))
    objects.append(ellipsoid('Lips',(0,-.255,.373),(.147,.023,.028),skin))
    return objects


def export_glb(objects,path):
    bpy.ops.object.select_all(action='DESELECT')
    for obj in objects:obj.select_set(True)
    bpy.context.view_layer.objects.active=objects[0]
    bpy.ops.export_scene.gltf(filepath=str(path),export_format='GLB',use_selection=True,
        export_yup=True,export_animations=False,export_cameras=False,export_lights=False,
        export_extras=True,export_image_format='AUTO',export_materials='EXPORT')
    finalize_alpha(path)


def finalize_alpha(path):
    # Hair is coverage, not translucent glass. MASK avoids triangle-order artifacts on Filament.
    raw=path.read_bytes();offset=12;doc=None;binary=None
    while offset<len(raw):
        length,kind=struct.unpack_from('<II',raw,offset);offset+=8
        chunk=raw[offset:offset+length];offset+=length
        if kind==0x4e4f534a:doc=json.loads(chunk)
        elif kind==0x004e4942:binary=chunk
    for mat in doc.get('materials',[]):
        if mat.get('alphaMode')=='BLEND':
            mat['alphaMode']='MASK';mat['alphaCutoff']=.42
    encoded=json.dumps(doc,separators=(',',':'),ensure_ascii=False).encode('utf-8')
    encoded+=b' '*((-len(encoded))%4)
    binary+=b'\0'*((-len(binary))%4)
    body=struct.pack('<II',len(encoded),0x4e4f534a)+encoded+struct.pack('<II',len(binary),0x004e4942)+binary
    path.write_bytes(struct.pack('<4sII',b'glTF',2,len(body)+12)+body)


def light(name, location, power, size, color):
    data=bpy.data.lights.new(name,'AREA');data.energy=power;data.shape='DISK';data.size=size;data.color=color
    obj=bpy.data.objects.new(name,data);bpy.context.collection.objects.link(obj);obj.location=vec(location)
    obj.rotation_euler=(Vector(vec((0,.2,0)))-obj.location).to_track_quat('-Z','Y').to_euler()


def setup_render():
    scene=bpy.context.scene
    scene.render.engine='CYCLES';scene.cycles.samples=24
    scene.cycles.use_denoising=True
    scene.render.resolution_x=480;scene.render.resolution_y=600;scene.render.resolution_percentage=100
    scene.render.image_settings.file_format='PNG';scene.render.film_transparent=False
    scene.world=bpy.data.worlds.new('Studio')
    scene.world.use_nodes=True
    scene.world.node_tree.nodes['Background'].inputs['Color'].default_value=(.065,.071,.082,1)
    scene.world.node_tree.nodes['Background'].inputs['Strength'].default_value=.7
    scene.view_settings.view_transform='AgX'
    light('Key',(2,3,4),350,3,(1,.88,.75))
    light('Fill',(-3,1,2),240,3,(.76,.84,1))
    light('Rim',(1,2,-3),450,2,(1,.87,.69))
    data=bpy.data.cameras.new('Preview camera');camera=bpy.data.objects.new('Preview camera',data)
    bpy.context.collection.objects.link(camera);scene.camera=camera
    data.type='ORTHO';data.ortho_scale=2.85
    camera.location=vec((1.75,.48,3.60))
    camera.rotation_euler=(Vector(vec((0,.10,0)))-camera.location).to_track_quat('-Z','Y').to_euler()
    return camera


def main():
    parser=argparse.ArgumentParser();parser.add_argument('--only');parser.add_argument('--no-render',action='store_true');parser.add_argument('--finalize-only',action='store_true')
    args=parser.parse_args(sys.argv[sys.argv.index('--')+1:] if '--' in sys.argv else [])
    if args.finalize_only:
        for path in MODELS.glob('*.glb'):finalize_alpha(path)
        manifest_path=ART/'manifest.json'
        if manifest_path.exists():
            records=json.loads(manifest_path.read_text(encoding='utf-8'))
            for record in records:record['bytes']=(MODELS/(record['id']+'.glb')).stat().st_size
            manifest_path.write_text(json.dumps(records,indent=2),encoding='utf-8')
        return
    manifest=[]
    for key,cfg in STYLES.items():
        if args.only and key not in args.only.split(','):continue
        bpy.ops.wm.read_factory_settings(use_empty=True)
        color,normal,roughness=strand_textures()
        card_mat=material('Original brown-black fibers',texture=color,normal=normal,roughness=roughness,alpha=True)
        if key=='beard_fade':
            models=[beard_base(),beard(card_mat)]
        else:
            scalp_color,scalp_normal=scalp_texture(key,cfg)
            base_mat=material('Stubble density fade',texture=scalp_color,normal=scalp_normal,alpha=True)
            models=[scalp(cfg,base_mat)]
            if key!='buzz_cut':
                models.append(cards(cfg,card_mat,key=='curly_fade'))
                models.append(cards(cfg,material('Fine matte hair',(.018,.012,.008,1)),key=='curly_fade',True))
        for obj in models:
            obj['creator']='Guerrero Barber Shop procedural groom'
            obj['coordinate_contract']='cheek width=1; origin=cheek midpoint; +Z forward; +Y up (glTF)'
        export_glb(models,MODELS/(key+'.glb'))
        triangles=sum(sum(len(p.vertices)-2 for p in obj.data.polygons) for obj in models)
        assert triangles < 20000,(key,triangles)
        mannequin();camera=setup_render()
        bpy.ops.wm.save_as_mainfile(filepath=str(ART/(key+'.blend')))
        if not args.no_render:
            for angle,suffix in ((26,'threequarter'),(0,'front'),(85,'side')):
                a=math.radians(angle);camera.location=vec((4*math.sin(a),.48,4*math.cos(a)))
                camera.rotation_euler=(Vector(vec((0,.10,0)))-camera.location).to_track_quat('-Z','Y').to_euler()
                bpy.context.scene.render.filepath=str(ART/'renders'/(key+'-'+suffix+'.png'))
                bpy.ops.render.render(write_still=True)
                if suffix=='threequarter':
                    bpy.data.images['Render Result'].save_render(str(PREVIEWS/(key+'.png')))
        manifest.append(dict(id=key,title=cfg['title'],triangles=triangles,bytes=(MODELS/(key+'.glb')).stat().st_size,
            galleryCategory='hombre',referenceIndices=cfg['refs'],source='original procedural geometry and textures'))
        print('ASSET_COMPLETE',json.dumps(manifest[-1]),flush=True)
    if not args.only:
        bpy.ops.wm.read_factory_settings(use_empty=True)
        occluder=ellipsoid('Depth only head',(0,-.025,-.105),(.493,.755,.497),material('Depth only'))
        export_glb([occluder],MODELS/'head_occluder.glb')
    (ART/('manifest-'+args.only+'.json' if args.only else 'manifest.json')).write_text(json.dumps(manifest,indent=2),encoding='utf-8')


if __name__=='__main__':main()
