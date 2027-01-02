#!/usr/bin/env python3
"""Builds one town at full size (1:1) for the game, from open data.

  python3 tools/city.py sirwan fetch     download the source rows into $CITY_TMP (default ./build/city/<town>)
  python3 tools/city.py sirwan build     write app/src/main/assets/www/map/<town>/

Needs: numpy scipy shapely pandas pyarrow requests pillow rasterio scikit-learn
"""
import sys,os,re,io,json,math,threading,concurrent.futures as cf
import numpy as np,pandas as pd,shapely,requests
from shapely import affinity
from scipy import ndimage as ni,sparse as sp
from scipy.spatial import cKDTree
from scipy.sparse.linalg import spsolve

TOWNS={
 'sirwan':dict(floors=1, # the houses here are single-storey
   n='سیروان',lon=45.940,lat=35.254,mosque=True,center=(-40,-60),
   fix={'یارگای تاتان':'یاریگای تاتان','گەراجی سیروان_هەلەبجە':'گەراجی سیروان - هەڵەبجە','نوسینگەی چوار وەرز':'نووسینگەی چوار وەرز','بەکراوە':'بەکراوا','Baxi Haji Mosab':'باخی حاجی موسعەب','مشتل دروازة في حلبجة/Mashtal darwaza/نەمامگەی دەروازەلەهەڵەبجە':'نەمامگەی دەروازە'},
   boards={'n':['سەیدسادق','سلێمانی'],'s':['هەڵەبجە']},far=(61,33),
   # satellite picture for the houses: its area, how far it is moved to lie on the streets, and the same for the public footprints
   img=dict(box=(-1000,-1300,1100,1500),shift=(.6,-5.9)),foot=(-2.4,-4.8)),
 # its square begins where that of Sirwan ends: 4096 m further east, 8192 m further south, in the same metres (tools/halabja/join.py puts both on one map).
 # osm: footprints from Overture (OpenStreetMap, ODbL) only; those of GlobalBuildingAtlas may not be sold
 'halabja':dict(n='هەڵەبجە',lon=45.940+4096/(math.cos(math.radians(35.254))*111320),lat=35.254-8192/110850,kx=math.cos(math.radians(35.254))*111320,center=(270,150),osm=True,plot=11.,
   fix={},boards={'n':['سیروان','سلێمانی'],'s':['هەڵەبجە']},far=(61,33)),
 # everything of the 16 x 20 km world outside the squares of Sirwan and Halabja; its square of 20 km has x 4096, z 2048 (metres of Sirwan) in the middle (tools/khurmal/join.py)
 'khurmal':dict(n='خورماڵ',lon=45.940+4096/(math.cos(math.radians(35.254))*111320),lat=35.254-2048/110850,kx=math.cos(math.radians(35.254))*111320,half=10240,center=(4770,-7000),floors=None,plot=11.5,foot=(-2,-5),
   clip=[(-8188,-10236),(8188,-10236),(8188,10236),(4100,10236),(4100,2052),(4,2052),(4,-6140),(-8188,-6140)],fix={},boards={'n':['سەیدسادق','سلێمانی'],'s':['هەڵەبجە']},far=(61,33)),
 # the land north and west of that world; its square of 16 km has x -4096, z -12288 in the middle (tools/sadiq/join.py). Only outlines that may be used for anything: Overture (OpenStreetMap, Microsoft; ODbL)
 'sadiq':dict(n='سەیدسادق',lon=45.940-4096/(math.cos(math.radians(35.254))*111320),lat=35.254+12288/110850,kx=math.cos(math.radians(35.254))*111320,half=8192,center=(-2585,1203),osm=True,plot=11.5,
   clip=[(-8188,-4092),(8188,-4092),(8188,4092),(-4,4092),(-4,8188),(-8188,8188)],fix={},boards={'n':['سلێمانی'],'s':['سیروان','هەڵەبجە']},far=(61,33)),
}
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KEY,CMD=sys.argv[1],sys.argv[2];T=TOWNS[KEY];TMP=os.environ.get('CITY_TMP',os.path.join(ROOT,'build/city',KEY));os.makedirs(TMP,exist_ok=True)
OUT=os.environ.get('CITY_OUT',os.path.join(ROOT,'app/src/main/assets/www/map',KEY))
HALF=T.get('half',4096);LON0,LAT0=T['lon'],T['lat'];KX=T.get('kx',math.cos(math.radians(LAT0))*111320);KY=110850
BB=(LON0-HALF/KX,LAT0-HALF/KY,LON0+HALF/KX,LAT0+HALF/KY)
W=H=HALF//8;C=16;X0=Z0=-HALF
f_=lambda n:os.path.join(TMP,n)
# the map does not lie exactly on the picture the houses were measured on. <town>/streets.json, measured on that picture, says how far everything on the map has
# to move: shift = by district [x, z, dx, dz] in metres, fine = for points along every single street [x, z, dx, dz] with dx, dz in decimetres,
# main = the middle lines of the two carriageways of the main road, traced by hand
FIT=os.path.join(ROOT,'tools',KEY,'streets.json');FIT=json.load(open(FIT)) if os.path.exists(FIT) else None
if FIT:FIT['tree']=cKDTree([q[:2] for q in FIT['fine']])
def moved(p):
    if not FIT or not len(p):return p
    q=np.array(FIT['shift'],float);m=np.median(q[:,2:],0);w=np.exp(-((p[:,None]-q[None,:,:2])**2).sum(2)/2/170**2);far=(w@q[:,2:]+1e-3*m)/(w.sum(1)[:,None]+1e-3)
    f=np.array(FIT['fine'],float);d,i=FIT['tree'].query(p,k=10);w=np.exp(-d**2/2/14**2);return p+((w[:,:,None]*f[i,2:]/10).sum(1)+.02*far)/(w.sum(1)[:,None]+.02)
proj=lambda g:shapely.transform(g,lambda p:moved(np.c_[(p[:,0]-LON0)*KX,-(p[:,1]-LAT0)*KY]))
flat=lambda g:shapely.transform(g,lambda p:np.c_[(p[:,0]-LON0)*KX,-(p[:,1]-LAT0)*KY])
def lanes(sg,sG):
    """puts the carriageways of the main road where the picture shows them; whatever joins them there comes along"""
    if not FIT:return sG
    ML=[shapely.LineString(l) for l in FIT['main']];sG=[shapely.transform(g,lambda p:np.round(p,2)) for g in sG];main=[];N={}
    for i,(_,r) in enumerate(sg.iterrows()):
        if r['class']=='trunk' and str(r.subclass)!='link' and 'backward' in str(r.access_restrictions) and sG[i].geom_type=='LineString':
            p=shapely.get_coordinates(sG[i]);l=ML[0];s=l.project(sG[i].centroid);a,b=l.interpolate(max(0,s-5)),l.interpolate(min(l.length,s+5));main.append((i,0 if (p[-1]-p[0])@[b.x-a.x,b.y-a.y]>0 else 1))
    end=[]
    for k,l in enumerate(ML):
        U_=shapely.union_all([sG[i] for i,q in main if q==k]);end.append([(np.array(e),np.array(e)-shapely.get_coordinates(shapely.shortest_line(U_,shapely.Point(e)))[0]) for e in(l.coords[0],l.coords[-1])])
    for i,k in main:
        g=shapely.segmentize(sG[i],14);l=ML[k];q=[]
        for p in shapely.get_coordinates(g):
            s=l.project(shapely.Point(p))
            if 0<s<l.length:c=l.interpolate(s);n=(c.x,c.y)
            else:e,d=end[k][0 if s<=0 else 1];n=tuple(p+d*max(0,1-math.hypot(*(p-e))/300))
            N[tuple(p)]=n;q.append(n)
        sG[i]=shapely.LineString(q)
    M_={i for i,_ in main}
    for i,g in enumerate(sG):
        if i not in M_:
            p=shapely.get_coordinates(g)
            if any(tuple(v) in N for v in p):sG[i]=shapely.set_coordinates(g,np.array([N.get(tuple(v),v) for v in p]))
    return np.array(sG)

def settle(L,HWC):
    """every street goes where the picture shows it (lanes.py). The main road was traced by hand already; streets.json hold: [x,z] the street at this spot stays, [x,z,r] all in
    this circle stay"""
    f=f_('img.npy')
    if not FIT or 'img' not in T or not os.path.exists(f):return L
    import lanes as LN
    b=T['img']['box'];g=f_('roadq.npy')
    if not os.path.exists(g):np.save(g,LN.likeness(np.load(f),[(p,HWC[c][1]) for p,c,*_ in L],b[0],b[1]))
    cnt={}
    for p,*_ in L:
        for i,v in enumerate(map(tuple,p)):cnt[v]=cnt.get(v,0)+(2 if i in(0,len(p)-1) else 1)
    P,ends,own=[],[],[]
    for j,(p,c,*_) in enumerate(L):
        a=0
        for i in range(1,len(p)):
            if i==len(p)-1 or cnt[tuple(p[i])]>1:P.append((p[a:i+1],HWC[c][1]));ends.append((tuple(p[a]),tuple(p[i])));own.append(j);a=i
    V=sorted({q for e in ends for q in e});par=list(range(len(V)));ix={q:i for i,q in enumerate(V)}
    def root(i):
        while par[i]!=i:i=par[i]
        return i
    for a,c in cKDTree(V).query_pairs(3):par[root(a)]=root(c)          # they become one crossing later on
    ends=[(root(ix[a]),root(ix[c])) for a,c in ends];LS=[shapely.LineString(p) for p,_ in P];tr=shapely.STRtree(LS);hold=set()
    for q in FIT.get('hold',[]):
        c=shapely.Point(q[:2])
        if len(q)>2:hold|={i for i,l in enumerate(LS) if l.interpolate(.5,normalized=True).distance(c)<q[2]}
        else:
            i=int(tr.nearest(c));d=LS[i].distance(c);hold.add(i)
            if d>4:print('  hold: no street at',q,round(d,1))
    inside=lambda p:b[0]+15<p[:,0].min() and p[:,0].max()<b[2]-15 and b[1]+15<p[:,1].min() and p[:,1].max()<b[3]-15
    hold|={i for i,(p,_) in enumerate(P) if not inside(p) or L[own[i]][1]=='trunk'}
    new,D,off=LN.refine(P,ends,np.load(g),b[0],b[1],hold);m=np.array([np.median(np.abs(o)) for o in off]);at=np.searchsorted(own,np.arange(len(L)+1));out=[]
    g=f_('road8.npy')
    if os.path.exists(g):           # and those around the town by the picture of the whole map (around.py see)
        far={i for i,(p,_) in enumerate(P) if not inside(p) and len(p)>1};stay=set(range(len(P)))-far;P=[(new[i],hw) for i,(_,hw) in enumerate(P)];new,D,o2=LN.refine(P,ends,np.load(g,mmap_mode='r').astype('f4')/255,X0,Z0,stay);m2=np.array([np.median(np.abs(o2[i])) for i in far])
        print('around the town:',len(far),'moved more than 1 m',int((m2>1).sum()),'more than 3 m',int((m2>3).sum()),'more than 6 m',int((m2>6).sum()))
    for j,(p,*r) in enumerate(L):out.append((np.round(np.concatenate([unknot(new[i])[0 if i==at[j] else 1:] for i in range(at[j],at[j+1])]),2),*r))
    print('streets put where the picture shows them:',int((m>1).sum()),'moved more than 1 m,',int((m>3).sum()),'more than 3 m, held',len(hold));return out
def unknot(p):
    """without the points at which a street would turn back on itself"""
    p=np.asarray(p,float)
    while len(p)>2:
        d=np.diff(p,axis=0);l=np.hypot(*d.T)+1e-9;c=(d[1:]*d[:-1]).sum(1)/l[1:]/l[:-1];i=int(c.argmin())
        if c[i]>-.25:break
        p=np.delete(p,i+1,0)
    return p
def cuts(L):
    """pieces of street that the public map draws wrong go out (tracks.json)"""
    f=os.path.join(ROOT,'tools',KEY,'tracks.json')
    if not os.path.exists(f):return L
    T=json.load(open(f));out=[]
    for p,*r in L:
        l=shapely.LineString(p)
        for q in T['cut']:l=l.difference(shapely.Polygon(q))
        out+=[(np.round(shapely.get_coordinates(g),2),*r) for g in getattr(l,'geoms',[l]) if g.geom_type=='LineString' and g.length>2]
    return out
def more(L,HWC):
    """lanes the public map does not have, read from the picture (tracks.json): tied to the streets they meet"""
    f=os.path.join(ROOT,'tools',KEY,'tracks.json')
    if not os.path.exists(f):return L
    T=json.load(open(f));P=[p for p,*_ in L];n0=len(P)
    def tie(x,z,far,skip):          # the nearest point on a street; becomes a corner of it
        b=None;c=shapely.Point(x,z)
        for i,p in enumerate(P):
            if i==skip:continue
            l=shapely.LineString(p);d=l.distance(c)
            if d<far and (b is None or d<b[0]):b=(d,i,l)
        if b is None:return None
        _,i,l=b;p=P[i];d=np.hypot(*(p-[x,z]).T);e=min((0,-1),key=lambda k:d[k])
        if d[e]<b[0]+3.5:return p[e]
        s=l.project(c);at=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];j=int(np.abs(at-s).argmin())
        if abs(at[j]-s)<3:return p[j]
        q=l.interpolate(s);q=np.round([q.x,q.y],2);P[i]=np.insert(p,int(np.searchsorted(at,s)),q,axis=0);return q
    blind=set()                     # ends that lead nowhere: a fourth value 1 for the first, 2 for the last point
    for k,hw,p,*o in T['add']:
        if o:blind|={(len(P),e) for e,b in((0,1),(-1,2)) if o[0]&b}
        c=f'{k}:{hw}';HWC[c]=(k,hw);P.append(np.round(np.array(p,float),2));L.append((p,c,len(o)>1 and o[1]>0,'',False))     # a fifth value 1: one way only
    for me in range(n0,len(P)):
        for e in(0,-1):
            if (me,e) in blind:continue
            p=P[me];v=tie(*p[e],16,me)
            if v is None:continue
            p=P[me]
            if np.hypot(*(v-p[e]))<4 and len(p)>2:p[e]=v
            elif np.hypot(*(v-p[e]))>.01:P[me]=np.insert(p,0 if e==0 else len(p),v,axis=0)
    for me in range(n0,len(P)):
        for i in range(me):          # crossings in between
            x=shapely.LineString(P[me]).intersection(shapely.LineString(P[i]))
            for q in shapely.get_coordinates(x) if not x.is_empty and x.geom_type in('Point','MultiPoint') else ():
                for m in(me,i):
                    r=P[m];s=shapely.LineString(r).project(shapely.Point(q));at=np.r_[0,np.cumsum(np.hypot(*np.diff(r,axis=0).T))];j=int(np.abs(at-s).argmin())
                    if abs(at[j]-s)<.05:r[j]=np.round(q,2)
                    else:P[m]=np.insert(r,int(np.searchsorted(at,s)),np.round(q,2),axis=0)
    n={}                            # a street that ends just before one of them reaches it
    for p in P:
        for q in map(tuple,p):n[q]=n.get(q,0)+1
    for i in range(n0):
        for e in(0,-1):
            q=P[i][e]
            if n[tuple(q)]>1:continue
            d,m=min(((shapely.LineString(P[m]).distance(shapely.Point(q)),m) for m in range(n0,len(P))),default=(9,0))
            if .01<d<6:
                r=P[m];l=shapely.LineString(r);s=l.project(shapely.Point(q));at=np.r_[0,np.cumsum(np.hypot(*np.diff(r,axis=0).T))];j=int(np.abs(at-s).argmin())
                if abs(at[j]-s)<2.5:v=r[j]
                else:v=l.interpolate(s);v=np.round([v.x,v.y],2);P[m]=np.insert(r,int(np.searchsorted(at,s)),v,axis=0)
                P[i]=np.insert(P[i],0 if e==0 else len(P[i]),v,axis=0)
    print('lanes from the picture',len(P)-n0);return [(np.array(p),*q[1:]) for p,q in zip(P,L)]

def own(L,HWC):
    """the own ways of the houses around the town, found in the big picture (around.json): each begins before a house and ends at a street or at another of these ways"""
    f=os.path.join(ROOT,'tools',KEY,'around.json')
    if not os.path.exists(f) or os.environ.get('NOOWN'):return L
    P=[np.asarray(p,float) for p,*_ in L];R=[q[1:] for q in L];n0=len(P);B=np.array([(*p.min(0),*p.max(0)) for p in P]);occ={};short=0
    for hw,p in json.load(open(f))['ways']:
        p=np.array(p,float);l=shapely.LineString(p);n=int(l.length)+1;t=np.linspace(0,l.length,n+1);q=np.array([l.interpolate(v).coords[0] for v in t]);end=None
        for i,(x,z) in enumerate(q):   # where it comes upon another way it ends
            c=(int(x//2),int(z//2));near=[o for a in(-1,0,1) for b in(-1,0,1) for o in occ.get((c[0]+a,c[1]+b),())]
            if any((o[0]-x)**2+(o[1]-z)**2<1.7 for o in near):end=i;break
        if end is not None:
            if t[end]<7:short+=1;continue
            at=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];p=np.r_[p[at<t[end]-1.5],q[end:end+1]];q=q[:end+1]
        x,z=p[-1];b=None;c=shapely.Point(x,z)
        for i in np.flatnonzero((B[:,0]<x+8)&(B[:,2]>x-8)&(B[:,1]<z+8)&(B[:,3]>z-8)):
            l=shapely.LineString(P[i]);d=l.distance(c)
            if d<8 and (b is None or d<b[0]):b=(d,i,l)
        p=np.round(p,2)
        if b:
            _,i,l=b;r=P[i];s=l.project(c);at=np.r_[0,np.cumsum(np.hypot(*np.diff(r,axis=0).T))];j=int(np.abs(at-s).argmin())
            if abs(at[j]-s)<3:v=r[j]
            else:v=l.interpolate(s);v=np.round([v.x,v.y],2);P[i]=np.insert(r,int(np.searchsorted(at,s)),v,axis=0)
            if len(p)>2 and np.hypot(*(p[-1]-v))<5:p[-1]=v
            elif np.hypot(*(p[-1]-v))>.01:p=np.r_[p,[v]]
        if len(p)<2 or shapely.LineString(p).length<5:short+=1;continue
        k=f'1:{hw}';HWC[k]=(1,hw);P.append(p);R.append((k,False,'',False));B=np.r_[B,[(*p.min(0),*p.max(0))]]
        for x,z in q:occ.setdefault((int(x//2),int(z//2)),[]).append((x,z))
    print('own ways of houses',len(P)-n0,'km',round(sum(shapely.LineString(p).length for p in P[n0:])/1000,1),'left out',short);return [(np.array(p),*r) for p,r in zip(P,R)]

# ───────────────────────── download ─────────────────────────
OV='https://overturemaps-us-west-2.s3.us-west-2.amazonaws.com/';REL='2026-12-16.0'
GBA='https://s3.us-west-2.amazonaws.com/us-west-2.opendata.source.coop/tge-labs/globalbuildingatlas-lod1/'
TL=threading.local()
def S():
    if not hasattr(TL,'s'):TL.s=requests.Session()
    return TL.s
class Far(io.RawIOBase):
    def __init__(s,u,n):s.u,s.n,s.p=u,n,0
    def seekable(s):return True
    def readable(s):return True
    def tell(s):return s.p
    def seek(s,o,w=0):s.p=o if w==0 else s.p+o if w==1 else s.n+o;return s.p
    def read(s,k=-1):
        k=s.n-s.p if k<0 else k
        if not k:return b''
        for _ in range(5):
            try:r=S().get(s.u,headers={'Range':f'bytes={s.p}-{min(s.n,s.p+k)-1}'},timeout=60);r.raise_for_status();s.p+=len(r.content);return r.content
            except Exception as e:err=e
        raise err
    def readinto(s,b):d=s.read(len(b));b[:len(d)]=d;return len(d)
def rows(u,n,cols):
    import pyarrow as pa,pyarrow.parquet as pq
    h=pq.ParquetFile(pa.PythonFile(Far(u,n)));md=h.metadata;ix={md.schema.column(i).path:i for i in range(md.num_columns)};o=[]
    for r in range(md.num_row_groups):
        q=lambda c:md.row_group(r).column(ix[c]).statistics
        if q('bbox.xmin').min<=BB[2] and q('bbox.xmax').max>=BB[0] and q('bbox.ymin').min<=BB[3] and q('bbox.ymax').max>=BB[1]:
            t=h.read_row_group(r,columns=cols+['bbox']).to_pandas();o.append(t[[v['xmin']<=BB[2] and v['xmax']>=BB[0] and v['ymin']<=BB[3] and v['ymax']>=BB[1] for v in t.bbox]].drop(columns='bbox'))
    return pd.concat(o) if o else None
def overture(theme,typ,cols):
    fs=[];tok=None
    while 1:
        p={'list-type':2,'prefix':f'release/{REL}/theme={theme}/type={typ}/'}
        if tok:p['continuation-token']=tok
        x=S().get(OV,params=p,timeout=60).text;fs+=re.findall(r'<Key>([^<]+)</Key>.*?<Size>(\d+)</Size>',x);m=re.search('<NextContinuationToken>([^<]+)',x)
        if not m:break
        tok=m[1]
    with cf.ThreadPoolExecutor(14) as ex:r=[x for x in ex.map(lambda f:rows(OV+f[0],int(f[1]),cols),fs) if x is not None]
    pd.concat(r).to_pickle(f_(typ+'.pkl'));print(typ,sum(map(len,r)),flush=True)
def footprints():
    a,b=int(LON0//5*5),int(LAT0//5*5);u=GBA+'e%03d_n%02d_e%03d_n%02d.parquet'%(a,b+5,a+5,b);n=int(requests.head(u,timeout=60).headers['content-length'])
    d=rows(u,n,['source','height','geometry']);d.to_pickle(f_('gba.pkl'));print('footprints',len(d),d.source.value_counts().to_dict(),flush=True)
def terrain(Z,bb,name):
    from PIL import Image
    n=2**Z;tx=lambda l:(l+180)/360*n;ty=lambda a:(1-math.asinh(math.tan(math.radians(a)))/math.pi)/2*n
    x0,x1,y0,y1=int(tx(bb[0])),int(tx(bb[2])),int(ty(bb[3])),int(ty(bb[1]));A=np.zeros(((y1-y0+1)*256,(x1-x0+1)*256),'f4')
    def g(p):
        r=np.asarray(Image.open(io.BytesIO(S().get(f'https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{Z}/{p[0]}/{p[1]}.png',timeout=60).content)).convert('RGB'),float);return p,r[...,0]*256+r[...,1]+r[...,2]/256-32768
    with cf.ThreadPoolExecutor(10) as ex:
        for(x,y),v in ex.map(g,[(x,y) for x in range(x0,x1+1) for y in range(y0,y1+1)]):A[(y-y0)*256:(y-y0+1)*256,(x-x0)*256:(x-x0+1)*256]=v
    bad=ni.binary_dilation(A<0,iterations=6)&(A<A.max())   # holes in the data
    if (A<0).any() and Z>12:A=A[tuple(ni.distance_transform_edt(bad,return_distances=False,return_indices=True))]
    np.savez(f_(name),H=A,x0=x0,y0=y0,Z=Z);print(name,A.shape,A.min(),A.max(),flush=True)
def raster(urls,w,px,half,bands,name,near):
    import rasterio;from rasterio.vrt import WarpedVRT;from rasterio.enums import Resampling;from affine import Affine
    os.environ.update(GDAL_DISABLE_READDIR_ON_OPEN='EMPTY_DIR',CPL_VSIL_CURL_ALLOWED_EXTENSIONS='.tif',GDAL_HTTP_MAX_RETRY='4');o=np.zeros((bands,w,w),'u2')
    for u in urls:
        with rasterio.open('/vsicurl/'+u) as s,WarpedVRT(s,crs='EPSG:4326',transform=Affine(px/KX,0,LON0-half/KX,0,-px/KY,LAT0+half/KY),width=w,height=w,resampling=Resampling.nearest if near else Resampling.cubic if px<20 else Resampling.average,nodata=0) as v:a=v.read(list(range(1,bands+1)));o[a>0]=a[a>0]
    np.save(f_(name),o);print(name,(o>0).mean(),flush=True)
FAR=60000
def fetch():
    s2=lambda b:sorted({'https://esa-worldcover-s2.s3.eu-central-1.amazonaws.com/rgbnir/2021/N%02d/ESA_WorldCover_10m_2021_v200_N%02dE%03d_S2RGBNIR.tif'%(y,y,x) for y in range(int(LAT0-b/KY),int(LAT0+b/KY)+1) for x in range(int(LON0-b/KX),int(LON0+b/KX)+1)})
    wc=sorted({'https://esa-worldcover.s3.eu-central-1.amazonaws.com/v200/2021/map/ESA_WorldCover_10m_2021_v200_N%02dE%03d_Map.tif'%(y//3*3,x//3*3) for y in(int(BB[1]),int(BB[3])) for x in(int(BB[0]),int(BB[2]))})
    J=[(overture,('buildings','building',['geometry','height','num_floors','subtype','class','names'])),(overture,('transportation','segment',['geometry','subtype','class','subclass','names','access_restrictions'])),(overture,('base','water',['geometry','subtype','class','names'])),(overture,('base','land_use',['geometry','subtype','class','names'])),
       (overture,('base','infrastructure',['geometry','subtype','class','names'])),(overture,('places','place',['geometry','names'])),(overture,('divisions','division',['geometry','subtype','class','names'])),*([] if T.get('osm') else [(footprints,())]),(terrain,(15,BB,'ele.npz')),(terrain,(10,(LON0-FAR/KX*1.05,LAT0-FAR/KY*1.05,LON0+FAR/KX*1.05,LAT0+FAR/KY*1.05),'far.npz')),
       (raster,(s2(HALF),HALF//4,8,HALF,3,'s2.npy',False)),(raster,(wc,HALF//4,8,HALF,1,'wc.npy',True)),(raster,(s2(FAR),600,200,FAR,3,'s2far.npy',False))]
    def picture():
        import roofs;roofs.fetch(S,T['img'],LON0,LAT0,KX,KY,f_('img.npy'));print('picture',flush=True)
    if 'img' in T:J.append((picture,()))
    with cf.ThreadPoolExecutor(5) as ex:
        for q in[ex.submit(f,*a) for f,a in J if len(sys.argv)<4 or any(k in str(a)+f.__name__ for k in sys.argv[3:])]:q.result()

# ───────────────────────── build ─────────────────────────
nm=lambda n:(n or {}).get('primary') if n is not None else None
fixn=lambda s:T['fix'].get(s,s).replace('ھ','ه').replace('ه\u200c','ە') if s else s
def height(e,x,z):
    n=2**int(e['Z'])*256;lon=LON0+x/KX;la=np.radians(LAT0-z/KY);s=np.sin(la);return ni.map_coordinates(e['H'],[(.5-np.log((1+s)/(1-s))/(4*np.pi))*n-e['y0']*256-.5,(lon+180)/360*n-e['x0']*256-.5],order=1,mode='nearest')
big=lambda g:max(getattr(g,'geoms',[g]),key=lambda q:q.area)
def build():
    from PIL import Image
    rd=lambda n:(lambda d:(d.reset_index(drop=True),(flat if n=='gba' else proj)(shapely.from_wkb(d.geometry.values))))(pd.read_pickle(f_(n+'.pkl')))
    sg,sG=rd('segment');wa,wG=rd('water');lu,lG=rd('land_use');inf,iG=rd('infrastructure');bd,bG=rd('building')
    if T.get('osm'):
        k=[i for i,g in enumerate(bG) if 'Polygon' in g.geom_type and g.area>14];gb=bd.iloc[k].reset_index(drop=True);gG=np.array([big(g) for g in bG[k]])
        # no heights on the map: most houses have one storey, a good part of them two
        c_=shapely.centroid(gG);ha=np.modf(np.abs(np.sin(shapely.get_x(c_)*12.9898+shapely.get_y(c_)*78.233)*43758.5453))[0];fn=pd.to_numeric(gb.num_floors,errors='coerce').values;gb['height']=np.where(fn>0,fn*3.1-.3,np.where(ha<.36,5.6,3.2))
    else:gb,gG=rd('gba')
    sG=lanes(sg,sG);gG=np.array([affinity.translate(g,*T.get('foot',(0,0))) for g in gG]);box=shapely.Polygon(T['clip']) if 'clip' in T else shapely.box(X0+4,Z0+4,X0+W*C-4,Z0+H*C-4)
    # ground
    e=np.load(f_('ele.npz'));gx,gz=np.meshgrid(X0+(np.arange(W)+.5)*C,Z0+(np.arange(H)+.5)*C);B=ni.gaussian_filter(height(e,gx,gz),2.6);OFF=float(ni.map_coordinates(B,[[H/2],[W/2]])[0])-42;B-=OFF
    if os.path.exists(f_('ground.npy')):B=np.load(f_('ground.npy'));OFF=0.   # tools/khurmal/join.py
    samp=lambda A,x,z:ni.map_coordinates(A,[(np.asarray(z)-Z0)/C-.5,(np.asarray(x)-X0)/C-.5],order=1,mode='nearest')
    # where people live
    res=[(fixn(nm(r['names'])),g) for (_,r),g in zip(lu.iterrows(),lG) if r['class']=='residential'];home=[g for n,g in res if n==T['n']]
    # no outline of the town on the map: where the houses stand
    home=big(home[0]) if home else big(shapely.union_all([g.centroid.buffer(45) for g in gG if box.contains(g.centroid)]).buffer(-30).simplify(3));UR=shapely.union_all([g for _,g in res]+[home])
    LU=lambda c:[(fixn(nm(r['names'])),big(g)) for (_,r),g in zip(lu.iterrows(),lG) if r['class']==c and g.intersects(box)]
    parks,pitch,orch=LU('park'),LU('pitch'),LU('orchard')+LU('plant_nursery')
    # streams
    st=[]
    for (_,r),g in zip(wa.iterrows(),wG):
        if r['class'] in('stream','river') and 'Line' in g.geom_type:
            q=g.intersection(box)
            for l in getattr(shapely.line_merge(q) if q.geom_type=='MultiLineString' else q,'geoms',[q]):
                if l.geom_type=='LineString' and l.length>60:st.append((l,6 if r['class']=='river' else 2.4))
    RP=[]
    for l,hw in st:
        m=max(4,int(l.length/12));p=shapely.get_coordinates(shapely.line_interpolate_point(l,np.linspace(0,l.length,m+1)));h=samp(B,p[:,0],p[:,1])
        if h[0]<h[-1]:p,h=p[::-1],h[::-1]
        h=ni.gaussian_filter1d(np.minimum.accumulate(h),5,mode='nearest')-1.9;RP.append((p,h,hw))
    rv=np.concatenate([p for p,_,_ in RP]);rh=np.concatenate([h for _,h,_ in RP]);rw=np.concatenate([np.full(len(p),w) for p,_,w in RP]);KR=cKDTree(rv)
    # streets: shared points become junctions
    HWC={'trunk':(4,3.7 if FIT else 4.5),'motorway':(4,4.5),'primary':(3,4.3),'secondary':(3,4.3),'tertiary':(3,4),'residential':(2,3.1),'unclassified':(2,3.1),'living_street':(2,2.8),'service':(1,2.7),'unknown':(1,2.7),'track':(1,2.2)}
    L=[];foot=[]
    for (_,r),g in zip(sg.iterrows(),sG):
        c=r['class'];q=g.intersection(box)
        for l in getattr(q,'geoms',[q]):
            if l.geom_type!='LineString' or l.length<2:continue
            if c in HWC:L.append((np.round(shapely.get_coordinates(l),2),c,'backward' in str(r.access_restrictions) and 'denied' in str(r.access_restrictions),fixn(nm(r['names'])),str(r.subclass)=='link'))
            elif str(r.subclass)!='crosswalk':foot.append(l)
    L=own(more(settle(cuts(L),HWC),HWC),HWC)
    cnt={}
    for p,*_ in L:
        for i,v in enumerate(map(tuple,p)):cnt[v]=cnt.get(v,0)+(2 if i in(0,len(p)-1) else 1)
    E=[]
    for p,c,one,n,lk in L:
        a=0
        for i in range(1,len(p)):
            if i==len(p)-1 or cnt[tuple(p[i])]>1:E.append([tuple(p[a]),tuple(p[i]),p[a:i+1],c,one,n,lk]);a=i
    # weld nodes closer than 3 m, join pieces of the same street
    ln=lambda P:float(np.hypot(*np.diff(P,axis=0).T).sum())
    pts=np.array(sorted({q for e_ in E for q in e_[:2]}));par=list(range(len(pts)))
    def root(i):
        while par[i]!=i:i=par[i]
        return i
    for a,b in cKDTree(pts).query_pairs(3):par[root(a)]=root(b)
    ix={tuple(p):root(i) for i,p in enumerate(pts)};E=[[ix[e_[0]],ix[e_[1]],np.r_[[pts[ix[e_[0]]]],e_[2][1:-1],[pts[ix[e_[1]]]]],*e_[3:]] for e_ in E];E=[e_ for e_ in E if e_[0]!=e_[1] or ln(e_[2])>30]
    while 1:
        D={}
        for i,e_ in enumerate(E):
            for q in e_[:2]:D.setdefault(q,[]).append(i)
        dead=set();new=[]
        for q,l in D.items():
            if len(l)!=2 or l[0]==l[1] or dead&set(l):continue
            a,b=E[l[0]],E[l[1]]
            if a[3]!=b[3] or a[4]!=b[4]:continue
            if a[4]:
                if a[0]==q:a,b=b,a
                if a[1]!=q or b[0]!=q:continue
            p=a[2] if a[1]==q else a[2][::-1];s=b[2] if b[0]==q else b[2][::-1];u=a[0] if a[1]==q else a[1];v=b[1] if b[0]==q else b[0]
            if u==v:continue
            dead|=set(l);new.append([u,v,np.r_[p,s[1:]],a[3],a[4],a[5] or b[5],a[6] and b[6]])
        if not new:break
        E=[e_ for i,e_ in enumerate(E) if i not in dead]+new
    # one connected network
    par={}
    def f(x):
        while par.setdefault(x,x)!=x:x=par[x]
        return x
    for e_ in E:par[f(e_[0])]=f(e_[1])
    TL_={}
    for e_ in E:TL_[f(e_[0])]=TL_.get(f(e_[0]),0)+ln(e_[2])
    top=max(TL_,key=TL_.get);rim=set()
    if 'clip' in T:   # pieces that go on in the squares of Sirwan and Halabja belong to the network as well
        rb=box.exterior;rim={f(q) for e_ in E for q,p_ in((e_[0],e_[2][0]),(e_[1],e_[2][-1])) if rb.distance(shapely.Point(p_))<1}
    E=[e_ for e_ in E if f(e_[0])==top or f(e_[0]) in rim and TL_[f(e_[0])]>120];print('street km',round(TL_[top]/1000,1),'dropped km',round((sum(TL_.values())-TL_[top])/1000,1))
    # how wide each street really is: half the distance between the houses on its two sides
    tree=shapely.STRtree(gG);out=[]
    for a,b,P,c,one,n,lk in E:
        k,hw=HWC[c];l=shapely.LineString(P)
        if c in('residential','tertiary') and not one:
            d=[]
            for s in np.arange(6,l.length-5,9):
                v=l.interpolate(s);near=tree.query(v.buffer(14));d+=[min([gG[j].distance(v) for j in near],default=99)]
            d=[v for v in d if v<14]
            if len(d)>2:hw=float(np.clip(np.median(d)-1.1,2.3 if k<3 else 3.6,3.6 if k<3 else 4.6))
        if one and k==3:hw=3.6
        if lk:hw=min(hw,3.2)
        s=np.r_[0,np.cumsum(np.hypot(*np.diff(P,axis=0).T))];n1=max(4,int(s[-1]/2));t=np.linspace(0,s[-1],n1+1);Q=np.c_[np.interp(t,s,P[:,0]),np.interp(t,s,P[:,1])];lin=Q[0]+(Q[-1]-Q[0])*(t/s[-1])[:,None];D_=Q-lin;D_=np.r_[-D_[1:][::-1],D_,-D_[:-1][::-1]];Q=lin+ni.gaussian_filter1d(D_,min(1.6 if k<3 else 2.6,n1/6),axis=0)[n1:2*n1+1]
        s=np.r_[0,np.cumsum(np.hypot(*np.diff(Q,axis=0).T))];n2=max(2,round(s[-1]/7));t=np.linspace(0,s[-1],n2+1);out.append([a,b,np.c_[np.interp(t,s,Q[:,0]),np.interp(t,s,Q[:,1])],k,round(hw,2),1 if one else 0,n or ''])
    ids={q:i for i,q in enumerate(sorted({q for e_ in out for q in e_[:2]}))};NP=np.array([pts[q] for q in ids]);out=[[ids[a],ids[b],*r] for a,b,*r in out]
    # heights
    idx=[];c_=len(NP)
    for e_ in out:m=len(e_[2]);idx.append(np.r_[e_[0],np.arange(c_,c_+m-2),e_[1]].astype(int));c_+=m-2
    XY=np.zeros((c_,2))
    for e_,i in zip(out,idx):XY[i]=e_[2]
    dist,j=KR.query(XY);brg=dist<rw[j]+4;tgt=samp(B,XY[:,0],XY[:,1]);need=np.where(brg,rh[j]+2.3,-99);wt=np.where(brg,30,1.);tgt=np.where(brg,np.maximum(need,tgt),tgt)
    rows_,cols,val=[],[],[];q0=0
    for i in idx:m=len(i)-2;q=np.arange(m)+q0;rows_+=[q]*3;cols+=[i[:-2],i[1:-1],i[2:]];val+=[np.ones(m),-2*np.ones(m),np.ones(m)];q0+=m
    D2=sp.csr_matrix((np.concatenate(val),(np.concatenate(rows_),np.concatenate(cols))),shape=(q0,c_));hh=np.maximum(spsolve((sp.diags(wt)+40*(D2.T@D2)).tocsc(),wt*tgt),need)
    print('nodes',len(NP),'streets',len(out),'km',round(sum(ln(e_[2]) for e_ in out)/1000,1),'bridge points',int(brg.sum()))
    # crossings
    EL=np.array([shapely.LineString(e_[2]) for e_ in out]);ET=shapely.STRtree(EL);cross=[]
    for (_,r),g in zip(inf.iterrows(),iG):
        if r['class']=='crossing' and g.intersects(box):
            i=int(ET.nearest(g));s=EL[i].project(g)
            if EL[i].distance(g)<4 and out[i][3]>2:cross.append([i,round(float(np.clip(s,2.2,max(2.2,EL[i].length-2.2))),1)])
    # ── houses
    side=lambda e_:2.3 if e_[4]>3.9 or e_[5] else 1. if e_[4]>2.7 else .35
    ST=shapely.union_all([l.buffer(e_[4]+side(e_),cap_style='flat') for l,e_ in zip(EL,out)]);main=shapely.union_all([l.buffer(e_[4]+side(e_)+1.5,cap_style='flat') for l,e_ in zip(EL,out) if e_[3]>2]);shapely.prepare(ST)
    pk=[(fixn(nm(r['names'])),g) for (_,r),g in zip(inf.iterrows(),iG) if r['class']=='parking' and g.intersects(box)]
    mos=[g.centroid for (_,r),g in zip(bd.iterrows(),bG) if r.subtype=='religious']
    river=shapely.union_all([l.buffer(w+5) for l,w in st]);busy=shapely.union_all([g for _,g in parks+pitch if g.area<9000]+[g.centroid.buffer(17) if g.area<250 else g for _,g in pk]+[m.buffer(16) for m in mos]+[river])
    A=shapely.area(gG);mr=shapely.minimum_rotated_rectangle(gG) if hasattr(shapely,'minimum_rotated_rectangle') else shapely.oriented_envelope(gG);hs=gb.height.values.astype(float)
    def dims(r):
        p=shapely.get_coordinates(r)
        if len(p)<4:return 0,0,0
        a,b=p[1]-p[0],p[2]-p[1];la,lb=np.hypot(*a),np.hypot(*b);v=a if la>=lb else b;return max(la,lb),min(la,lb),math.atan2(v[1],v[0])
    fl=lambda h:T['floors'] if T.get('floors') else 1 if h<3.5 else 2 if h<6.2 else 3 if h<9.2 else 4
    HOU=[];used=[];rng=np.random.default_rng(7)
    # record: x z angle | plot w,d (0 = none) | house w,d and its shift towards the street | floors | kind 0 house 1 shops 2 large | street side is +local z
    # last: the house's shift sideways inside its plot, which leaves a passage to the yard behind
    def put(x,z,ang,pw,pd_,w,d,dz,f,k,dx=0):HOU.append([round(float(v),q) for v,q in((x,1),(z,1),(ang,3),(pw,1),(pd_,1),(w,1),(d,1),(dz,1))]+[int(f),k,round(float(dx),1)])
    rect=lambda x,z,w,d,ang:affinity.translate(affinity.rotate(shapely.box(-w/2,-d/2,w/2,d/2),ang,origin=(0,0),use_radians=True),x,z)
    # (angle here turns x towards z, the way atan2(dz,dx) does)
    def front(x,z,ang):
        """turn so that local +z points at the closest street"""
        l=EL[int(ET.nearest(shapely.Point(x,z)))];q=l.interpolate(l.project(shapely.Point(x,z)));vx,vz=q.x-x,q.y-z;b=[(vx*-math.sin(a)+vz*math.cos(a),a) for a in(ang,ang+math.pi/2,ang+math.pi,ang-math.pi/2)];return max(b)[1]
    for i in(np.where(A>480)[0] if T.get('large') else []):
        a,b,t=dims(mr[i])
        if not b or A[i]/(a*b)<.68 or a/b>2.4 or not home.buffer(150).contains(gG[i].centroid):continue
        c=mr[i].centroid;t=front(c.x,c.y,t);k=math.sqrt(A[i]/(a*b));sw=abs(math.sin(t-dims(mr[i])[2]))>.7;w,d=(b*k,a*k) if sw else (a*k,b*k)
        for _ in range(8):
            r=rect(c.x,c.y,w,d,t)
            if r.intersection(ST).area<2:break
            w*=.93;d*=.93
        else:continue
        put(c.x,c.y,t,0,0,w,d,0,max(1,min(3,fl(hs[i]))),2);used.append(r.buffer(3))
    nb=len(HOU);BUSY=shapely.union_all([busy]+used)
    TW=T.get('plot',12.)
    seen=shapely.Polygon()
    if 'img' in T:
        import roofs
        ib=T['img']['box'];S_,D_=roofs.score(np.load(f_('img.npy')),[g for g in gG if g.intersects(shapely.box(*ib))],[(l,e_[4]+.3) for l,e_ in zip(EL,out) if l.intersects(shapely.box(*ib))],ib[0],ib[1]);RF=roofs.Roofs(S_,D_,ib[0]+.2,ib[1]+.2);seen=shapely.box(ib[0]+8,ib[1]+8,ib[2]-8,ib[3]-8);roof=[]
        def street(x,z):
            """distance to the edge of the nearest street, and its class"""
            q=shapely.Point(x,z);return min(((EL[j].distance(q)-out[j][4]-side(out[j])-(1.5 if out[j][3]>2 else 0),out[j][3]) for j in ET.query(q.buffer(30))),default=(99,1))
        IM_=ni.gaussian_filter(np.load(f_('img.npy')).mean(2).astype('f4'),1);gB=np.array([g.buffer(1.2) for g in gG]);at=lambda x,z:ni.map_coordinates(IM_,[(np.asarray(z)-RF.z0)/.4,(np.asarray(x)-RF.x0)/.4],order=1,mode='nearest')
        def real(t,h):
            """pale ground looks like a roof: ask for a public footprint there, or for the shadow that only a building throws (the sun is in the south)"""
            g=affinity.rotate(shapely.box(h[0],h[2],h[1],h[3]),t,origin=(0,0),use_radians=True);cov=sum(gB[j].intersection(g).area for j in tree.query(g.buffer(2)))/g.area
            if cov>.3:return True
            c=g.centroid
            if min((EL[j].distance(g)-out[j][4] for j in ET.query(g.buffer(9)) if out[j][3]>2),default=99)<7:return False
            q=shapely.get_coordinates(g.exterior)[:-1];b=[]
            for a_,b_ in zip(q,np.roll(q,-1,0)):
                m=(a_+b_)/2;n=m-[c.x,c.y];n/=np.hypot(*n)
                if n[1]<-.3:k=np.linspace(.15,.85,8)[:,None];e=a_+(b_-a_)*k;b.append(min(at(*(e+n*d).T).mean() for d in(1.5,2.5)))
            return bool(b) and at([c.x],[c.y])[0]-min(b)>(35 if cov<.1 else 22)
        wait=[]
        def house(t,h,plot=None,late=False):
            if not real(t,h):
                # half of a wider building: no shadow of its own, but it leans on a roof that is certain
                g=affinity.rotate(shapely.box(h[0],h[2],h[1],h[3]),t,origin=(0,0),use_radians=True)
                if not late:wait.append((t,h,plot));return
                if min(h[1]-h[0],h[3]-h[2])<7.4 or not any(o.distance(g)<1.3 and o.buffer(1.3).intersection(g).area>6.5 and abs(at([o.centroid.x],[o.centroid.y])[0]-at([g.centroid.x],[g.centroid.y])[0])<26 for o in roof):return
                if any(o.intersection(g).area>2 for o in roof):return
            """h: roof, plot: its walls, both (u0,u1,v0,v1) in the frame turned by t"""
            p_=plot or h;uc,vc,hu,hv=(p_[0]+p_[1])/2,(p_[2]+p_[3])/2,(h[0]+h[1])/2,(h[2]+h[3])/2;W_=lambda u,v:(u*math.cos(t)-v*math.sin(t),u*math.sin(t)+v*math.cos(t));B_=[]
            for a,u,v in((0,uc,p_[3]),(math.pi,uc,p_[2]),(-math.pi/2,p_[1],vc),(math.pi/2,p_[0],vc)):
                d_,k_=street(*W_(u,v));B_.append((d_,a,k_))
            d_,a,k_=min(B_,key=lambda b:b[0]-(8 if b[2]>2 and b[0]<9 else 0));sw=abs(math.sin(a))>.5;w,d=h[1]-h[0]-.1,h[3]-h[2]-.1;pw,pd_=p_[1]-p_[0],p_[3]-p_[2]
            if sw:w,d,pw,pd_=d,w,pd_,pw
            du,dv=hu-uc,hv-vc;dx,dz=du*math.cos(a)+dv*math.sin(a),-du*math.sin(a)+dv*math.cos(a);x,z=W_(uc,vc);gap=pd_/2-dz-d/2
            put(x,z,t+a,pw if plot else 0,pd_ if plot else 0,w,d,dz,T.get('floors',1),1 if k_>2 and d_<9 and gap<4 and w>3.4 else 0,dx)
            hr=affinity.rotate(shapely.box(h[0],h[2],h[1],h[3]),t,origin=(0,0),use_radians=True);roof.append(hr);used.append(affinity.rotate(shapely.box(p_[0],p_[2],p_[1],p_[3]),t,origin=(0,0),use_radians=True) if plot else hr)
        home2=shapely.union_all([home.buffer(6)]+[g.centroid.buffer(24) for g in gG if seen.contains(g.centroid)]).buffer(6).buffer(-6)
        for blk in shapely.make_valid(home2.intersection(seen).difference(ST).difference(BUSY)).geoms:
            if blk.geom_type!='Polygon' or blk.area<90 or blk.area>40000:continue
            blk=blk.buffer(-.1)
            if blk.is_empty:continue
            blk=big(blk);p=shapely.get_coordinates(blk.simplify(1.5).exterior);v=np.diff(p,axis=0);l=np.hypot(*v.T)
            if len(l)<3:continue
            o=np.arctan2(v[:,1],v[:,0]);t=.5*math.atan2((l*l*np.sin(4*o)).sum(),(l*l*np.cos(4*o)).sum())/2;tm=dims(blk.minimum_rotated_rectangle)[2];t=min((t+k*math.pi/2 for k in range(-4,5)),key=lambda q:abs(math.sin(q-tm)))
            for c in roofs.block(RF,blk,t):
                if c[4]:house(t,c[4],c[:4] if c[5]>.93 else None)
        for _ in range(2):
            for q in wait[:]:
                n_=len(HOU);house(*q,late=True)
                if len(HOU)>n_:wait.remove(q)
        nr_=len(HOU)
        # roofs that are left: off the plots, on open ground, or a second house on a plot
        X_,Z_=np.meshgrid(np.arange(S_.shape[1])*.4+RF.x0,np.arange(S_.shape[0])*.4+RF.z0);free=S_.copy();free[~shapely.contains_xy(seen,X_,Z_)]=-1
        from PIL import Image as Im,ImageDraw as Dr
        M_=Im.new('L',free.shape[::-1]);dr=Dr.Draw(M_);px=lambda g:[((x-RF.x0)/.4,(z-RF.z0)/.4) for x,z in g.exterior.coords]
        for g in roof:dr.polygon(px(g.buffer(.4,join_style='mitre')),fill=1)
        for l,e_ in zip(EL,out):
            if l.intersects(seen):dr.polygon(px(l.buffer(e_[4]+side(e_)+.3,cap_style='flat')),fill=1) if l.length<400 and not l.is_ring else None
        for g in getattr(BUSY,'geoms',[BUSY]):
            if g.intersects(seen):dr.polygon(px(g),fill=1)
        free[np.asarray(M_)>0]=-1;lab,n_=ni.label(ni.uniform_filter(free,3)>.12);UT_=shapely.STRtree(roof);nroof=len(roof)
        for i,q in enumerate(ni.find_objects(lab)):
            if (lab[q]==i+1).sum()*.16<30:continue
            zz,xx=np.nonzero(lab[q]==i+1);cx,cz=RF.x0+.4*(q[1].start+xx.mean()),RF.z0+.4*(q[0].start+zz.mean());l=EL[int(ET.nearest(shapely.Point(cx,cz)))];s=l.project(shapely.Point(cx,cz));a_,b_=l.interpolate(max(0,s-3)),l.interpolate(min(l.length,s+3));t=math.atan2(b_.y-a_.y,b_.x-a_.x)
            X,Z=q[1].start*.4+xx*.4+RF.x0,q[0].start*.4+zz*.4+RF.z0;U,V=X*math.cos(t)+Z*math.sin(t),-X*math.sin(t)+Z*math.cos(t);u=np.arange(U.min()-1,U.max()+1,.4);v=np.arange(V.min()-1,V.max()+1,.4)
            if len(u)*len(v)>90000:continue
            G_=RF.grid(free,u,v,t,-1)
            for _ in range(12):
                b_=roofs.best(G_-.05,13,39,13,44)
                if b_[0]<=0 or (b_[2]-b_[1])*(b_[4]-b_[3])*.16<26 or G_[b_[1]:b_[2],b_[3]:b_[4]].mean()<.2:break
                G_[b_[1]:b_[2],b_[3]:b_[4]]=-1;h=(u[0]+b_[3]*.4,u[0]+b_[4]*.4,v[0]+b_[1]*.4,v[0]+b_[2]*.4);g=affinity.rotate(shapely.box(h[0]+.2,h[2]+.2,h[1]-.2,h[3]-.2),t,origin=(0,0),use_radians=True)
                if ST.intersects(g) or any(roof[j].intersection(g).area>2 for j in UT_.query(g)) or any(o.intersection(g).area>2 for o in roof[nroof:]):continue
                house(t,h)
        # gardens: how green the ground is (one byte for 2 m), and every dark crown that stands on it
        I_=np.load(f_('img.npy')).astype('f4');gi=2*I_[...,1]-I_[...,0]-I_[...,2];lm_=I_.mean(2);gs_=ni.gaussian_filter(gi,2.2);k5=lambda a:a[:a.shape[0]//5*5,:a.shape[1]//5*5].reshape(a.shape[0]//5,5,a.shape[1]//5,5).mean((1,3))
        GREEN=(np.clip((k5(gs_)-9)/24,0,1)*255).astype('u1');l1=ni.gaussian_filter(lm_,2.);dip=ni.gaussian_filter(lm_,9)-l1
        M_=Im.new('L',free.shape[::-1]);dr=Dr.Draw(M_)
        for g in roof:dr.polygon(px(g.buffer(1.1,join_style='mitre')),fill=1)
        for l,e_ in zip(EL,out):
            if l.intersects(seen):dr.line([((x-RF.x0)/.4,(z-RF.z0)/.4) for x,z in l.coords],fill=1,width=int(2*(e_[4]+1.1)/.4))
        for g in getattr(BUSY,'geoms',[BUSY]):
            if g.intersects(seen):dr.polygon(px(g),fill=1)
        ok_=(np.asarray(M_)==0)&(gs_>8)&(l1<118)&(dip>5.5)&(l1<=ni.minimum_filter(l1,11));zz,xx=np.nonzero(ok_);TREES=[]
        for a_,b_ in zip(xx,zz):
            x,z=RF.x0+a_*.4,RF.z0+b_*.4
            if seen.contains(shapely.Point(x,z)) and (dip[b_,a_]>8 or UR.contains(shapely.Point(x,z))):TREES.append([round(x),round(z),int(np.clip(45+dip[b_,a_]*2.2+rng.uniform(-10,10),45,100))])
        print('green',round(GREEN.mean()/255,2),'trees',len(TREES))
        used.append(seen);print('from the picture: on plots',nr_-nb,'loose',len(HOU)-nr_)
    bl=shapely.make_valid(home.buffer(6).difference(seen).difference(ST).difference(BUSY));
    for blk in getattr(bl,'geoms',[bl]):
        if blk.geom_type!='Polygon' or blk.area<90 or blk.area>26000:continue
        blk=blk.buffer(-.1);
        if blk.is_empty:continue
        blk=big(blk);p=shapely.get_coordinates(blk.simplify(1.5).exterior);v=np.diff(p,axis=0);l=np.hypot(*v.T)
        if len(l)<3:continue
        o=np.arctan2(v[:,1],v[:,0]);t=.5*math.atan2((l*l*np.sin(4*o)).sum()/1,(l*l*np.cos(4*o)).sum())/2;m0=blk.minimum_rotated_rectangle;a,b,tm=dims(m0)
        t=min((t+k*math.pi/2 for k in range(-4,5)),key=lambda q:abs(math.sin(q-tm)))
        R_=affinity.rotate(blk,-t,origin=(0,0),use_radians=True);u0,v0,u1,v1=R_.bounds;vs,us=v1-v0,u1-u0
        nr=max(1,round(vs/17.5));dp=vs/nr;shapely.prepare(R_);gi=tree.query(blk);G_=[(affinity.rotate(gG[i],-t,origin=(0,0),use_radians=True).buffer(0),hs[i]) for i in gi]
        ct,s_=math.cos(t),math.sin(t);M=affinity.rotate(main,-t,origin=(0,0),use_radians=True) if blk.distance(main)<3 else None
        for r in range(nr):
            va,vb=v0+r*dp,v0+(r+1)*dp
            strip=R_.intersection(shapely.box(u0-1,va+.3*dp,u1+1,va+.7*dp))
            if strip.is_empty:continue
            ua,_,ub,_=strip.bounds;nc=max(1,round((ub-ua)/TW));wp=(ub-ua)/nc
            for q in range(nc):
                a,b=ua+q*wp,ua+(q+1)*wp;cell=shapely.box(a+.05,va+.05,b-.05,vb-.05);inn=R_.intersection(cell)
                if inn.area<cell.area*.55 or wp<6:continue
                va2,vb2=va,vb
                if inn.area<cell.area*.93:
                    # shrink a slanted plot until it fits the block
                    ok=False
                    for sh in np.arange(0,.5,.06):
                        for lo,hi in((sh,0),(0,sh),(sh/2,sh/2)):
                            c2=shapely.box(a+.3,va+lo*dp,b-.3,vb-hi*dp)
                            if R_.intersection(c2).area>c2.area*.94:ok=True;break
                        if ok:break
                    if not ok:continue
                    va2,vb2=va+lo*dp,vb-hi*dp
                cell=shapely.box(a,va2,b,vb2);ev=[(g.intersection(cell),h) for g,h in G_ if g.intersects(cell)];ea=sum(g.area for g,_ in ev);w,d=b-a,vb2-va2
                if d<7.5 or ea<cell.area*.1 and ea<22:continue
                hh_=sum(g.area*h for g,h in ev)/ea;ec=sum(g.area*g.centroid.y for g,_ in ev if not g.is_empty)/ea;uc,vc=(a+b)/2,(va2+vb2)/2
                # which side is the street?
                f1=1 if (r==nr-1 and nr>1) else -1 if (r==0 and nr>1) else 0;sh=0;turn=0;P0=(uc*ct-vc*s_,uc*s_+vc*ct)
                if f1==0:
                    dn=[EL[int(ET.nearest(shapely.Point(*x)))].distance(shapely.Point(*x)) for x in[(uc*ct-(vc+k*d/2)*s_,uc*s_+(vc+k*d/2)*ct) for k in(1,-1)]];f1=1 if dn[0]<=dn[1] else -1
                if M is not None:
                    if M.intersects(shapely.box(a+2,vb2-1,b-2,vb2+1.5)):f1,sh=1,1
                    elif M.intersects(shapely.box(a+2,va2-1.5,b-2,va2+1)):f1,sh=-1,1
                    elif M.intersects(shapely.box(b-1,va2+2,b+1.5,vb2-2)):turn,sh=1,1
                    elif M.intersects(shapely.box(a-1.5,va2+2,a+1,vb2-2)):turn,sh=-1,1
                if turn:ang=t-turn*math.pi/2;w,d=d,w;ce=0
                else:ang=t if f1>0 else t+math.pi;ce=(ec-vc)*f1
                if sh:hd=float(np.clip(ea/w*1.1,7,d));put(*P0,ang,w,d,w-.1,hd,(d-hd)/2,max(1,fl(hh_)),1)
                else:
                    # as much house as the footprint shows; the rest of the plot is yard, on one side and in front or behind
                    wide=min(1,ea/(w*d*.62));gap=float(np.clip((1-wide)*w*.45+rng.uniform(.9,2.1),1.1,w*.36)) if w>8.5 else 0.;ww=w-.3-gap;hd=float(np.clip(ea/ww*1.12,min(7.5,d-3),min(d-3.4,14))) if d>11 else max(5.5,d-3);dz=(d-hd)/2*(1 if ce>1.2 else -1)
                    if dz<0:dz+=rng.uniform(.2,.9)
                    put(*P0,ang,w,d,ww,hd,dz,fl(hh_),0,(gap/2)*(1 if (q+r)%2 else -1))
                used.append(rect(*P0,b-a,vb2-va2,t))
    np_=len(HOU)-nb
    # footprints that stand outside those rows
    UT=shapely.STRtree(used);
    for i in range(len(gG)):
        g=gG[i];c=g.centroid
        if A[i]<24 or not box.contains(c) or busy.intersects(c):continue
        left=g.difference(shapely.union_all([used[j] for j in UT.query(g)])) if len(UT.query(g)) else g
        if left.is_empty or left.area<max(24,A[i]*.6):continue
        left=big(left);c=left.centroid;a,b,t=dims(left.minimum_rotated_rectangle)
        if b<2.5:continue
        l=EL[int(ET.nearest(c))]
        if l.distance(c)<30:
            s=l.project(c);p,q=l.interpolate(max(0,s-2)),l.interpolate(min(l.length,s+2));ts=math.atan2(q.y-p.y,q.x-p.x);t=min((ts+k*math.pi/2 for k in range(-3,4)),key=lambda q:abs(math.sin(q-t)))
        k=math.sqrt(left.area/(a*b));w,d=max(5,a*k*1.08),max(4.6,b*k*1.12);n=max(1,round(w/14)) if w>19 else 1;m=max(1,round(d/14)) if d>19 else 1
        for q in range(n*m):
            u,v=(q%n+.5)*w/n-w/2,(q//n+.5)*d/m-d/2;x,z=c.x+u*math.cos(t)-v*math.sin(t),c.y+u*math.sin(t)+v*math.cos(t);ang=front(x,z,t);sw=abs(math.sin(ang-t))>.7;ww,dd=w/n-(1.6 if n>1 else .1),d/m-(2.2 if m>1 else 0);ok=False
            for _ in range(7):
                r=rect(x,z,ww,dd,t)
                if not ST.intersects(r) and not any(o.intersection(r).area>1.5 for o in[used[j] for j in UT.query(r)]+used[len(UT.geometries):]):ok=True;break
                ww*=.9;dd*=.9
            if not ok or ww*dd<18:continue
            put(x,z,ang,0,0,dd if sw else ww,ww if sw else dd,0,fl(hs[i]) if ww*dd>60 else 1,0);used.append(r)
    print('large',nb,'in rows',np_,'single',len(HOU)-nb-np_)
    # ── files
    os.makedirs(OUT,exist_ok=True);lakes=[]
    if 'img' in T:Image.fromarray(GREEN).save(OUT+'/green.jpg',quality=72)
    for (_,r),g in zip(wa.iterrows(),wG):
        if 'Polygon' in g.geom_type and 30<g.area<60000 and box.contains(g):
            q=big(g);
            if ST.intersects(q) or any(np.hypot(l_['c'][0]-q.centroid.x,l_['c'][1]-q.centroid.y)<12 for l_ in lakes):continue
            p=np.array(q.simplify(.8).exterior.coords)[:-1];lakes.append(dict(c=(q.centroid.x,q.centroid.y),h=round(float(samp(B,p[:,0],p[:,1]).max())+.5,2),r=[[round(float(v),1) for v in t] for t in p],i=[]))
    for l_ in lakes:del l_['c']
    q=np.round(B/.05).astype('i4');np.diff(np.c_[np.zeros(H,'i4'),q],axis=1).astype('<i2').tofile(OUT+'/h.bin')
    wc=np.load(f_('wc.npy'))[0];h4=lambda a:a.reshape(W//2,4,W//2,4).mean((1,3));cv=np.stack([h4((wc==10)+.35*(wc==20)),h4(wc==50),h4(wc==40)],-1);(np.round(np.clip(cv,0,1)*15)*17).astype('u1').tofile(OUT+'/cover.bin')
    srgb=lambda s:(np.where(s<.0031308,s*12.92,1.055*np.clip(s,1e-6,1)**(1/2.4)-.055)*255).clip(0,255).astype('u1')
    Image.fromarray(srgb(np.clip(np.load(f_('s2.npy')).transpose(1,2,0)/1e4*1.05,0,1))).save(OUT+'/sat.jpg',quality=86)
    np.concatenate([np.c_[e_[2],hh[i],brg[i]] for e_,i in zip(out,idx)]).astype('<f4').tofile(OUT+'/roads.bin');np.concatenate([np.c_[p,h] for p,h,_ in RP]).astype('<f4').tofile(OUT+'/rivers.bin')
    # mountains around: 256 directions × 30 rings, height and colour
    fe=np.load(f_('far.npz'));ra=3700*(FAR*.98/3700)**(np.arange(30)/29);az=np.arange(256)/256*2*np.pi;fx,fz=np.sin(az)[:,None]*ra,-np.cos(az)[:,None]*ra;fh=height(fe,fx,fz)-OFF;s2=np.load(f_('s2far.npy'))/1e4;col=np.stack([ni.map_coordinates(ni.gaussian_filter(c,1),[(fz+FAR)/200-.5,(fx+FAR)/200-.5],order=1,mode='nearest') for c in s2],-1)
    fh[:,0]=samp(B,fx[:,0],fz[:,0])-4;open(OUT+'/far.bin','wb').write(fh.astype('<i2').tobytes()+srgb(col).tobytes())
    # places
    rl=lambda g,n=1:[[round(float(v),n) for v in p] for p in np.array(big(g).simplify(.6).exterior.coords)[:-1]];KN=cKDTree(np.concatenate([e_[2] for e_ in out]));PT=np.concatenate([e_[2] for e_ in out]);PL=[]
    def place(n,g,rank,rad,kind=''):
        c=g.centroid;p=PT[KN.query([c.x,c.y])[1]]
        if n and np.hypot(p[0]-c.x,p[1]-c.y)<400 and all(n!=q[0] for q in PL):PL.append([n,round(float(p[0]),1),round(float(p[1]),1),rank,round(rad),kind,round(c.x,1),round(c.y,1)])
    place(T['n'],shapely.Point(*T['center']),3,math.sqrt(home.area/math.pi)*1.25)
    for n,g in res:
        if n!=T['n'] and g.area>9000 and box.contains(g):place(n,g,1,math.sqrt(g.area/math.pi)*1.4)
    dv,dG=rd('division')
    for (_,r),g in zip(dv.iterrows(),dG):
        if r.subtype=='locality' and all(np.hypot(g.x-q[1],g.y-q[2])>450 for q in PL) and box.contains(g):place(fixn(nm(r['names'])),g,1,170)
    for n,g in parks+[(n or 'یاریگا',g) for n,g in pitch if home.buffer(300).contains(g)]+LU('plant_nursery')+pk+[(fixn(nm(r['names'])),g) for (_,r),g in zip(inf.iterrows(),iG) if r['class'] in('viewpoint','bridge') and re.search('[\u0600-\u06ff]',nm(r['names']) or '')]:place(n,g,0,60,'p')
    pc,pG=rd('place')
    for (_,r),g in zip(pc.iterrows(),pG):
        if re.search('[\u0600-\u06ff]',nm(r['names']) or ''):place(fixn(nm(r['names'])),g,0,40,'p')
    for m in mos:place('مزگەوت',m,0,40,'p')
    print(PL)
    pyl=[[round(g.x,1),round(g.y,1)] for (_,r),g in zip(inf.iterrows(),iG) if r['class']=='power_tower' and box.contains(g)];wires=[]
    if pyl:
        KP=cKDTree(pyl)
        for (_,r),g in zip(inf.iterrows(),iG):
            if r['class']=='power_line':
                for l in getattr(g,'geoms',[g]):
                    prev=None
                    for v in shapely.get_coordinates(l):
                        d,i=KP.query(v);i=int(i) if d<6 else None
                        if i is not None and prev is not None and i!=prev:wires.append([prev,i])
                        prev=i
    art=[[round(g.centroid.x,1),round(g.centroid.y,1)] for (_,r),g in zip(inf.iterrows(),iG) if r['class']=='artwork' and box.contains(g.centroid)]
    meta=dict(W=W,H=H,C=C,x0=X0,z0=Z0,nodes=[[round(float(v),2) for v in(*n,hh[i])] for i,n in enumerate(NP)],edges=[[e_[0],e_[1],e_[3],len(e_[2]),e_[4],e_[5]] for e_ in out],rivers=[[w,len(p)] for p,_,w in RP],lakes=lakes,towns=PL,region=[[X0,Z0],[-X0,Z0],[-X0,-Z0],[X0,-Z0]],
      city=dict(**(dict(green=ib,trees=[v for t in TREES for v in t]) if 'img' in T else {}),k=KEY,n=T['n'],home=rl(home),urban=[rl(g) for _,g in res if box.intersects(g)],parks=[[n or '',rl(g)] for n,g in parks if g.area<9000],pitch=[[n or '',rl(g.minimum_rotated_rectangle)] for n,g in pitch],orch=[rl(g) for _,g in orch],paths=[[[round(float(v),1) for v in p] for p in shapely.get_coordinates(l)] for l in foot],
        parking=[[n or '',round(g.centroid.x,1),round(g.centroid.y,1)] for n,g in pk],mosque=[[round(m.x,1),round(m.y,1)] for m in mos],art=art,pylons=pyl,wires=wires,cross=cross,boards=T['boards'],farR=[3700,FAR*.98]))
    json.dump(meta,open(OUT+'/map.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(HOU,open(OUT+'/houses.json','w'),separators=(',',':'))
    print({n:os.path.getsize(OUT+'/'+n)//1024 for n in sorted(os.listdir(OUT))},'KB')
    # picture to check the result
    if len(sys.argv)>3:
        from PIL import ImageDraw
        cx,cz,hf,px=[float(v) for v in sys.argv[3].split(',')];s=px/2/hf;im=Image.new('RGB',(int(px),int(px)),'#efe9dc');dr=ImageDraw.Draw(im);Q=lambda p:[((x-cx+hf)*s,(z-cz+hf)*s) for x,z in p]
        for l,e_ in zip(EL,out):
            for g in[l.buffer(e_[4],cap_style='flat')]:dr.polygon(Q(shapely.get_coordinates(g.exterior)),fill='#99a' if e_[3]<3 else '#e93')
        for x,z,t,pw,pd_,w,d,dz,f_n,k,dx in HOU:
            if pw:dr.polygon(Q(shapely.get_coordinates(rect(x,z,pw,pd_,t).exterior)),fill='#d8cba8',outline='#777')
            dr.polygon(Q(shapely.get_coordinates(rect(x-dz*math.sin(t)+dx*math.cos(t),z+dz*math.cos(t)+dx*math.sin(t),w,d,t).exterior)),fill=['#a0522d','#26c','#808'][k],outline='#000')
        for g in gG:dr.line(Q(shapely.get_coordinates(big(g).exterior)),fill='#f00')
        for l,_ in st:dr.line(Q(shapely.get_coordinates(l)),fill='#06f',width=4)
        im.save(f_('check.png'))
{'fetch':fetch,'build':build}.get(CMD,lambda:0)()
