"""python view.py out.png W H cam(x,y,z) at(x,y,z) lens|ortho<size> part.bin[:x,y,z[:flipx]] …   a picture of finished parts (alpha when out ends in .webp)"""
import bpy,sys,json,struct,math
import numpy as np
from mathutils import Vector,Matrix
a=sys.argv[1:];out,W,H=a[0],int(a[1]),int(a[2]);cam=Vector(map(float,a[3].split(',')));at=Vector(map(float,a[4].split(',')))
bpy.ops.wm.read_factory_settings(use_empty=True);S=bpy.context.scene
MR={0:(.75,.36),1:(0,.62),2:(0,.45),3:(.9,.28),4:(.1,.6),5:(0,.5),6:(0,.3),7:(0,.5),8:(.9,.05),9:(.9,.3)};MM={}
def mat(i):
    if i not in MM:
        m=MM[i]=bpy.data.materials.new('m%d'%i);m.use_nodes=True;n=m.node_tree;b=next(q for q in n.nodes if q.type=='BSDF_PRINCIPLED');v=n.nodes.new('ShaderNodeVertexColor');v.layer_name='c';b.inputs['Metallic'].default_value,b.inputs['Roughness'].default_value=MR[i]
        if i in(5,6):
            x=n.nodes.new('ShaderNodeMix');x.data_type='RGBA';x.blend_type='MULTIPLY';x.inputs[0].default_value=1;x.inputs[7].default_value=(.52,.27,.17,1) if i==5 else(.66,.40,.30,1);n.links.new(v.outputs[0],x.inputs[6]);n.links.new(x.outputs[2],b.inputs['Base Color'])
        else:n.links.new(v.outputs[0],b.inputs['Base Color'])
    return MM[i]
for s in a[6:]:
    f,*q=s.split(':');B=open(f,'rb').read();n=struct.unpack('<I',B[:4])[0];h=json.loads(B[4:4+n]);B=B[4+n:];of=Vector(map(float,q[0].split(','))) if q and q[0] else Vector()
    for k in h.values():
        for o,nv,i,ni in k['g'].values():
            r=np.frombuffer(B,np.dtype([('p','<i2',3),('_','V2'),('n','i1',3),('_2','V1'),('c','u1',4)]),nv,o);ix=np.frombuffer(B,'<u2',ni,i).reshape(-1,3);P=r['p']/30000;me=bpy.data.meshes.new('m');ix=np.array([t for t in ix if len(set(map(tuple,r['p'][t].tolist())))==3]);me.from_pydata(P.tolist(),[],ix.tolist());me.update()
            m=(r['c'][:,3]/20).round().astype(int);sl=sorted(set(m.tolist()))
            for t in sl:me.materials.append(mat(t))
            for p,t in zip(me.polygons,ix):p.material_index=sl.index(m[t[0]]);p.use_smooth=True
            c=me.color_attributes.new('c','FLOAT_COLOR','POINT');C=np.ones((nv,4));C[:,:3]=(r['c'][:,:3]/255)**2.2*1.27;c.data.foreach_set('color',C.ravel().astype(np.float32));N=r['n']/127.;N/=np.maximum(np.linalg.norm(N,axis=1),1e-6)[:,None];me.normals_split_custom_set_from_vertices([tuple(map(float,q)) for q in N]);ob=bpy.data.objects.new('o',me);ob.location=of;S.collection.objects.link(ob)
def look(o,e,t):
    z=(e-t).normalized();x=Vector((0,1,0)).cross(z).normalized() if abs(z.y)<.99 else Vector((1,0,0));y=z.cross(x);o.matrix_world=Matrix.Translation(e)@Matrix((x,y,z)).transposed().to_4x4()
c=bpy.data.cameras.new('c');co=bpy.data.objects.new('c',c);S.collection.objects.link(co);look(co,cam,at);S.camera=co;c.clip_start=.01
if a[5].startswith('ortho'):c.type='ORTHO';c.ortho_scale=float(a[5][5:])
else:c.lens=float(a[5])
d=(cam-at).normalized()
for e,sz,p in((Vector((.5,1.2,.4))+d*.6,.8,26),(d*1.2+Vector((-.8,.3,-.5)),.8,9),(Vector((0,.4,0))-d,1,14)):
    l=bpy.data.lights.new('l','AREA');l.size=sz;l.energy=p;lo=bpy.data.objects.new('l',l);S.collection.objects.link(lo);look(lo,at+e,at)
w=bpy.data.worlds.new('w');S.world=w;w.use_nodes=True;w.node_tree.nodes['Background'].inputs[0].default_value=(.55,.65,.8,1);w.node_tree.nodes['Background'].inputs[1].default_value=.55
S.render.engine='CYCLES';S.cycles.samples=20;S.cycles.use_denoising=False;S.render.resolution_x=W;S.render.resolution_y=H;S.render.film_transparent=out.endswith('.webp');S.view_settings.view_transform='Standard';S.render.image_settings.file_format='WEBP' if out.endswith('.webp') else 'PNG';S.render.image_settings.color_mode='RGBA';S.render.filepath=out;bpy.ops.render.render(write_still=True)
