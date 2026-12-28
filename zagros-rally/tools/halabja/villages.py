"""Houses of the villages round Halabja (Anab, Jalila, Biawela and others) and at the edge of the town: read/villages.json has the outlines of
GlobalBuildingAtlas (ODbL) that no other house of the map covers, and a few points read from the air pictures. A long outline is a row of houses."""
import json,math,os,numpy as np
from shapely.geometry import Polygon
from shapely.strtree import STRtree
def houses(H,drop,more,PLACES,net,rnd,look,read):
    from align import plot
    have=[plot(h) for i,h in enumerate(H) if h and i not in drop]+[plot(h) for h in more];pl=[Polygon(p).buffer(3) for q in PLACES for p in [a['p'] for a in q['parts']]+[q.get('wall') or []] if len(p)>2]
    T=STRtree(have);S=STRtree(pl);LK=[(q[4:9]+['-']*5)[:5] for q in read if q[4] not in'x-' and q[7]!='-' and '2' not in q[8]];out=[]
    for x,z,t,w,d in json.load(open(os.path.dirname(os.path.abspath(__file__))+'/read/villages.json')):
        n=max(1,round(w/12.5));u=w/n;c,s=math.cos(t),math.sin(t)
        for k in range(n):
            a=(k-(n-1)/2)*u;X,Z=x+c*a,z+s*a;b=min(d,12);D=b+4.2;W=max(8,min(u,15));r=rnd(int(X),int(Z),'v')
            P=Polygon([(X-4,Z-4),(X+4,Z-4),(X+4,Z+4),(X-4,Z+4)])
            if any(have[j].intersects(P) for j in T.query(P)) or any(pl[j].intersects(P) for j in S.query(P)):continue
            q=list(LK[int(r*len(LK))]);q[4]=''.join(e for e in q[4] if e not in'2ut') or '-'
            out.append([round(X,2),round(Z,2),round(t,3),round(W,2),round(D,2),round(W-.6,2),round(max(6,b-.4),2),round(max(6,b-.4)/2+.4-D/2,2),2 if rnd(int(X),int(Z),'w')<.13 else 1,0,0,int(rnd(int(X),'g')*8),.5,None,0,0,look(q)])
    return out
