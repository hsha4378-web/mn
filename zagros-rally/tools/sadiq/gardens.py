"""The gardens along the raised highway, read from the satellite picture (run in the work folder of join.py): map/khurmal/orch.json, in the form of map/sirwan/orch.json (js/map.js, D.orch). Rows of trees are seen, which fruit is not: most are pomegranates, as the player says"""
import sys,os,json,math,io,numpy as np
TL='/home/user/mn/zagros-rally/tools';os.environ['CITY_TMP']='/tmp/claude-0/s/335122578420/scratchpad/sadiq/city';sys.argv=['city.py','halabja','none'];sys.path[:0]=[TL,TL+'/sirwan']
import city;from PIL import Image,ImageDraw;from scipy import ndimage as ni;import concurrent.futures as cf
W='/home/user/mn/zagros-rally/app/src/main/assets/www/map/';H=json.load(open(W+'halabja/map.json'));OX,OZ=H['x'],H['z'];print('halabja',OX,OZ,city.LON0,city.LAT0)
L=np.array([p[:2] for l in json.load(open(TL+'/sadiq/bank.json'))['lines'] for p in l],float)
PT=float(os.environ.get('PT',4));z=17;n=2**z;st=1.;x0,z0,x1,z1=-12300,-14400,2100,-3900
tx=lambda x:(city.LON0+(x-OX)/city.KX+180)/360*n;ty=lambda q:(1-np.arcsinh(np.tan(np.radians(city.LAT0-(q-OZ)/city.KY)))/math.pi)/2*n
nx,nz=int(x1-x0),int(z1-z0);A=np.zeros((nz,nx,3),'u1');miss=[];cache={}
def tile(p):
    u=f'https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{p[1]}/{p[0]}'
    for k in range(4):
        try:r=city.S().get(u,timeout=30);r.raise_for_status();return np.asarray(Image.open(io.BytesIO(r.content)).convert('RGB'))
        except Exception:pass
    miss.append(p);return np.full((256,256,3),120,'u1')
def block(b):
    i,j=b;s=300;gx=x0+i*s+np.arange(s)+.5;gz=z0+j*s+np.arange(s)+.5
    if np.hypot(L[:,0]-gx[150],L[:,1]-gz[150]).min()>760:return
    fx,fy=tx(gx),ty(gz);a,b_,c,e=int(fx[0]-.01),int(fx[-1]+.01),int(fy[0]-.01),int(fy[-1]+.01);T=np.zeros(((e-c+1)*256,(b_-a+1)*256,3),'u1')
    for x in range(a,b_+1):
        for y in range(c,e+1):T[(y-c)*256:(y-c+1)*256,(x-a)*256:(x-a+1)*256]=tile((x,y))
    yy,xx=np.meshgrid((fy-c)*256-.5,(fx-a)*256-.5,indexing='ij');A[j*s:(j+1)*s,i*s:(i+1)*s]=np.stack([ni.map_coordinates(T[...,k].astype('f4'),[yy,xx],order=1,mode='nearest') for k in range(3)],-1)
with cf.ThreadPoolExecutor(24) as ex:list(ex.map(block,[(i,j) for j in range(nz//300) for i in range(nx//300)]))
np.save('strip.npy',A);print('missing',len(miss))

B=A.astype('f4');V=B.mean(2);gi=B[...,1]-(B[...,0]+B[...,2])/2
hp=V-ni.uniform_filter(V,7);tx_=np.sqrt(ni.uniform_filter(hp*hp,11));g=ni.uniform_filter(gi,7);v=ni.uniform_filter(V,7);ok=ni.uniform_filter(V,7)>3
# trees in rows: green, not as bright as a field of grass, and never smooth
m=ok&(g>5)&(v<105)&(tx_>5.5);k=int(-5480-z0)   # south of here the picture is another one, pale and from spring
print('pale part: green',np.percentile(g[k:][ok[k:]],[10,50,90]).round(1),'texture',np.percentile(tx_[k:][ok[k:]],[10,50,90]).round(1));m[k:]=(ok&(g>1.5)&(tx_>PT))[k:];m=ni.binary_closing(m,iterations=3);m=ni.binary_opening(m,iterations=7)

import rasterio.features as rf
from shapely.geometry import shape,LineString
from shapely import union_all
m=ni.binary_opening(ni.binary_fill_holes(m),iterations=5);bk=union_all([LineString([p[:2] for p in l]).buffer(34) for l in json.load(open(TL+'/sadiq/bank.json'))['lines']])
O=[];ar=0;rnd=np.random.default_rng(7)
from shapely.geometry import Point
HS=[h for d in('khurmal','sadiq') for h in json.load(open(W+d+'/houses.json')) if h and x0<h[0]<x1 and z0<h[1]<z1];bk=bk.union(union_all([Point(h[:2]).buffer(17) for h in HS]))   # not in the villages
for a,val in rf.shapes(m.astype('uint8'),mask=m):
    for g in getattr(shape(a).buffer(-4).buffer(4).simplify(2.5),'geoms',[shape(a).buffer(-4).buffer(4).simplify(2.5)]):
        from shapely.affinity import translate
        g=translate(g,x0,z0).difference(bk)
        for g in getattr(g,'geoms',[g]):
            if g.area<1400:continue
            r=np.array(g.minimum_rotated_rectangle.exterior.coords);e=max((r[1]-r[0],r[2]-r[1]),key=lambda q:np.hypot(*q));k=rnd.random();k=0 if k<.84 else 1
            O.append([k,round(float(math.atan2(e[1],e[0])),3),4.2,3.3 if k==0 else 4,round(float(rnd.uniform(1.12,1.4)),2),1,[[int(round(v*2)) for p in q.coords[:-1] for v in p] for q in [g.exterior,*[h for h in g.interiors if h.length>40]]]]);ar+=g.area
# the player: along this road it is mostly pomegranate gardens. So every other free strip beside it becomes one, rows along the real direction of the road
from shapely.geometry import Polygon
from shapely.strtree import STRtree
RV=[];
for t in('khurmal','sadiq'):
    M=json.load(open(W+t+'/map.json'));V=np.fromfile(W+t+'/rivers.bin','<f4').reshape(-1,3);o=0
    for r in M['rivers']:
        if r[1]>1:RV.append(LineString(V[o:o+r[1],:2]).buffer(r[0]+6))
        o+=r[1]
    R_=np.fromfile(W+t+'/roads.bin','<f4').reshape(-1,4);o=0
    for e in M['edges']:
        if e[3]>1:RV.append(LineString(R_[o:o+e[3],:2]).buffer(e[4]+4))
        o+=e[3]
    RV+=[Polygon(l['r']).buffer(6) for l in M['lakes']]
RV+=[Polygon([(q[6][0][i]/2,q[6][0][i+1]/2) for i in range(0,len(q[6][0]),2)]).buffer(5) for q in O]+[Point(h[:2]).buffer(24) for h in HS];TR=STRtree(RV);more=0
for l in json.load(open(TL+'/sadiq/bank.json'))['lines']:
    P=np.array([p[:2] for p in l],float)
    for sd in(-1,1):
        i=2
        while i<len(P)-5:
            n=int(rnd.integers(2,5));t=P[i+n]-P[i];t/=np.hypot(*t);m_=np.array([-t[1],t[0]])*sd;d0=36+float(rnd.random())*10;d1=d0+float(rnd.integers(90,190));a_,b_=P[i]+t*4,P[i+n]-t*4;i+=n
            if rnd.random()>.62:continue
            g=Polygon([a_+m_*d0,b_+m_*d0,b_+m_*d1,a_+m_*d1]);j=TR.query(g,predicate='intersects')
            if len(j):g=g.difference(union_all([RV[k] for k in j]))
            for g in getattr(g,'geoms',[g]):
                g=g.buffer(-5).buffer(5)
                if g.is_empty or g.area<1500 or g.geom_type!='Polygon':continue
                g=g.simplify(1.5);O.append([0,round(float(math.atan2(m_[1],m_[0])),3),4.2,3.3,round(float(rnd.uniform(1.1,1.35)),2),1,[[int(round(v*2)) for p in g.exterior.coords[:-1] for v in p]]]);more+=g.area;ar+=g.area
print('more beside the road, ha',round(more/1e4))
json.dump(O,open(W+'khurmal/orch.json','w'),separators=(',',':'));print('gardens',len(O),'ha',round(ar/1e4),os.path.getsize(W+'khurmal/orch.json')//1024,'KB')
im=Image.fromarray(A[::5,::5]);d_=ImageDraw.Draw(im)
for q in O:
    for l in q[6]:d_.line([((l[i]/2-x0)/5,(l[i+1]/2-z0)/5) for i in range(0,len(l),2)]+[((l[0]/2-x0)/5,(l[1]/2-z0)/5)],fill='#f00' if q[0]==0 else '#ff0')
im=Image.fromarray(A[int(-5700-z0)::2,int(300-x0)::2]);d_=ImageDraw.Draw(im)
for q in O:
    for l in q[6]:d_.line([((l[i]/2-300)/2,(l[i+1]/2+5700)/2) for i in range(0,len(l),2)],fill='#f00' if q[0]==0 else '#ff0')
im.save('strip.jpg',quality=86)
