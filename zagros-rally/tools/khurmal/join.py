#!/usr/bin/env python3
"""Khurmal, and everything between it, Sirwan and Halabja: the third part of one world of 16 x 20 km, still in the metres of Sirwan (codes and numbers stay).

  python3 tools/khurmal/join.py ground <work> N35E045.tif N35E046.tif    the ground of the whole world: what the game has already, round it Copernicus GLO-30
  CITY_TMP=<work>/city CITY_OUT=<work>/out python3 tools/city.py khurmal fetch, then ... build
  LOOK_AT=4096,-12288 python3 tools/halabja/look.py fetch <work>        the satellite picture of the square x 4096..12288, z -8192..0
  python3 tools/khurmal/join.py look <work>                              fields, trees, bare streets out of that picture
  python3 tools/khurmal/join.py put <work>                               map/khurmal (js/join.js adds it to the other two)
  python3 tools/khurmal/town.py <work>                                   houses.json and centre.json, then node tools/khurmal/levels.mjs
(c) DLR e.V. 2010-2014 and (c) Airbus Defence and Space GmbH 2014-2018, provided under COPERNICUS by the European Union and ESA; all rights reserved.
"""
import sys,os,json,re,math,numpy as np
from scipy import ndimage as ni
CMD,WK=sys.argv[1],os.path.abspath(sys.argv[2]);ROOT=os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
MAP=ROOT+'/app/src/main/assets/www/map/';OUT=MAP+'khurmal/'
C=16;X0,Z0,W,H=-4096,-8192,1024,1280                         # the world
CX,CZ,HF=4096,2048,10240                                       # middle and half side of the square of city.py
TX,TZ=8192,-4096                                               # middle of the square of fields, trees and mountains round Khurmal
SEA=477.4;KX=math.cos(math.radians(35.254))*111320;KZ=110850
new=lambda x,z:(z<-4096)|(x>=8192)|(x>=4096)&(z<4096)          # the part that has streets and houses of its own here
def old():                                                     # heights of the 12 x 16 km that are there: x -4096..8192, z -4096..12288
    rd=lambda d,h,w:np.cumsum(np.fromfile(MAP+d+'/h.bin','<i2').reshape(h,w).astype('i4'),1)
    q=rd('halabja',1024,768);q[:512,:512]=rd('sirwan',512,512);return q*.05
def ground():
    import rasterio
    n=2*HF//C;x,z=np.meshgrid(CX-HF+(np.arange(n)+.5)*C,CZ-HF+(np.arange(n)+.5)*C)
    A=np.hstack([rasterio.open(f).read(1) for f in sys.argv[3:5]]).astype('f8');rc=[(36-(35.254-z/KZ))*3600,(45.94+x/KX-45)*3600]
    # the radar saw roofs and tree tops in the towns: there the ground is the low envelope, smoothed more
    wc=np.load(WK+'/city/wc.npy')[0];b=ni.uniform_filter(((wc==50)|(wc==10)).astype('f4'),25)[1::2,1::2];b=np.clip(ni.zoom(b,n/b.shape[0],order=1)*3,0,1)
    G=ni.gaussian_filter(ni.map_coordinates(A,rc,order=1),1.1)-SEA;L=ni.gaussian_filter(ni.map_coordinates(ni.percentile_filter(A,25,5),rc,order=1),2.6)-SEA;B=G*(1-b)+L*b
    O=old();r,c=(-4096-(CZ-HF))//C,(-4096-(CX-HF))//C;m=np.ones((n,n),bool);m[r:r+1024,c:c+768]=False
    d=O-B[r:r+1024,c:c+768];ed=np.r_[d[0],d[:,-1]];print('at the seam, metres',np.percentile(abs(ed),[50,95,100]).round(1))
    F=np.zeros((n,n));F[r:r+1024,c:c+768]=d;ds,ix=ni.distance_transform_edt(m,return_indices=True);e=ni.gaussian_filter(F[tuple(ix)],1.5);e=np.where(m,F[tuple(ix)]*np.exp(-ds/2)+e*(1-np.exp(-ds/2)),d.mean());B=B+e*np.exp(-(ds/9)**2);B[r:r+1024,c:c+768]=O
    np.save(WK+'/city/ground.npy',B);print('ground',B.shape,B.min().round(),B.max().round(),'Khurmal',B[int((-4950-(CZ-HF))/C),int((8750-(CX-HF))/C)].round(1))
def shifted():                                                 # map.json, roads.bin and houses.json of city.py in metres from the middle of Khurmal's square
    d=WK+'/sq/out/';os.makedirs(d,exist_ok=True);M=json.load(open(WK+'/out/map.json'));mv=lambda p:[[u+CX-TX,v+CZ-TZ] for u,v in p]
    R=np.fromfile(WK+'/out/roads.bin','<f4').reshape(-1,4);R[:,0]+=CX-TX;R[:,1]+=CZ-TZ;R.tofile(d+'roads.bin')
    M['nodes']=[[a+CX-TX,b+CZ-TZ,c] for a,b,c in M['nodes']]
    for k in('urban','orch','paths'):M['city'][k]=[mv(p) for p in M['city'][k]]
    for k in('parks','pitch'):M['city'][k]=[[n,mv(p)] for n,p in M['city'][k]]
    M['city']['home']=mv(M['city']['home']);M['x0']=M['z0']=-4096;M['W']=M['H']=512;json.dump(M,open(d+'map.json','w'))
    V=np.fromfile(WK+'/out/rivers.bin','<f4').reshape(-1,3);V[:,0]+=CX-TX;V[:,1]+=CZ-TZ;V.tofile(d+'rivers.bin')
    own=os.path.exists(OUT+'houses.json');HS=json.load(open(OUT+'houses.json' if own else WK+'/out/houses.json'));o=[]   # look is run again after town.py: no trees out of roofs
    for h in HS:
        h=(h+[0]*11)[:11];h[0]-=TX if own else TX-CX;h[1]-=TZ if own else TZ-CZ
        if abs(h[0])<4060 and abs(h[1])<4060:o.append(h)
    json.dump(o,open(d+'houses.json','w'))
def look():
    shifted()
    for f in('big.npy','air.npy'):
        if not os.path.exists(WK+'/sq/'+f) and os.path.exists(WK+'/'+f):os.symlink(WK+'/'+f,WK+'/sq/'+f)
    os.environ['LOOK_AT']=f'{TX-4096},{TZ-8192}';assert os.system(f'{sys.executable} {ROOT}/tools/halabja/look.py read {WK}/sq')==0
def put():
    import shutil
    from PIL import Image
    os.makedirs(OUT,exist_ok=True);o=WK+'/out/';n=2*HF//C;c0=(X0-(CX-HF))//C;rr=(-4096-Z0)//C;x,z=np.meshgrid(X0+(np.arange(W)+.5)*C,Z0+(np.arange(H)+.5)*C);have=np.zeros((H,W),bool);have[rr:rr+1024,:768]=True
    q=np.cumsum(np.fromfile(o+'h.bin','<i2').reshape(n,n).astype('i4'),1)[:,c0:c0+W];q[have]=0;d=np.diff(np.c_[np.zeros(H,'i4'),q],axis=1);print('largest step',abs(d).max());assert abs(d).max()<32767;d.astype('<i2').tofile(OUT+'h.bin')
    cv=np.fromfile(o+'cover.bin','u1').reshape(n//2,n//2,3)[:,c0//2:(c0+W)//2].copy();cv[have[::2,::2]]=0;cv.tofile(OUT+'cover.bin')
    p=np.asarray(Image.open(o+'sat.jpg'))[:,c0*2:(c0+W)*2].copy();i=np.zeros((H*2,W*2),bool);i[rr*2+6:(rr+1024)*2-6,:768*2-6]=True;p[i]=p[i].mean(0).astype('u1');Image.fromarray(p).save(OUT+'sat.jpg',quality=82)
    M=json.load(open(o+'map.json'));c=M['city'];mv=lambda p:[[round(a+CX,2),round(b+CZ,2)] for a,b in p];P=lambda L:[mv(p) for p in L];nm=lambda L:[[k,mv(p)] for k,p in L]
    R=np.fromfile(o+'roads.bin','<f4').reshape(-1,4)+np.array([CX,CZ,0,0],'<f4');RV=np.fromfile(o+'rivers.bin','<f4').reshape(-1,3)+np.array([CX,CZ,0],'<f4');N=[[round(a+CX,2),round(b+CZ,2),y] for a,b,y in M['nodes']]
    # ── the seams: every street of the two older squares that ends at their edge goes on in the new one that begins there
    S,HA=(json.load(open(MAP+d+'/map.json')) for d in('sirwan','halabja'));ends=[]
    for m,g in((S,lambda a,b:b<-4080 or a>4080 and b<4096),(HA,lambda a,b:a>8180 or b<4110 and a>4100)):
        dg={}
        for e in m['edges']:
            for a in e[:2]:dg[a]=dg.get(a,0)+1
        for a,v in enumerate(m['nodes']):
            if dg.get(a)==1 and g(*v[:2]) and not any(math.dist(v[:2],l[0])<1 for l in HA['links']):ends.append((a,v,next(e for e in m['edges'] if a in e[:2])))
    dn={};first={};s0=0
    for i,e in enumerate(M['edges']):
        for a in e[:2]:dn[a]=dn.get(a,0)+1
        for a,s,r in((e[0],s0,1),(e[1],s0+e[3]-1,-1)):first.setdefault(a,(i,s,r,e[3]))
        s0+=e[3]
    links=[];used=set()
    for a,v,se in ends:
        b=[(math.dist(N[j][:2],v[:2]),j) for j in range(len(N)) if dn.get(j)==1 and j not in used]
        dist,j=min(b)
        if dist>21:print('ends at the seam',se[2],[round(t) for t in v],round(dist));continue
        i,s,r,m=first[j];he=M['edges'][i];used.add(j);out=se[1]==a
        if se[5] and he[5] and (he[0]==j)!=out:print('one way against one way',v);continue
        d=np.array([v[0]-R[s,0],v[1]-R[s,1],v[2]-R[s,2]]);k=min(13,m-1)
        for t_ in range(k):t=t_/k;R[s+r*t_,:3]+=d*(1-t*t*(3-2*t))
        N[j]=[round(float(t),2) for t in R[s,:3]];links.append([[v[0],v[1]],j,se[2],se[4],1 if se[5] else 0,1 if out else 0])
    print('streets joined',len(links),'of',len(ends))
    np.round(R,3).astype('<f4').tofile(OUT+'roads.bin');RV.astype('<f4').tofile(OUT+'rivers.bin')
    kn=lambda k:re.sub(r'\s+',' ',re.sub(r'\([^)]*[A-Za-z][^)]*\)|[A-Za-z][A-Za-z.\'’&]*','',k)).strip(' -–|:,/_.()')
    tw=[[kn(t[0]),round(t[1]+CX,1),round(t[2]+CZ,1),t[3],t[4],t[5],round(t[6]+CX,1),round(t[7]+CZ,1)] for t in M['towns']];tw=[t for t in tw if re.search(r'[\u0621-\u06d5]{2}',t[0])]
    big=max((t for t in tw if t[0]=='خورماڵ'),key=lambda t:-math.dist(t[1:3],(8721,-4947)));tw=[t for t in tw if t is big or t[0] not in('خورماڵ','ئامادەيى خورماڵ')]
    sq=WK+'/sq/out/';sf=json.load(open(sq+'map.json'))['city'].get('sf','');nt=0
    for f in('ground.bin','trees.bin'):shutil.copy(sq+f,OUT+f)
    nt=os.path.getsize(OUT+'trees.bin')//2
    # mountains round Khurmal
    f=open(WK+'/far.bin','rb').read();open(OUT+'far.bin','wb').write(f)
    J=dict(W=W,H=H,x0=X0,z0=Z0,x=TX,z=TZ,nt=nt,sf=sf,nodes=N,edges=M['edges'],links=links,rivers=M['rivers'],lakes=[dict(h=l['h'],r=mv(l['r']),i=[mv(t) for t in l['i']]) for l in M['lakes']],towns=tw,center=[8820,-4990],home=mv(c['home']),urban=P(c['urban'])+[mv(c['home'])],
        parks=nm(c['parks']),pitch=nm(c['pitch']),orch=P(c['orch']),paths=P(c['paths']),pylons=mv(c['pylons']),wires=c['wires'],cross=c['cross'],parking=[[k,round(a+CX,1),round(b+CZ,1)] for k,a,b in c['parking']],mosque=mv(c['mosque']))
    J['bank']=dict(lines=json.load(open(ROOT+'/tools/sadiq/bank.json'))['lines'])   # the highway on its bank of soil
    json.dump(J,open(OUT+'map.json','w'),ensure_ascii=False,separators=(',',':'));print({k:os.path.getsize(OUT+k)//1024 for k in sorted(os.listdir(OUT))},'KB')
def far():                                                     # the ring of mountains as city.py makes it, seen from Khurmal
    os.environ['CITY_TMP']=WK+'/city';sys.argv=['city.py','khurmal','none'];sys.path.insert(0,ROOT+'/tools');import city
    e=np.load(WK+'/city/far.npz');ra=3700*(city.FAR*.98/3700)**(np.arange(30)/29);az=np.arange(256)/256*2*np.pi;fx,fz=np.sin(az)[:,None]*ra+TX-CX,-np.cos(az)[:,None]*ra+TZ-CZ;h=city.height(e,fx,fz)-SEA
    s2=np.load(WK+'/city/s2far.npy')/1e4;co=np.stack([ni.map_coordinates(ni.gaussian_filter(a,1),[(fz+city.FAR)/200-.5,(fx+city.FAR)/200-.5],order=1,mode='nearest') for a in s2],-1);co=(np.where(co<.0031308,co*12.92,1.055*np.clip(co,1e-6,1)**(1/2.4)-.055)*255).clip(0,255).astype('u1')
    B=np.load(WK+'/city/ground.npy');h[:,0]=ni.map_coordinates(B,[(fz[:,0]+HF)/C-.5,(fx[:,0]+HF)/C-.5],order=1,mode='nearest')-4;open(WK+'/far.bin','wb').write(h.astype('<i2').tobytes()+co.tobytes());print('mountains',h.min().round(),h.max().round())
if __name__=='__main__':dict(ground=ground,look=look,put=put,far=far)[CMD]()
