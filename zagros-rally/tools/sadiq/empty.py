import sys,json,numpy as np
from scipy import ndimage as ni
from shapely.geometry import box,Polygon,Point
from shapely import union_all
from PIL import Image,ImageDraw
T='/home/user/mn/zagros-rally/tools/sadiq/';Wm='/home/user/mn/zagros-rally/app/src/main/assets/www/map/sadiq/'
R=np.load('roofs.npy',mmap_mode='r');OX,OZ=-12288,-16384
x0,z0,x1,z1=-7800,-12000,-5300,-10000;i0,j0=int((x0-OX)/.8),int((z0-OZ)/.8)
P=np.asarray(R[j0:j0+int((z1-z0)/.8),i0:i0+int((x1-x0)/.8)])>0;s=5;H,W=P.shape[0]//s*s,P.shape[1]//s*s
F=P[:H,:W].reshape(H//s,s,W//s,s).mean((1,3));D=ni.uniform_filter(F,7)   # 4 m cells, 28 m window
E=ni.binary_opening(D<.07,iterations=2);E=ni.binary_dilation(E,iterations=2)&(ni.uniform_filter(F,3)<.12)
l,n=ni.label(E);sz=ni.sum(E,l,range(1,n+1));E=np.isin(l,1+np.where(sz>75)[0])
B=[]
for j,row in enumerate(E):
    d=np.diff(np.r_[0,row.astype(int),0]);
    for a,b in zip(np.where(d==1)[0],np.where(d==-1)[0]):B.append(box(x0+a*4,z0+j*4,x0+b*4,z0+j*4+4))
U=union_all(B).buffer(-3).buffer(3).simplify(2.5);U=U.buffer(-19).buffer(19).intersection(U).simplify(3)   # only wide open ground, not the strips along broad streets
# and by hand: round the pond, the garden south of it, the orchard west of the street, the slope with pines north of the highway
pd=json.load(open(T+'pond.json'))
HAND=[Polygon(pd['r']).buffer(20),Polygon([(-5952,-11040),(-5925,-11053),(-5890,-11053),(-5640,-10985),(-5640,-10905),(-5700,-10885),(-5731,-10842),(-5866,-10852),(-5903,-10880),(-5908,-10935)]),Polygon([(-6012,-11024),(-5978,-11028),(-5933,-10960),(-5913,-10920),(-5958,-10912),(-5960,-10942),(-6012,-10947)])]
U=union_all([U]+HAND);G=[g for g in getattr(U,'geoms',[U]) if g.area>1200]
H_=json.load(open(Wm+'houses.json'));bz=[h for h in H_ if h and len(h)<16]
V=union_all(G);bad=[h for h in bz if V.contains(Point(h[:2]))];print(len(G),'areas',round(V.area/1e4,1),'ha; filled-in buildings',len(bz),'on empty ground',len(bad))
json.dump([[[[round(x),round(z)] for x,z in r.coords[:-1]] for r in [g.exterior,*g.interiors]] for g in G],open(T+'empty.json','w'),separators=(',',':'))
if len(sys.argv)>1:
    A=np.load('big.npy',mmap_mode='r');k=4;a=int((x0+12288)/.4),int((z0+16384)/.4);im=Image.fromarray(np.asarray(A[a[1]:a[1]+5000:k,a[0]:a[0]+6250:k]));d=ImageDraw.Draw(im);f=lambda p:((p[0]-x0)/1.6,(p[1]-z0)/1.6)
    for g in G:
        for r in [g.exterior,*g.interiors]:d.line([f(p) for p in r.coords],fill='#0ff',width=2)
    for h in bz:
        x,y=f(h);d.ellipse([x-2,y-2,x+2,y+2],fill='#f00' if h in bad else '#ff0')
    im.save('free.jpg',quality=86)
