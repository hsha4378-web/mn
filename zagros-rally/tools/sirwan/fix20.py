# Plots, yard walls and houses that reached into a road are cut back, moved aside or made smaller.
# usage: fix20.py <www/map/sirwan>
import json,sys,math,numpy as np,shapely
from collections import Counter
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));H=json.load(open(W+'houses.json'))
E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E]);dg=Counter()
for e in E:dg.update(e[:2])
G=[];DR=[]
for i,e in enumerate(E):
    p=R[O[i]:O[i+1],:2];G.append(shapely.LineString(p).buffer(e[4]+.25,cap_style='flat') if len(p)>1 else shapely.Point(0,1e7))
    DR.append([shapely.Point(p[k]).buffer(e[4]+5) for k,n in((0,e[0]),(-1,e[1])) if dg[n]==1] if e[2]==1 and len(p)>1 else [])
T=shapely.STRtree(G)
def rect(x,z,t,x0,x1,z0,z1):
    c,s=math.cos(t),math.sin(t);return shapely.Polygon([(x+c*u-s*v,z+s*u+c*v) for u,v in((x0,z0),(x1,z0),(x1,z1),(x0,z1))])
plot=lambda h:rect(*h[:3],-h[3]/2,h[3]/2,-h[4]/2,h[4]/2)
def body(h):a=h[10] if len(h)>10 else 0;return rect(*h[:3],a-h[5]/2,a+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2)
def road(P):
    q=0
    for j in T.query(P,predicate='intersects'):
        a=P.intersection(G[j])
        if any(d.intersects(a) for d in DR[j]):continue   # a track that ends in this very yard
        q+=a.area
    return q
PL=[plot(h) if h and h[3]>0 else body(h) if h else shapely.Point(0,1e7) for h in H];PT=shapely.STRtree(PL)
def nb(i,P):return sum(P.intersection(PL[j]).area for j in PT.query(P) if j!=i)
C=Counter();left=[]
def trim(h):
    """cuts the sides of the plot, never nearer than .25 m to the house"""
    a=h[10];x0,x1,z0,z1=-h[3]/2,h[3]/2,-h[4]/2,h[4]/2;lim=(min(a-h[5]/2-.25,0),max(a+h[5]/2+.25,0),min(h[7]-h[6]/2-.25,0),max(h[7]+h[6]/2+.25,0))
    b=[x0,x1,z0,z1];q=road(rect(*h[:3],*b))
    while q>.3:
        best=None
        for k in range(4):
            c=b[:];d=.25 if k%2==0 else -.25;c[k]+=d
            if (d>0 and c[k]>lim[k]) or (d<0 and c[k]<lim[k]):continue
            n=road(rect(*h[:3],*c));l=(b[3]-b[2]) if k<2 else (b[1]-b[0]);g=(q-n)/(l*.25)
            if best is None or g>best[0]:best=(g,k,c,n)
        if best is None or best[0]<.01:break
        b,q=best[2],best[3]
    if b==[x0,x1,z0,z1]:return q
    cx,cz=(b[0]+b[1])/2,(b[2]+b[3])/2;c,s=math.cos(h[2]),math.sin(h[2]);h[0]=round(h[0]+c*cx-s*cz,2);h[1]=round(h[1]+s*cx+c*cz,2);h[3]=round(b[1]-b[0],2);h[4]=round(b[3]-b[2],2);h[7]=round(h[7]-cz,2);h[10]=round(h[10]-cx,2);return q
for i,h in enumerate(H):
    if not h or not h[3]>0:continue
    if road(plot(h))<=1:continue
    if len(h)>15 and h[15] or h[9]==1:left.append((i,h[0],h[1],round(road(plot(h)),1),'by hand'));continue
    while len(h)<11:h.append(0)
    if road(body(h))>.3:
        o=nb(i,plot(h));best=None
        for r in np.arange(.5,6.1,.5):
            for a in np.arange(0,6.28,.3927):
                g=h[:];g[0]+=r*math.cos(a);g[1]+=r*math.sin(a)
                if road(body(g))<=.3 and nb(i,body(g))<.5:best=g;break
            if best:break
        if best:h[0],h[1]=round(best[0],2),round(best[1],2);C['moved']+=1
        else:
            while road(body(h))>.3 and min(h[5],h[6])>4.4:h[5]=round(h[5]*.94,2);h[6]=round(h[6]*.94,2)
            C['smaller']+=1
            if road(body(h))>.3:C['gone']+=1;left.append((i,h[0],h[1],'gone'));H[i]=None;PL[i]=shapely.Point(0,1e7);continue
    q=trim(h);C['cut']+=1;PL[i]=plot(h)
    if q>1:C['rest']+=1;left.append((i,h[0],h[1],round(q,1)))
print(C);print([l for l in left if abs(l[1])<900 and abs(l[2])<1000])
json.dump(H,open(W+'houses.json','w'),separators=(',',':'))
