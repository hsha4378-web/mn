# How likely is each spot of the satellite picture a roof? Learnt from the houses the map already has; what they look like, how far it is from a spot to the next shadow in
# four directions and to the next street. Written beside the picture as roof.npy (0.8 m grid), used by fit.py.
#   python3 roofmap.py <img.npy: 0.4 m per pixel, first pixel at x -1000, z -1300> <map folder, not fitted yet> [output]
import sys,os,json,math,time,numpy as np,shapely
from scipy import ndimage as ni
from PIL import Image,ImageDraw
from sklearn.ensemble import HistGradientBoostingClassifier as HG
W=sys.argv[2].rstrip('/');here=os.path.dirname(os.path.abspath(__file__));X0,Z0,ST=-1000,-1300,.4;t0=time.time();a=math.radians(311.5);s=(math.sin(a),-math.cos(a));p_=(-s[1],s[0])
I=np.load(sys.argv[1],mmap_mode='r').astype('f4');H=json.load(open(W+'/houses.json'));J=json.load(open(W+'/places.json'));M=json.load(open(W+'/map.json'));drop=set(J['drop'])
g=I.mean(2);green=2*I[...,1]-I[...,0]-I[...,2];ref=ni.percentile_filter(g[::5,::5],70,size=15);rel=g/ni.zoom(ref,(g.shape[0]/ref.shape[0],g.shape[1]/ref.shape[1]),order=1)
def box(h):c,q=math.cos(h[2]),math.sin(h[2]);dx=h[10] if len(h)>10 else 0;return shapely.Polygon([(h[0]+c*u-q*v,h[1]+q*u+c*v) for u,v in((dx-h[5]/2,h[7]-h[6]/2),(dx+h[5]/2,h[7]-h[6]/2),(dx+h[5]/2,h[7]+h[6]/2),(dx-h[5]/2,h[7]+h[6]/2))])
A=[box(h) for h in H];C=np.array([(p.centroid.x,p.centroid.y) for p in A]);bad=set()
for x,z in json.load(open(here+'/roofs.json'))['false']:
    d=np.hypot(C[:,0]-x,C[:,1]-z)
    if d.min()<3:bad.add(int(d.argmin()))
def ras(L,gr=0):
    im=Image.new('L',(g.shape[1],g.shape[0]));d=ImageDraw.Draw(im)
    for p in L:
        p=p.buffer(gr) if gr else p
        for q in getattr(p,'geoms',[p]):
            if q.geom_type=='Polygon' and not q.is_empty:d.polygon([((x-X0)/ST,(z-Z0)/ST) for x,z in q.exterior.coords],fill=1)
    return np.asarray(im)>0
good=[p for i,p in enumerate(A) if i not in drop and i not in bad]+[box(h) for h in J['add']]+[shapely.Polygon(q['p']).buffer(0) for p in J['places'] for q in p['parts'] if q['s'] in 'somhwl']
R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4);o=0;im=Image.new('L',(g.shape[1],g.shape[0]));d=ImageDraw.Draw(im)
for a,b,k,n,hw,one in M['edges']:
    r=R[o:o+n];o+=n;d.line([((q[0]-X0)/ST,(q[1]-Z0)/ST) for q in r],fill=1,width=max(1,int(round(2*hw/ST))))
rdist=ni.distance_transform_edt(np.asarray(im)==0)*ST
G=ras(good);Gi=ras(good,-.7);Go=ras(good,1.3);Wr=ras([A[i] for i in bad],.3);Sh=ras([shapely.Polygon(q[1]).buffer(0) for q in J['outer']['sheet']],.5)
near=ni.binary_dilation(G[::5,::5],iterations=20).repeat(5,0).repeat(5,1)[:g.shape[0],:g.shape[1]];near=np.pad(near,((0,g.shape[0]-near.shape[0]),(0,g.shape[1]-near.shape[1])))
gf=ni.gaussian_filter;rs=gf(rel,.9);dark=rs<.62
def shift(m,x,z):return int(round(z*m/ST)),int(round(x*m/ST))
def run(x,z,mx=16):
    """distance along (x,z) to the first dark spot"""
    D=np.full(dark.shape,mx,'f4');h,w=dark.shape
    for m in np.arange(mx,0,-.4):
        dy,dx=shift(m,x,z);q=np.zeros_like(dark);q[max(0,-dy):h-max(0,dy),max(0,-dx):w-max(0,dx)]=dark[max(0,dy):h-max(0,-dy),max(0,dx):w-max(0,-dx)];D[q]=m
    return D
def off(x,z,m):dy,dx=shift(m,x,z);return np.roll(rs,(-dy,-dx),(0,1))
F=[rs,gf(green,1.2),gf(I[...,0]-I[...,2],1.2)]+[np.sqrt(np.maximum(gf(rel*rel,k)-gf(rel,k)**2,0)) for k in(1.5,3.5,8)]+[gf(rel,k) for k in(3,7,16)]+[run(*s),run(-s[0],-s[1]),run(*p_,10),run(-p_[0],-p_[1],10),np.minimum(rdist,20)]
F+=[off(*s,m) for m in(1.2,2.4,4,6,9)]+[off(-s[0],-s[1],m) for m in(1.2,2.4,4,6,9)]+[off(*p_,m) for m in(-5,-2.4,2.4,5)];print('looked at the picture',round(time.time()-t0),flush=True)
rng=np.random.default_rng(3);pos=np.flatnonzero((Gi&~Sh&near).ravel());neg=np.flatnonzero((near&~Go&~Sh).ravel());ng=np.flatnonzero((Wr&~Go).ravel());n1,n0=min(len(pos),160000),min(len(neg),170000)
ix=np.r_[rng.choice(pos,n1,False),rng.choice(neg,n0,False),rng.choice(ng,min(len(ng),16000),False)];y=np.r_[np.ones(n1),np.zeros(len(ix)-n1)];X=np.stack([f.ravel()[ix] for f in F],1)
fit=lambda X,y,k:HG(max_iter=160,max_leaf_nodes=40,min_samples_leaf=120,learning_rate=.12,random_state=k).fit(X,y)
# roofs the map does not have stand among the examples for "no roof": what looks like a roof there is left out, then it learns once more
p=fit(X,y,1).predict_proba(X)[:,1];keep=(y==1)|(p<.5);keep[n1+n0:]=True;cl=fit(X[keep],y[keep],2);print('left out',int((~keep).sum()),round(time.time()-t0),flush=True)
P=np.zeros((g.shape[0]//2,g.shape[1]//2),'f4');q=np.flatnonzero(near[::2,::2][:P.shape[0],:P.shape[1]].ravel())
for a in range(0,len(q),1500000):b=q[a:a+1500000];P.ravel()[b]=cl.predict_proba(np.stack([f[::2,::2][:P.shape[0],:P.shape[1]].ravel()[b] for f in F],1))[:,1]
np.save(sys.argv[3] if len(sys.argv)>3 else os.path.join(os.path.dirname(os.path.abspath(sys.argv[1])),'roof.npy'),P);g2=G[::2,::2][:P.shape[0],:P.shape[1]];print('on known roofs',P[g2].mean().round(3),'elsewhere',P[~g2].mean().round(3),'seconds',round(time.time()-t0))
