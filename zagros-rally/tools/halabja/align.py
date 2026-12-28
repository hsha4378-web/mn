"""Every house looks at a street: straight to it, its door side ahead, a pavement of 1.2 m between it and the asphalt, all houses of an alley in one row.
A house in the middle of a block, which would look at the back of another one, gets a free place on a street close by or goes (its number stays empty)."""
import math,numpy as np
from shapely.geometry import Polygon,LineString,Point
from shapely.strtree import STRtree
from shapely.prepared import prep
PAVE=1.2
def plot(h,k=0,at=None):
    x0,z0,t=at or h[:3];c,s=math.cos(t),math.sin(t);w,d,x,z=(h[3],h[4],0,0) if h[3] else (h[5],h[6],h[10],h[7]);w,d=w/2-k,d/2-k
    return Polygon([(x0+c*(x+a*w)-s*(z+b*d),z0+s*(x+a*w)+c*(z+b*d)) for a,b in((-1,-1),(1,-1),(1,1),(-1,1))])
class Grid:                                                    # what stands already
    def __init__(s):s.g={}
    def cells(s,p):
        a,b,c,d=p.bounds
        for i in range(int(a//24),int(c//24)+1):
            for j in range(int(b//24),int(d//24)+1):yield i,j
    def add(s,i,p):
        for k in s.cells(p):s.g.setdefault(k,{})[i]=p
    def pop(s,i,p):
        for k in s.cells(p):s.g.get(k,{}).pop(i,None)
    def hit(s,p,me=None):
        seen=set()
        for k in s.cells(p):
            for i,q in s.g.get(k,{}).items():
                if i!=me and i not in seen:
                    seen.add(i)
                    if q.intersects(p):return True
        return False
def align(H,net,solid,late=(),only=None,reach=26,keep_=()):          # late: middles of houses that come after all others have their place
    # only (tools/straight.py): just these houses and shops may move, not further than reach; one that finds no place stays; the front line is that of the straight neighbours
    R=net.R;L=[(a,a+1) for a in range(len(R)-1) if net.ei[a]==net.ei[a+1] and .3<math.dist(R[a],R[a+1])<14]
    line=[LineString([R[a],R[b]]) for a,b in L];RT=STRtree(line);road=STRtree([l.buffer(net.hw[a]+.35,cap_style=2) for l,(a,b) in zip(line,L)]);RB=road.geometries
    SO=STRtree(solid) if solid else None;G=Grid();P={}
    clearof=lambda p:not any(RB[j].intersection(p).area>.8 for j in road.query(p)) and not(SO and any(solid[j].intersection(p).area>1 for j in SO.query(p)))
    def streets(x,z,far):                                      # the streets round a point, the nearest first: distance to the edge, foot, direction to it, half width
        out=[];c=Point(x,z)
        for j in RT.query(c.buffer(far)):
            a,b=L[j];p,q=R[a],R[b];e=q-p;l=np.hypot(*e);e=e/l;t=min(l,max(0,(x-p[0])*e[0]+(z-p[1])*e[1]));f=p+e*t;d=math.hypot(x-f[0],z-f[1])
            if d>far:continue
            n=np.array([-e[1],e[0]])
            if n@(f-(x,z))<0:n=-n
            out.append((d-net.hw[a],f,n,net.hw[a],e))
        return sorted(out,key=lambda o:o[0])
    def stand(h,f,n,hw,dep):                                   # place and turn of a plot of this depth before the point f of a street
        t=math.atan2(-n[0],n[1]);b=dep/2+hw+line_(f,n);return f[0]-n[0]*b,f[1]-n[1]*b,t
    GF=[];GT=[None]
    def line_(f,n):
        if not len(GF):return PAVE
        if GT[0] is None:
            from scipy.spatial import cKDTree
            GT[0]=cKDTree([g[:2] for g in GF])
        v=[GF[k][4] for k in GT[0].query_ball_point(f,30) if GF[k][2]*n[0]+GF[k][3]*n[1]>.97]
        return float(np.median(v)) if len(v)>1 else PAVE
    def front(h):return h[4]/2 if h[3] else h[7]+h[6]/2
    todo=[];count=dict(good=0,straight=0,turned=0,other=0,gone=0,far=0)
    for i,h in enumerate(H):
        if not h:continue
        if (h[9] and len(h)>14) if only is None else i not in only:P[i]=plot(h,.3);G.add(i,P[i]);continue      # shops read from the pictures stand where they were seen
        todo.append(i);P[i]=plot(h,.3)
        if tuple(h[:2]) not in late:G.add(i,P[i])
    def ahead(i,h):                                            # gap to the street before the door, the turn that is missing
        s,c=math.sin(h[2]),math.cos(h[2]);n=np.array([-s,c]);p=np.array(h[:2])+n*front(h);best=None
        for g,f,m,hw,e in streets(*p,30):
            if m@n<.55 or abs((f-p)@n)<abs((f-p)@np.array([c,s]))*.8:continue
            v=n@m;d=((f-p)@m)/v;ang=math.degrees(math.acos(min(1,v)));best=(d-hw/v,ang,f,m,hw,e);break
        if best is None:return None
        r=LineString([p+n*.4,p+n*max(.5,best[0])]);return None if G.hit(r,i) or SO and any(solid[j].intersects(r) for j in SO.query(r)) else best
    if only is not None:                                       # the lines that are there: fronts of straight houses
        for i,h in enumerate(H):
            if h and i not in only and not h[9]:
                a=ahead(i,h)
                if a and a[1]<3 and .5<a[0]<6:n=(-math.sin(h[2]),math.cos(h[2]));GF.append((h[0]+n[0]*front(h),h[1]+n[1]*front(h),*n,a[0]))
        for i,h in enumerate(H):                               # one that stands a step before or behind its row goes into it
            if not h or i in only or h[9]:continue
            a=ahead(i,h)
            if not a or a[1]>=3 or not .5<a[0]<6:continue
            n=np.array([-math.sin(h[2]),math.cos(h[2])]);dv=a[0]-line_(np.array(h[:2])+n*(front(h)),n)
            if not .6<abs(dv)<3.5 or i in keep_:continue
            o=list(h);o[0],o[1]=round(h[0]+n[0]*dv,2),round(h[1]+n[1]*dv,2);p=plot(o,.3)
            if G.hit(p,i) or not clearof(p):continue
            G.pop(i,P[i]);H[i][:]=o;P[i]=p;G.add(i,p);count['line']=count.get('line',0)+1
    rest=[]
    new={i for i in todo if tuple(H[i][:2]) in late}
    for i in todo:
        h=H[i];a=None if i in new else ahead(i,h)
        if a and (.7<=a[0]<=2 if only is None else .4<=a[0]<=7 and not G.hit(P[i],i)) and a[1]<3 and clearof(P[i]):count['good']+=1
        else:rest.append((2 if i in new else 0 if a else 1,abs(a[0]) if a else 0,i))
    for bad,_,i in sorted(rest):
        h=H[i];G.pop(i,P[i]);old=h[2];S=streets(h[0],h[1],48);done=False
        # no street at all close by: a house of a village stays as it is
        if not S and G.hit(P[i],i) and only is None:H[i]=None;count['gone']+=1;continue
        if not S:G.add(i,P[i]);count['far']+=1;continue
        W,D,w,d=h[3],h[4],h[5],h[6];seen=[]
        for g,f,n,hw,e in S:
            if any(math.dist(f,q)<3 for q in seen):continue
            seen.append(f)
            if len(seen)>9:break
            t=math.atan2(-n[0],n[1]);q=round((t-old)/(math.pi/2))%2
            for sw in((0,) if h[9] else (q,1-q) if W else (q,)):
                X,Y=(D,W) if sw else (W,D);u,v=(d,w) if sw else (w,d)
                for k in((1,) if h[9] else (1,.86,.74)):
                    for m in(0,1.2,-1.2,2.5,-2.5,4,-4,6,-6,9,-9,12,-12):
                        o=list(h);o[3],o[5]=round(X*k,2),round(u*k,2);o[4],o[6]=Y,v
                        if W and(o[3]<5.5 or o[4]<6):continue
                        if not W and o[5]<4:continue
                        if sw or k<1:o[10]=0;o[7]=round(max(0,(Y-v)/2-2.6),2) if W else 0
                        fr=o[4]/2 if o[3] else o[7]+o[6]/2;ft=f+e*m;o[0],o[1],o[2]=stand(o,ft,n,hw,2*fr);p=plot(o,.3)
                        if only is not None and math.dist(o[:2],h[:2])>reach:continue
                        # the way from the door to the street
                        if G.hit(p,i) or not clearof(p):continue
                        c=np.array(ft)-n*(hw+.2);r=LineString([np.array(o[:2])+n*(fr+.1),c])
                        if G.hit(r,i):continue
                        o[0],o[1],o[2]=round(o[0],2),round(o[1],2),round(o[2]%(2*math.pi),3);H[i][:]=o;done=True;break
                    if done:break
                if done:break
            if done:break
        if not done and only is not None:G.add(i,P[i]);count['stays']=count.get('stays',0)+1;continue
        if not done:H[i]=None;count['gone']+=1;continue
        P[i]=plot(H[i],.3);G.add(i,P[i]);dt=abs((H[i][2]-old+math.pi)%(2*math.pi)-math.pi);count['other' if bad else 'turned' if dt>.8 else 'straight']+=1
    return count
