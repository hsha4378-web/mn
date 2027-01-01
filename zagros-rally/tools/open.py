# The open land round the three towns (js/open in js/map.js): heights and colours only, no houses, no streets, so that later towns have ground to stand on.
#   python3 tools/open.py <folder with the terrarium tiles 11/x/y.png> <sat.jpg of the old map of all Kurdistan (git show 6932a9b^:…/map/sat.jpg)>
# 82 x 82 km: from Silêmanî in the west to the hills of Hewraman, from Pêncwên to behind Derbendîxan. Farther out the numbers of a phone's graphics chip get too coarse (4 mm at 50 km, 3 cm at 300 km): the rest of Kurdistan needs a moving origin first.
# Heights: Terrain Tiles on AWS (Mapzen; SRTM and others). Colours: ESA WorldCover 2021 (CC BY 4.0), painted for the old map.
import json,sys,math,numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter,map_coordinates
W='app/src/main/assets/www/map/';S=W+'sirwan/';K=W+'khurmal/';H_=W+'halabja/';KX=math.cos(math.radians(35.254))*111320;SEA=477.4;C=128;N=640;X0,Z0=-61440,-49152
x,z=np.meshgrid(X0+(np.arange(N)+.5)*C,Z0+(np.arange(N)+.5)*C);lon=45.94+x/KX;lat=35.254-z/110850;n=2**11
tx=(lon+180)/360*n;ty=(1-np.arcsinh(np.tan(np.radians(lat)))/np.pi)/2*n;a,b=int(tx.min()),int(ty.min());c,d=int(tx.max()),int(ty.max())
if sys.argv[1]=='list':print('\n'.join(f'{i}/{j}' for i in range(a,c+1) for j in range(b,d+1)));sys.exit()
M=np.vstack([np.hstack([np.asarray(Image.open(f'{sys.argv[1]}/{i}_{j}.png').convert('RGB')).astype('f8') for i in range(a,c+1)]) for j in range(b,d+1)]);M=M[...,0]*256+M[...,1]+M[...,2]/256-32768
G=map_coordinates(gaussian_filter(M,.9),[(ty-b)*256-.5,(tx-a)*256-.5],order=1)-SEA
# the towns' own ground, joined as js/join.js does
rd=lambda d_,w,h:np.cumsum(np.fromfile(d_+'h.bin','<i2').reshape(h,w).astype('i4'),1)
mk=json.load(open(K+'map.json'));mh=json.load(open(H_+'map.json'));T=rd(K,mk['W'],mk['H']);x0,z0=mk['x0'],mk['z0']
for d_,w,h,q,r in((H_,mh['W'],mh['H'],-4096,-4096),(S,512,512,-4096,-4096)):
    i,j=(q-x0)//16,(r-z0)//16;V=rd(d_,w,h);B=T[j:j+h,i:i+w];B[V!=0]=V[V!=0]
X1,Z1=x0+mk['W']*16,z0+mk['H']*16;ins=(x>x0)&(x<X1)&(z>z0)&(z<Z1);t=map_coordinates(T*.05,[(z-z0)/16-.5,(x-x0)/16-.5],order=1,mode='nearest')
print('towns x',x0,X1,'z',z0,Z1,'difference inside: median',np.median(abs(G-t)[ins]).round(1),'95 %',np.percentile(abs(G-t)[ins],95).round(1))
# the difference on the border fades out over 2 km
dx=np.maximum(np.maximum(x0-x,x-X1),0);dz=np.maximum(np.maximum(z0-z,z-Z1),0);dist=np.hypot(dx,dz);px,pz=np.clip(x,x0+40,X1-40),np.clip(z,z0+40,Z1-40);e=map_coordinates(T*.05,[(pz-z0)/16-.5,(px-x0)/16-.5],order=1,mode='nearest')-map_coordinates(G,[(pz-Z0)/C-.5,(px-X0)/C-.5],order=1)
G=G+e*np.exp(-(dist/900)**2);G[ins]=t[ins];q=np.round(G/.1).astype('i4');assert abs(q).max()<32767;print('heights',G.min().round(),G.max().round(),'slope 99 %',np.percentile(np.hypot(*np.gradient(G))/C,99).round(2))
I=Image.open(sys.argv[2]).convert('RGB');A=np.asarray(I).astype('f8');u=(-2569+(lon-44.009)*7494+16184)/16;v=(-1731-(lat-36.191)*9211+14348)/16;f=np.stack([map_coordinates(A[...,k],[v-.5,u-.5],order=1) for k in range(3)],2);Image.fromarray(f.clip(0,255).astype('u1')).save(W+'open.jpg',quality=86)
I.resize((900,816),Image.LANCZOS).save(W+'kurd.jpg',quality=74) # all of the old map, for the map page (KURD in js/main.js)
# the lakes as the picture shows them (the lake of Derbendîxan): dark and greener than red
from shapely.geometry import box,MultiPolygon
from shapely.ops import unary_union
w=(f.sum(2)<165)&(f[...,1]>f[...,0]*1.25)&~ins;P=unary_union([box(X0+i*C,Z0+j*C,X0+i*C+C,Z0+j*C+C) for j,i in zip(*np.nonzero(w))]).buffer(70).buffer(-120).buffer(50);LK=[]
for p in(P.geoms if isinstance(P,MultiPolygon) else[P]):
    if p.area<1.5e6:continue
    from shapely import contains_xy
    m=contains_xy(p,x,z);h=round(float(np.percentile(G[m],30)),1);r=p.buffer(140);near=contains_xy(r,x,z)&~m;G[m]=h-4;G[near]=np.maximum(G[near],h+1.2)
    o=[list(map(round,c)) for c in p.exterior.simplify(45).coords[:-1]];LK.append({'h':h,'r':o,'i':[],'s':1});print('lake',round(p.area/1e6,1),'km2 at',h,'corners',len(o),p.centroid)
q=np.round(G/.1).astype('i4')
np.diff(np.c_[np.zeros(N,'i4'),q],axis=1).astype('<i2').tofile(W+'open.bin')
json.dump({'x':X0,'z':Z0,'C':C,'N':N,'lakes':LK},open(W+'open.json','w'),separators=(',',':'))
import zlib,os;print('packed',len(zlib.compress(open(W+'open.bin','rb').read(),9)),os.path.getsize(W+'open.jpg'))
