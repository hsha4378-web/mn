# After the roads were widened: whatever was left standing on the asphalt (marker posts, canopies, a price board, goods, trees) goes to the side of the road, and the painted kerb lies tight against the asphalt.
#   fix14.py <map folder>       after fix13.py. Happens once (map.json city.fix14).
import sys,json,numpy as np,shapely
from shapely.geometry import LineString as LS,Point
from collections import Counter
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix14'):sys.exit('fix14 is already in the map')
I=[i for i,e in enumerate(E) if e[2]>=2 and e[3]>1];L=[LS(R[O[i]:O[i+1],:2].astype(float)) for i in I];HW=[E[i][4] for i in I];T=shapely.STRtree(L);BIG=[E[i][2]==4 for i in I]
def side(x,z,big=False):     # distance from the nearest edge of asphalt (minus: on it) and the way off it
    p=Point(x,z);b=(1e9,0,0)
    for j in T.query(p.buffer(14)):
        if big and not BIG[j]:continue
        l=L[j];s=l.project(p);q=l.interpolate(s);d=l.distance(p)
        if d-HW[j]<b[0]:
            if d>.05:v=((x-q.x)/d,(z-q.y)/d)
            else:a=l.interpolate(max(0,s-1));c=l.interpolate(min(l.length,s+1));n=np.hypot(c.x-a.x,c.y-a.y);v=((c.y-a.y)/n,-(c.x-a.x)/n)
            b=(d-HW[j],*v)
    return b
N=Counter()
def off(q,k,m,lim,name,big=False):   # to m metres beside the asphalt when nearer than lim
    x,z=q[k],q[k+1]
    for _ in range(6):
        d,u,v=side(x,z,big)
        if d>=lim:break
        x+=u*(m-d);z+=v*(m-d)
    if (x,z)!=(q[k],q[k+1]):
        if side(x,z,big)[0]<lim-.02:N[name+' stuck']+=1;return
        N[name]+=1;q[k],q[k+1]=round(x,2),round(z,2)
B=J['bazaar'];sc=J['zip']['sc']
for q in sc:
    if q[0]=='del':off(q,1,.5,.35,'post')
    elif q[0] in('chev','cage','mast'):off(q,1,.6,.35,q[0],True)
    elif q[0]=='bill':off(q,1,q[4]/2+.4,q[4]/2,'bill',True)
t=C['trees']
for i in range(0,len(t),3):
    if abs(t[i])<1200 and -4000<t[i+1]<1300 and side(t[i],t[i+1])[0]<0:
        q=[t[i],t[i+1]];off(q,0,1,.1,'tree');t[i],t[i+1]=q
for q in B['tr']:off(q,1,.7,.3,'street tree')
for q in B['pr']:off(q,1,.4,.1,'goods')
for q in B['sp']:off(q,0,.5,.1,'pole')
for p in J['places']:
    for q in p.get('board') or []:off(q,0,1.6,1.3,'board',True)
for c in B['can']:
    P=c[1];d=[side(*p,True) for p in P];w=min(d)
    if w[0]>=.1:continue
    if max(v[0] for v in d)<3.6 and P[0][1]<-850:       # it stands by itself: moved as a whole
        for p in P:p[0]=round(p[0]+w[1]*(.6-w[0]),2);p[1]=round(p[1]+w[2]*(.6-w[0]),2)
        N['canopy moved']+=1
    else:                                               # a shop's: cut short at the pavement
        for p in P:off(p,0,.3,.1,'canopy corner',True)
# kerb blocks: half on the edge of the asphalt, no earth between
for q in sc:
    if q[0]=='kb':
        for p in q[4:6]:
            d,u,v=side(*p,True);k=.13*max(0,min(1,1.5-abs(d)))
            if d<1.5:p[0]=round(p[0]-u*(k+(d if abs(d)<.3 else 0)),3);p[1]=round(p[1]-v*(k+(d if abs(d)<.3 else 0)),3)
        q[1]=round((q[4][0]+q[5][0])/2,2);q[2]=round((q[4][1]+q[5][1])/2,2);N['kerb']+=1
# two links lie inside the big road for part of their way: under it there
for i in(960,968):
    U=shapely.union_all([l.buffer(h+.9) for l,h,j in zip(L,HW,I) if BIG[I.index(j)] and j not in(960,968) and l.distance(L[I.index(i)])<1])
    for k in range(O[i]+1,O[i+1]-1):
        if U.contains(Point(R[k,0],R[k,1])):R[k,2]-=.2;N['link']+=1
print(dict(N));C['fix14']=1
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);R.tofile(W+'roads.bin')
