# The ground outside the built-up parts of both towns as Copernicus GLO-30 measured it (30 m); streets, streams and ponds move with it.
#   python3 tools/halabja/heights.py N35E045.tif N35E046.tif       once, after join.py and before water.py
# Where houses stand the ground stays as it was: there the satellite saw roofs and garden trees, and the levels of streets and yards are made by hand.
# Real height above the sea = height in the game + 477.4 m (SEA_ in js/main.js).
# © DLR e.V. 2010-2014 and © Airbus Defence and Space GmbH 2014-2018, provided under COPERNICUS by the European Union and ESA; all rights reserved.
import json,sys,numpy as np,rasterio
from scipy.spatial import cKDTree
from scipy.ndimage import gaussian_filter,map_coordinates
W='app/src/main/assets/www/map/';SW,HA=W+'sirwan/',W+'halabja/';KX=np.cos(np.radians(35.254))*111320;H_,W_=1024,768;SEA=477.4
M={d:json.load(open(d+'map.json')) for d in(SW,HA)};assert 'cop' not in M[HA],'done already'
rh=lambda d,h,w:np.cumsum(np.fromfile(d+'h.bin','<i2').reshape(h,w).astype('i4'),1)
q0=rh(HA,H_,W_);q0[:512,:512]=rh(SW,512,512);G=q0*.05
x,z=np.meshgrid(-4096+(np.arange(W_)+.5)*16,-4096+(np.arange(H_)+.5)*16)
C=np.hstack([rasterio.open(f).read(1) for f in sys.argv[1:3]]).astype('f8');C=gaussian_filter(map_coordinates(C,[(36-(35.254-z/110850))*3600,(45.94+x/KX-45)*3600],order=1),1.1)-SEA
pt=[q[:2] for d in(SW,HA) for q in json.load(open(d+'houses.json')) if q];pl=json.load(open(SW+'places.json'))['places'];pt+=[p['at'] for p in pl if 'at' in p]
for d in(SW,HA):
    c=M[d].get('city',M[d])
    for p in c['urban']+c['home'][:0]+[p for _,p in c['parks']+c['pitch']]:pt+=p
d=cKDTree(np.array(pt,'f8')).query(np.c_[x.ravel(),z.ravel()])[0].reshape(x.shape);t=np.clip((d-80)/180,0,1);w=t*t*(3-2*t);D=C-G
print('built-up: difference, median and 95 of 100',np.percentile(abs(D[w==0]),[50,95]).round(2),'| open ground, before',np.percentile(abs(D[w==1]),[50,95,99,100]).round(2),'share of open ground',(w==1).mean().round(2))
E=D*w;E3=gaussian_filter(E,2.2)*np.clip(w*4,0,1);N=G+E;q=np.round(N/.05).astype('i4');q[w==0]=q0[w==0]
at=lambda F,p:map_coordinates(F,[(p[:,1]+4096)/16-.5,(p[:,0]+4096)/16-.5],order=1,mode='nearest')
np.diff(np.c_[np.zeros(512,'i4'),q[:512,:512]],axis=1).astype('<i2').tofile(SW+'h.bin');k=q.copy();k[:512,:512]=0;np.diff(np.c_[np.zeros(H_,'i4'),k],axis=1).astype('<i2').tofile(HA+'h.bin')
for d in(SW,HA):
    m=M[d];R=np.fromfile(d+'roads.bin','<f4').reshape(-1,4);e=at(E3,R);R[:,2]+=e;s=np.hypot(*np.diff(R[:,:2],axis=0).T);o=np.cumsum([0]+[q[3] for q in m['edges']]);sl=abs(np.diff(R[:,2]))/np.maximum(s,1);sl[o[1:-1]-1]=0
    old=abs(np.diff(R[:,2]-e))/np.maximum(s,1);old[o[1:-1]-1]=0;print(d,'streets moved by',np.percentile(abs(e),[50,95,100]).round(2),'slope 99.9%/max before',np.percentile(old,99.9).round(3),old.max().round(3),'now',np.percentile(sl,99.9).round(3),sl.max().round(3))
    R.astype('<f4').tofile(d+'roads.bin');n=np.array(m['nodes'],'f8');n[:,2]+=at(E3,n)
    for a,v in zip(m['nodes'],n[:,2]):a[2]=round(float(v),2)
    V=np.fromfile(d+'rivers.bin','<f4').reshape(-1,3);o=0
    for _,c in m['rivers']:
        p=V[o:o+c];o+=c;e=at(E,p)
        if abs(e).max()>.02:
            y=p[:,2]+e;y=np.minimum(y,at(N,p)-1.2) if abs(e).min()>.02 else np.where(abs(e)>.02,np.minimum(y,at(N,p)-1.2),y);f=y[0]<y[-1];y=y[::-1] if f else y;y=np.minimum.accumulate(y);p[:,2]=y[::-1] if f else y
    V.tofile(d+'rivers.bin')
    for l in m['lakes']:l['h']=round(l['h']+float(at(E,np.array(l['r'])).mean()),2)
M[HA]['cop']=1
for d in(SW,HA):json.dump(M[d],open(d+'map.json','w'),ensure_ascii=False,separators=(',',':'))
