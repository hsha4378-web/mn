# How high are the houses? The sun stands in the south-east of the traced satellite picture; every wall throws a dark band to the north-west (azimuth 311.5) that is
# about 1.2 m long for each metre of height. Where that band ends on open, lit ground its length says how high the edge of the roof is.
#   python3 heights.py <img.npy: 0.4 m per pixel, first pixel at x -1000, z -1300> <map folder>        (after tones.py)
# Only the resulting numbers are stored: houses.json gets the height in column 14 where it could be measured (about one house in ten), and column 8 says 2 where a
# second storey is plain to see. TWO was checked by eye: such a house also throws a band over the roofs next to it.
import sys,json,math,numpy as np,shapely
from shapely import affinity
from scipy import ndimage as ni
TWO=[(431,144),(-166,-303),(-478,-235)]
AZ,PER,X0,Z0,ST=math.radians(311.5),1.2,-1000,-1300,.4
I=np.load(sys.argv[1],mmap_mode='r').astype('f4');F=sys.argv[2].rstrip('/')+'/houses.json';H=json.load(open(F))
s=(math.sin(AZ),-math.cos(AZ));D=np.arange(-1.5,18.01,.3)
g=I.mean(2);green=2*I[...,1]-I[...,0]-I[...,2];ref=ni.percentile_filter(g[::5,::5],70,size=15);rel=g/ni.zoom(ref,(g.shape[0]/ref.shape[0],g.shape[1]/ref.shape[1]),order=1)
smp=lambda A,x,z:ni.map_coordinates(A,[(z-Z0)/ST-.5,(x-X0)/ST-.5],order=1,mode='nearest')
def outline(h):
    t=h[2];x=h[0]-math.sin(t)*h[7]+math.cos(t)*h[10];z=h[1]+math.cos(t)*h[7]+math.sin(t)*h[10]
    return affinity.translate(affinity.rotate(shapely.box(-h[5]/2,-h[6]/2,h[5]/2,h[6]/2),t,origin=(0,0),use_radians=True),x,z)
B=[outline(h) for h in H];T=shapely.STRtree(B)
def bands(i):
    """length of the dark band for many points of the sunless edges, and how it ends: 0 lit ground, 1 another roof, 2 never, 3 was not dark at all"""
    A=B[i];P=np.array(A.exterior.coords)[:-1];q=[]
    for a,b in zip(P,np.roll(P,-1,0)):
        e=b-a;l=np.hypot(*e);n=np.array([e[1],-e[0]])/l
        if A.contains(shapely.Point(*((a+b)/2+n*.05))):n=-n
        if l>1 and n@s>=.25:q+=[a+e*t/l for t in np.arange(.6,l-.5,.5)]
    if len(q)<6:return np.zeros((0,2))
    q=np.array(q);px=q[:,0]+s[0]*D[:,None];pz=q[:,1]+s[1]*D[:,None];v=smp(rel,px,pz);gn=smp(green,px,pz);occ=np.zeros(v.shape,bool);c=A.centroid
    for j in T.query(shapely.Point(c.x+s[0]*9,c.y+s[1]*9).buffer(math.sqrt(A.area)+9)):
        if j!=i and B[j].intersection(A).area<.3*B[j].area:occ|=shapely.contains_xy(B[j].buffer(-.4),px,pz)
    occ&=D[:,None]>.4;r=[]
    for k in range(len(q)):
        j=np.flatnonzero((v[:,k]<.76)&(D<2.3))
        if not len(j):r.append((0,3));continue
        e=j[0];bad=0
        while e<len(D) and not occ[e,k]:
            if v[e,k]>=.8 and gn[e,k]<16 or gn[e,k]>=24:
                bad+=1
                if bad>1:e-=2;break
            else:bad=0
            e+=1
        r.append((D[max(0,min(e,len(D)-1))],1 if e<len(D) and occ[e,k] else 2 if e>=len(D) else 0))
    return np.array(r,float)
n=0;V=[]
for i,h in enumerate(H):
    del h[13:];c=B[i].centroid
    if h[8]==2:h[8]=1
    if any(math.hypot(c.x-x,c.y-z)<max(4,min(h[5],h[6])*.45) for x,z in TWO):h[8]=2;print('two storeys',i,round(c.x),round(c.y),h[5],h[6])
    if h[9]==1 or h[5]*h[6]<40 or not(-980<c.x<1070 and -1280<c.y<1480):continue
    r=bands(i);f=r[r[:,1]==0,0]
    if len(f)<4 or len(f)<.55*len(r):continue
    m=np.median(f)
    if (np.abs(f-m)<1.3).mean()<.55 or not 3.7<m<(11.5 if h[8]==2 else 7.6):continue
    h+=[0,round(m/PER,1)];n+=1;V.append(m/PER)
json.dump(H,open(F,'w'),separators=(',',':'),ensure_ascii=False);print('measured',n,'median',np.median(V).round(2),np.histogram(V,np.arange(3,9.6,.5))[0])
