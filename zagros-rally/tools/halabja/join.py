#!/usr/bin/env python3
"""Puts Halabja on the same map as Sirwan: one world of 12 x 16 km, in the metres of Sirwan (its places keep their codes).

  CITY_TMP=<work>/city CITY_OUT=<work>/out python3 tools/city.py halabja fetch && ... build
  python3 tools/halabja/join.py fetch <work>       ground and pictures of the whole rectangle
  python3 tools/halabja/join.py put <work>         writes app/src/main/assets/www/map/halabja (js/join.js adds it to the map of Sirwan)

Nothing of Sirwan's own files is changed.
"""
import sys,os,json,re
CMD,WK=sys.argv[1],os.path.abspath(sys.argv[2]);ROOT=os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
os.environ['CITY_TMP']=WK+'/city';sys.argv=['city.py','halabja','none'];sys.path.insert(0,ROOT+'/tools')
import numpy as np,city;from scipy import ndimage as ni;from PIL import Image
SW=ROOT+'/app/src/main/assets/www/map/sirwan/';OUT=os.environ.get('JOIN_OUT',ROOT+'/app/src/main/assets/www/map/halabja')+'/'
W,H,C,X0,Z0=768,1024,16,-4096,-4096;DX,DZ=4096,8192          # the middle of Halabja's square on the map of Sirwan
S=city.TOWNS['sirwan'];KX,KY=city.KX,city.KY;LON,LAT=S['lon'],S['lat']
BB=(LON+X0/KX,LAT-(Z0+H*C)/KY,LON+(X0+W*C)/KX,LAT-Z0/KY)
def fetch():
    import concurrent.futures as cf
    # the rasters come as squares: 16 km around the middle of the rectangle
    city.LON0,city.LAT0=LON+2048/KX,LAT-4096/KY;a=8192
    s2=sorted({'https://esa-worldcover-s2.s3.eu-central-1.amazonaws.com/rgbnir/2021/N%02d/ESA_WorldCover_10m_2021_v200_N%02dE%03d_S2RGBNIR.tif'%(y,y,x) for y in range(int(BB[1]),int(BB[3])+1) for x in range(int(BB[0]),int(BB[2])+1)})
    wc=sorted({'https://esa-worldcover.s3.eu-central-1.amazonaws.com/v200/2021/map/ESA_WorldCover_10m_2021_v200_N%02dE%03d_Map.tif'%(int(y)//3*3,int(x)//3*3) for y in(BB[1],BB[3]) for x in(BB[0],BB[2])})
    with cf.ThreadPoolExecutor(3) as ex:
        for q in[ex.submit(city.terrain,15,BB,'ele_all.npz'),ex.submit(city.raster,s2,2048,8,a,3,'s2_all.npy',False),ex.submit(city.raster,wc,2048,8,a,1,'wc_all.npy',True)]:q.result()
def put():
    os.makedirs(OUT,exist_ok=True);T=WK+'/city/'
    def ground(gx,gz):city.LON0,city.LAT0=LON,LAT;return city.height(E,gx,gz)
    E=np.load(T+'ele_all.npz');gx,gz=np.meshgrid(X0+(np.arange(W)+.5)*C,Z0+(np.arange(H)+.5)*C);B=ni.gaussian_filter(ground(gx,gz),2.6)
    sh=np.cumsum(np.fromfile(SW+'h.bin','<i2').reshape(512,512).astype('i4'),1)*.05;d=B[:512,:512]-sh;OFF=float(np.median(d));print('off',OFF,'differs from the map of Sirwan',np.percentile(np.abs(d-OFF)[:500,:500],[50,99,100]).round(2));B-=OFF
    # the last strip of Sirwan's square was smoothed without its neighbours: the difference fades out over 100 m beyond the edge
    e=np.pad(sh-B[:512,:512],((0,H-512),(0,W-512)),mode='edge');m=np.ones((H,W),bool);m[:512,:512]=False;B+=e*np.exp(-(ni.distance_transform_edt(m)/4)**2);B[:512,:512]=sh
    hh=np.cumsum(np.fromfile(WK+'/out/h.bin','<i2').reshape(512,512).astype('i4'),1)*.05;up=float(np.median(B[520:,264:]-hh[8:,8:]));print('Halabja stands higher by',round(up,2),np.percentile(np.abs(B[520:,264:]-hh[8:,8:]-up),[50,99,100]).round(2))
    q=np.round(B/.05).astype('i4');q[:512,:512]=0;np.diff(np.c_[np.zeros(H,'i4'),q],axis=1).astype('<i2').tofile(OUT+'h.bin')
    cut=lambda a:a[...,0:2048,256:1792]                        # x -4096 … 8192 of the square that begins at -6144
    wc=cut(np.load(T+'wc_all.npy'))[0];h4=lambda a:a.reshape(H//2,4,W//2,4).mean((1,3));cv=(np.round(np.clip(np.stack([h4((wc==10)+.35*(wc==20)),h4(wc==50),h4(wc==40)],-1),0,1)*15)*17).astype('u1');cv[:256,:256]=0;cv.tofile(OUT+'cover.bin')
    srgb=lambda s:(np.where(s<.0031308,s*12.92,1.055*np.clip(s,1e-6,1)**(1/2.4)-.055)*255).clip(0,255).astype('u1')
    p=srgb(np.clip(cut(np.load(T+'s2_all.npy')).transpose(1,2,0)/1e4*1.05,0,1));p[:1020,:1020]=p[:1020,:1020].mean((0,1)).astype('u1');Image.fromarray(p).save(OUT+'sat.jpg',quality=84)
    # mountains: the ring of city.py, heights from the middle of Halabja
    f=open(WK+'/out/far.bin','rb').read();k=256*30;open(OUT+'far.bin','wb').write((np.frombuffer(f[:k*2],'<i2')+round(up)).astype('<i2').tobytes()+f[k*2:])
    M=json.load(open(WK+'/out/map.json'));c=M['city'];mv=lambda p:[[round(x+DX,2),round(z+DZ,2)] for x,z in p]
    R=np.fromfile(WK+'/out/roads.bin','<f4').reshape(-1,4)+np.array([DX,DZ,up,0],'<f4');RV=np.fromfile(WK+'/out/rivers.bin','<f4').reshape(-1,3)+np.array([DX,DZ,up],'<f4')
    # ── the seam: every street of Sirwan that ends at its south edge goes on in the street of Halabja that begins there
    SM=json.load(open(SW+'map.json'));SR=np.fromfile(SW+'roads.bin','<f4').reshape(-1,4);dg={}
    for e in SM['edges']:
        for a in e[:2]:dg[a]=dg.get(a,0)+1
    dh={}
    for e in M['edges']:
        for a in e[:2]:dh[a]=dh.get(a,0)+1
    N=[[round(n[0]+DX,2),round(n[1]+DZ,2),round(n[2]+up,2)] for n in M['nodes']];links=[];o=0;first={}
    for i,e in enumerate(M['edges']):
        for a,s,r in((e[0],o,1),(e[1],o+e[3]-1,-1)):first.setdefault(a,[]).append((i,s,r,e[3]))
        o+=e[3]
    ends=[(a,n) for a,n in enumerate(SM['nodes']) if n[1]>4084 and dg.get(a)==1 and n[0]>0]
    for a,n in ends:
        se=next(e for e in SM['edges'] if a in e[:2]);b=[(np.hypot(N[j][0]-n[0],N[j][1]-n[1]),j) for j in range(len(N)) if N[j][1]<4108 and dh.get(j)==1]
        if not b or min(b)[0]>26:print('ends at the seam',se[2],n);continue
        dist,j=min(b);i,s,r,m=first[j][0];he=M['edges'][i]
        # the first 90 m swing over to where Sirwan's street arrives
        d=np.array([n[0]-R[s,0],0,n[2]-R[s,2]]);k=min(13,m-1)
        for q in range(k):t=q/k;R[s+r*q,[0,1,2]]+=d*(1-t*t*(3-2*t))
        N[j]=[round(float(v),2) for v in R[s,:3]]
        out=se[1]==a;links.append([[n[0],n[1]],j,se[2],se[4],1 if se[5] else 0,1 if out else 0]);assert not se[5] or (he[0]==j)==out,'one-way streets do not fit'
        print('joined',se[2],n[:2],'->',N[j][:2],round(float(dist),1))
    np.round(R,3).astype('<f4').tofile(OUT+'roads.bin');RV.astype('<f4').tofile(OUT+'rivers.bin')
    lk=[dict(h=round(l['h']+up,2),r=mv(l['r']),i=[mv(q) for q in l['i']]) for l in M['lakes']];tw=[[t[0],round(t[1]+DX,1),round(t[2]+DZ,1),t[3],t[4],t[5],round(t[6]+DX,1),round(t[7]+DZ,1)] for t in M['towns']]
    P=lambda L:[mv(p) for p in L];nm=lambda L:[[n,mv(p)] for n,p in L]
    import shutil;nt=0
    for n in('ground.bin','trees.bin'):
        if os.path.exists(WK+'/out/'+n):shutil.copy(WK+'/out/'+n,OUT+n);nt=os.path.getsize(OUT+'trees.bin')//2 if n=='trees.bin' else 0
    # names: only the Kurdish or Arabic part of a name written in two scripts; a place with a Latin name only stays off the map
    def kn(n):
        n=re.sub(r'\([^)]*[A-Za-z][^)]*\)|[A-Za-z][A-Za-z.\'’&]*','',n);return re.sub(r'\s+',' ',re.sub(r'::+',' ',n)).strip(' -–|:,/_.()')
    tw=[[kn(t[0])]+t[1:] for t in tw];tw=[t for t in tw if re.search(r'[\u0621-\u06d5]{2}',t[0])]
    J=dict(W=W,H=H,x=DX,z=DZ,nt=nt,sf=c.get('sf',''),nodes=N,edges=M['edges'],links=links,rivers=M['rivers'],lakes=lk,towns=tw,center=[270+DX,150+DZ],home=mv(c['home']),urban=P(c['urban'])+[mv(c['home'])],parks=nm(c['parks']),pitch=nm(c['pitch']),orch=P(c['orch']),paths=P(c['paths']),pylons=mv(c['pylons']),wires=c['wires'],cross=c['cross'],
        parking=[[n,round(x+DX,1),round(z+DZ,1)] for n,x,z in c['parking']],mosque=mv(c['mosque']))
    json.dump(J,open(OUT+'map.json','w'),ensure_ascii=False,separators=(',',':'))
    HS=json.load(open(WK+'/out/houses.json'))
    for h in HS:h[0]=round(h[0]+DX,1);h[1]=round(h[1]+DZ,1)
    HS=[(h+[0,.5])[:13] if len(h)<13 else h[:13] for h in HS];json.dump(HS,open(OUT+'houses.json','w'),separators=(',',':'));os.system('node '+ROOT+'/tools/halabja/levels.mjs '+OUT);print({n:os.path.getsize(OUT+n)//1024 for n in sorted(os.listdir(OUT))},'KB',len(HS),'houses',len(links),'links')
if __name__=='__main__':{'fetch':fetch,'put':put}[CMD]()
