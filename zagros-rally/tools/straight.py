#!/usr/bin/env python3
"""All towns: no house or shop on the strip between the two carriageways of a road or on a street, and none that stands crooked, looks at its neighbour's wall or stands out of its row.

  python3 tools/straight.py sirwan|halabja|khurmal     changes map/<town>/houses.json (house numbers stay: a house keeps its place in the list); then the town's levels.mjs
"""
import sys,os,json,math,collections,numpy as np
HERE=os.path.dirname(os.path.abspath(__file__));sys.path[:0]=[HERE+'/halabja']
import facades as FC
from align import align,plot
from shapely.geometry import Polygon,LineString,Point
from shapely.strtree import STRtree
D=sys.argv[1];W=HERE+'/../app/src/main/assets/www/map/'+D+'/';M=json.load(open(W+'map.json'));R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4)
for e in M['edges']:
    if not e[4]:e[4]=[0,4.3,5.2,5.6,9][e[2]]
net=FC.Net(M['edges'],R);E=M['edges'];K=net.K;H=json.load(open(W+'houses.json'));solid=[];keep=set();out=set()
SEG=[(net.R[a],net.R[a+1],E[i]) for i in range(len(E)) for a in range(K[i],K[i+1]-1) if math.dist(net.R[a],net.R[a+1])>.01];LS=[LineString(s[:2]) for s in SEG];T=STRtree(LS)
def poly(p,b=0):
    g=Polygon(p).buffer(0) if len(p)>2 else LineString(p).buffer(.4);return g.buffer(b) if b else g
J=json.load(open(W+('places.json' if D=='sirwan' else 'centre.json')))
for q in J['places']:
    for a in q.get('parts',[]):solid.append(poly(a['p'],.4))
    if q.get('wall'):solid.append(poly(q['wall']))
    for k in('pave','court'):
        for a in q.get(k,[]):
            if isinstance(a,dict) and len(a.get('p',[]))>2:solid.append(poly(a['p']))
V=np.fromfile(W+'rivers.bin','<f4').reshape(-1,3);o=0
for hw,n in M['rivers']:
    if n>1:solid.append(LineString(V[o:o+n,:2]).buffer(hw+1.2))
    o+=n
if D=='sirwan':
    C=M['city'];out=set(J['drop'])
    for x,z,t,w,d in C['pens']:solid.append(plot([x,z,t,w,d],-1))
    for h in J['add']:
        if h:solid.append(plot(h))
    for n,p,*_ in J['parks']+J['pitch']:solid.append(poly(p))
    for t in C['bigtree']:solid.append(Point(t[0],t[1]).buffer(6))
    # places of the player's life, shops and stables that js/ knows by their metres: what stands there stays
    FIX=[(-201,-715),(-182,-697),(-164.1,-251.4),(-317.3,-280.6),(-19,-487),(-221.5,-108.5),(-241.2,-206.9),(-27,-158.3),(546,728),(-290,-308.6),(-187.8,-156.7),(-215,-790),(-125,-812),(-165,-985),(-262,-244),(-95,-360),(-150,-640),(-172,-668),(-118,-625),(-196,-706),(-329,-368)]+[tuple(q[1:3]) for q in J['own'] if len(q)>2 and all(isinstance(v,(int,float)) for v in q[1:3])]
    LINE=LineString([(-196.3,-862),(-204.4,-797.7),(-195.2,-776.9)]);AL=LineString([(-351.1,-579.7),(-424.3,-549.8)])
    for i,h in enumerate(H):
        if h and (h[9] or str(i) in J['shops'] or any(math.dist(h[:2],f)<16 for f in FIX) or LINE.distance(Point(h[:2]))<26 or AL.distance(Point(h[:2]))<24):keep.add(i)
HH=[None if i in out else h for i,h in enumerate(H)];cnt=collections.Counter();OLD=[tuple(h[:7]) if h else None for h in H]
# ── between two carriageways: both edges nearer than 5 m, the two running against each other
for i,h in enumerate(HH):
    if not h or i in keep:continue
    P=plot(h,.25);c=np.array(P.centroid.coords[0]);L=[]
    for j in T.query(P.buffer(12)):
        a,b,e=SEG[j]
        if len(e)<6 or not e[5]:continue
        d=(b-a)/math.dist(a,b);q=c-a;t=q@d;g=LS[j].distance(P)-e[4]
        if -1<t<math.dist(a,b)+1 and d[0]*q[1]-d[1]*q[0]<0 and g<5:L.append((d,abs(d[0]*q[1]-d[1]*q[0])-e[4]))
    if any(u[0]@v[0]<-.8 and u[1]+v[1]<14 for u in L for v in L):H[i]=HH[i]=None;cnt['between carriageways']+=1
def look():
    I=[i for i,h in enumerate(HH) if h];PL={i:plot(HH[i],.3) for i in I};PT=STRtree([PL[i] for i in I]);bad={}
    for i in I:
        h=HH[i];n=np.array([-math.sin(h[2]),math.cos(h[2])]);fr=h[4]/2 if h[3] else h[7]+h[6]/2;f=np.array(h[:2])+n*fr;w=[]
        r=LineString([f+n*.4,f+n*1.6])
        if any(I[t]!=i and PL[I[t]].intersects(r) for t in PT.query(r)):w.append('blocked')
        if any(I[t]!=i and PL[I[t]].intersection(PL[i]).area>2 for t in PT.query(PL[i])):w.append('in another')
        if sum(LS[t].buffer(SEG[t][2][4],cap_style=2).intersection(PL[i]).area for t in T.query(PL[i].buffer(9)))>1.5:w.append('on a street')
        b=None                                                 # the street it looks at: the nearest one more or less ahead
        for j in T.query(Point(f).buffer(24)):
            q=LS[j].interpolate(LS[j].project(Point(f)));v=np.array([q.x,q.y])-f;l=np.hypot(*v);g=l-SEG[j][2][4];a,c_,_=SEG[j];d=(c_-a)/math.dist(a,c_);an=math.degrees(math.asin(min(1,abs(n@d))))
            if l>.01 and v@n/l>.5 and (b is None or g<b[0]):b=(g,an)
        if b is None or b[0]>16:
            if T.query(Point(f).buffer(20),predicate='intersects').size:w.append('looks away')
        elif b[1]>3:w.append('crooked')
        if w:bad[i]=w
    return bad
def tell(t,b):print(t,dict(collections.Counter(w for v in b.values() for w in v)),'in all',len(b),'of',sum(1 for h in HH if h))
b=look();tell('before',b)
for n in range(3):
    only=set(b)-keep;old={i:tuple(HH[i][:3]) for i in only};print(' ',align(HH,net,solid,only=only,reach=(16,26,40)[n],keep_=keep));b=look();tell('round '+str(n+1),b)
# the rest where it is: along its street, on the side of its plot that is open, a little smaller if it must
from align import Grid
G=Grid();PL={i:plot(h,.3) for i,h in enumerate(HH) if h};[G.add(i,q) for i,q in PL.items()];SO=STRtree(solid)
def free(p):return not any(LS[j].buffer(SEG[j][2][4]+.3,cap_style=2).intersection(p).area>.8 for j in T.query(p.buffer(9))) and not any(solid[j].intersection(p).area>1 for j in SO.query(p))
for i in sorted(b,key=lambda i:-plot(HH[i]).area):
    if i in keep:continue
    h=HH[i];best=None;c=Point(h[:2]);js=[j for j in T.query(c.buffer(45)) if LS[j].distance(c)<45]
    for j in sorted(js,key=lambda j:LS[j].distance(c)-SEG[j][2][4])[:3]:
        a,b_,_=SEG[j];ba=math.atan2(b_[1]-a[1],b_[0]-a[0])
        for q in range(4):
            t=ba+q*math.pi/2;tn=(t-h[2]+math.pi)%(2*math.pi)-math.pi;sw=round(abs(tn)/(math.pi/2))%2
            if h[9] and abs(tn)>.8:continue
            for k in((1,) if h[9] else (1,.9,.8)):
                o=list(h);o[2]=round(t%(2*math.pi),3)
                if sw:o[3],o[4],o[5],o[6]=h[4],h[3],h[6],h[5]
                if sw or k<1:
                    for u in(3,4,5,6):o[u]=round(o[u]*k,2)
                    o[10]=0;o[7]=round(max(0,(o[4]-o[6])/2-2.6),2) if o[3] else 0
                p=plot(o,.3)
                if G.hit(p,i) or not free(p):continue
                n=np.array([-math.sin(o[2]),math.cos(o[2])]);f=np.array(o[:2])+n*(o[4]/2 if o[3] else o[7]+o[6]/2)
                if G.hit(LineString([f+n*.4,f+n*1.7]),i):continue
                r=LineString([f+n*.4,f+n*18]);w=0 if any(LS[u].intersects(r) for u in T.query(r)) else 1;w=(w,1-k,abs(tn))
                if best is None or w<best[0]:best=(w,o,p)
                break
    if best:G.pop(i,PL[i]);h[:]=best[1];PL[i]=best[2];G.add(i,PL[i]);cnt['in place']+=1
b=look();tell('in place',b)
# what still stands on a street or in another one goes; shops of the bazaar of Sirwan stay
for i in sorted(b,key=lambda i:plot(HH[i]).area):
    if i in keep or i not in b:continue
    if 'on a street' in b[i] or 'in another' in b[i] or 'blocked' in b[i] and D!='sirwan':
        p=plot(HH[i],.3);n=np.array([-math.sin(HH[i][2]),math.cos(HH[i][2])]);f=np.array(HH[i][:2])+n*(HH[i][4]/2 if HH[i][3] else HH[i][7]+HH[i][6]/2);r=LineString([f+n*.4,f+n*1.6]);near=[plot(h,.3) for j,h in enumerate(HH) if h and j!=i and abs(h[0]-HH[i][0])<45 and abs(h[1]-HH[i][1])<45]
        if 'on a street' in b[i] or any(q.intersection(p).area>2 or D!='sirwan' and q.intersects(r) for q in near):HH[i]=None;cnt['no place']+=1
tell('after',look());print('taken away',dict(cnt))
for i,h in enumerate(HH):
    if i in out:continue
    if h and D!='sirwan' and H[i] is not None and len(h)>13:h[13]=None
    H[i]=h
if '--dry' not in sys.argv and D=='sirwan':                       # no tree inside a house that has a new place
    from clear import base
    t=STRtree([base(h).buffer(.6) for i,h in enumerate(H) if h and tuple(h[:7])!=OLD[i]] or [Point(1e6,1e6)]);inn=lambda x,z:len(t.query(Point(x,z),predicate='intersects'))>0
    q=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);q[[not inn(x/4,z/4) for x,z,_ in q]].tofile(W+'trees.bin')
    M=json.load(open(W+'map.json'));l=M['city']['trees'];M['city']['trees']=[v for i in range(0,len(l),3) if not inn(l[i],l[i+1]) for v in l[i:i+3]];json.dump(M,open(W+'map.json','w'),ensure_ascii=False,separators=(',',':'))
if '--dry' not in sys.argv:json.dump(H,open(W+'houses.json','w'),ensure_ascii=False,separators=(',',':'))
