"""Validate packaged GLB budgets, embedded maps and catalog integrity (stdlib only)."""
import json
import math
import struct
import sys
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]
ASSETS=ROOT/'feature/facefilter/src/main/assets'
EXPECTED=['pompadour','fade','quiff','buzz_cut','textured_crop','curly_fade','side_part','beard_fade','head_occluder']

def inspect(path):
    raw=path.read_bytes()
    magic,version,length=struct.unpack_from('<4sII',raw)
    assert magic==b'glTF' and version==2 and length==len(raw),str(path)
    offset=12;doc=None;binary=None
    while offset<len(raw):
        n,kind=struct.unpack_from('<II',raw,offset);offset+=8
        chunk=raw[offset:offset+n];offset+=n
        assert len(chunk)==n
        if kind==0x4e4f534a:doc=json.loads(chunk)
        if kind==0x004e4942:binary=chunk
    assert doc and binary
    assert not doc.get('cameras') and not doc.get('animations')
    assert all('uri' not in b for b in doc['buffers'])
    triangles=0;vertices=0
    for mesh in doc['meshes']:
        for primitive in mesh['primitives']:
            assert primitive.get('mode',4)==4
            indices=doc['accessors'][primitive['indices']]
            assert indices['count']%3==0
            triangles+=indices['count']//3
            positions=doc['accessors'][primitive['attributes']['POSITION']]
            vertices+=positions['count']
            assert all(math.isfinite(v) for v in positions['min']+positions['max'])
            assert 'NORMAL' in primitive['attributes']
    assert 0<triangles<20000,(path.name,triangles)
    textures=[]
    for image in doc.get('images',[]):
        assert 'uri' not in image and 'bufferView' in image
        view=doc['bufferViews'][image['bufferView']]
        start=view.get('byteOffset',0);data=binary[start:start+view['byteLength']]
        assert data[:8]==b'\x89PNG\r\n\x1a\n',(path.name,image)
        w,h=struct.unpack_from('>II',data,16)
        assert max(w,h)<=1024,(path.name,w,h)
        textures.append([w,h])
    if path.stem!='head_occluder':
        assert textures and (ASSETS/'previews'/f'{path.stem}.png').is_file()
        assert (ROOT/'art/hair'/f'{path.stem}.blend').is_file()
        assert any(m.get('alphaMode')=='MASK' for m in doc['materials'])
        assert all(m.get('alphaMode')!='BLEND' for m in doc['materials']), 'Hair must use coverage, not sorted translucency'
    assert len(raw)<4*1024*1024
    return dict(id=path.stem,triangles=triangles,vertices=vertices,bytes=len(raw),textures=textures,
                alphaModes=[m.get('alphaMode','OPAQUE') for m in doc['materials']],extensions=doc.get('extensionsUsed',[]))

def main():
    reports=[inspect(ASSETS/'models'/f'{name}.glb') for name in EXPECTED]
    path=ROOT/'art/hair/validation.json';path.write_text(json.dumps(reports,indent=2),encoding='utf-8')
    for report in reports:print(f"PASS {report['id']}: {report['triangles']} triangles; {report['bytes']} bytes; {len(report['textures'])} embedded textures")
    print('PASS: all 8 styles + depth mesh, no external textures, 1K map budget, <20k triangles/model.')

if __name__=='__main__':main()
