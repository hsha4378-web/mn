# Corrections 12: the yards north of the Basharat road (codes 375-424 to 369-440) reach the verge, all their walls in one line,
# and the few houses near code 350-354 get a walled garden, horses and dogs.  python3 fix12.py <www/map/sirwan>
import json,math,sys,numpy as np
from shapely.geometry import Point,LineString,Polygon
from shapely.ops import unary_union
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));H=json.load(open(W+'houses.json'));C=M['city'];E=M['edges']
if C.get('fix12'):sys.exit('fix12 is done')
R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E]);ed=lambda i:[tuple(map(float,p)) for p in R[O[i]:O[i+1],:2]]
OFF=11.6      # from the middle of the road: 7 m of verge
def plot(h):
    c,s=math.cos(h[2]),-math.sin(h[2]);return Polygon([(h[0]+c*a*h[3]/2+s*b*h[4]/2,h[1]-s*a*h[3]/2+c*b*h[4]/2) for a,b in((-1,-1),(1,-1),(1,1),(-1,1))])
P=[]
for i in(674,673,672,671,670,640,639,638):
    q=ed(i);q=q if q[0][0]<q[-1][0] else q[::-1];P+=q if not P else q[1:]
road=LineString(P);line=min((road.parallel_offset(OFF,s) for s in('left','right')),key=lambda l:l.centroid.y)
if line.coords[0][0]>line.coords[-1][0]:line=LineString(line.coords[::-1])
# the yellow house has its own wall in front: bring that wall to the line
h=H[237];c,s=math.cos(h[2]),-math.sin(h[2]);f=Point(h[0]+s*h[4]/2,h[1]+c*h[4]/2);d=OFF-road.distance(f);print('yard of 237 shorter by',round(d,2));h[4]=round(h[4]-d,2);h[0]=round(h[0]-s*d/2,2);h[1]=round(h[1]-c*d/2,2);h[7]=round(h[7]+d/2,2)
WL=J['bazaar']['wl'];new=[];col={'b':[.6,.6,.57],'g':[.20,.34,.36],'r':[.30,.09,.05]}
def wall(a,b,h=1.6,g=()):
    if math.dist(a,b)>.5:WL.append([[round(v,2) for v in a],[round(v,2) for v in b],h,'block',None,[list(x) for x in g]]);new.append(LineString([a,b]))
def run(l,g=None):      # along a line; one gate, as far along as told
    l=l.simplify(.25);p=list(l.coords);u=0
    for a,b in zip(p,p[1:]):
        k=math.dist(a,b);G=[]
        if g and u<=g[0]<u+k:t=min(max(g[0]-u,.6),max(k-g[1]-.6,.6));G=[[round(t,2),round(t+g[1],2),g[2]]] if k>g[1]+1.2 else []
        wall(a,b,1.6,G);u+=k
lanes={i:LineString(ed(i)) for i in(3040,2839,3073,3139)};LG=3.5
houses=[plot(H[i]) for i in(236,237,238,241,242,243,244,245,5872,5875)]
x0,x1=153.5,306;cut=unary_union([l.buffer(LG) for l in lanes.values()]+[plot(H[237]).buffer(.15)])
clip=LineString([p for p in [line.interpolate(t) .coords[0] for t in np.arange(0,line.length,.5)] if x0<p[0]<x1]);parts=[g for g in getattr(clip.difference(cut),'geoms',[clip.difference(cut)]) if g.length>1.2];print('front',[(round(g.coords[0][0]),round(g.coords[-1][0]),round(g.length,1)) for g in parts])
for g in parts:run(g,(g.length*(.66 if g.length>40 else .4),3.4 if g.length>12 else 1.4,col['g' if g.length<20 else 'b']))
# the sides of the lanes, from the front line back to the houses
solid=unary_union([q.buffer(.1) for q in houses])
def side(i,sgn,far):
    l=lanes[i];l=l if l.coords[0][1]>l.coords[-1][1] else LineString(l.coords[::-1]);o=l.parallel_offset(LG,'left' if sgn<0 else 'right');o=o if o.coords[0][1]>o.coords[-1][1] else LineString(o.coords[::-1])
    z=[o.interpolate(t) for t in np.arange(0,o.length,.5)];z=[p for p in z if road.distance(p)>=OFF-.3 and p.y>far]
    out=[]
    for p in z:
        if solid.contains(p):break
        out.append(p.coords[0])
    if len(out)>2:run(LineString(out))
    return out[-1] if out else None
side(3040,-1,-386);a=side(3040,1,-398);side(2839,-1,-392);side(2839,1,-399);side(3073,-1,-400);side(3073,1,-404);side(3139,-1,-432)
q=plot(H[244]);t=min(q.exterior.coords,key=lambda p:math.dist(p,a));wall(a,t)
# ── the houses with the horses: a garden wall round the corner, a horse and dogs in the yards ──
def corner(i,j):return plot(H[i]).exterior.coords[j]
A=min(plot(H[770]).exterior.coords,key=lambda p:p[1]);B=min(plot(H[768]).exterior.coords,key=lambda p:p[1]-.8*p[0])
st=min((LineString(ed(i)) for i in range(len(E)) if E[i][2]>1),key=lambda l:l.distance(Point(-551,-617)));u=st.project(Point(A));q=np.array(st.interpolate(u).coords[0]);v=np.array(A)-q
print('street',round(float(np.hypot(*v)),1),A,B)
for i in(768,770,771,772,5595):H[i][15]['y']=['b'];H[i][15]['yh']=1.6
w1=st.parallel_offset(5.6,'left');w2=st.parallel_offset(5.6,'right');w=w1 if w1.distance(Point(A))<w2.distance(Point(A)) else w2
lane=min((LineString(ed(i)) for i in range(len(E)) if LineString(ed(i)).distance(Point(-538,-615))<9 and LineString(ed(i)).distance(st)<1 and E[i][2]<=2 and LineString(ed(i)).distance(Point(-520,-590))<9),key=lambda l:l.distance(Point(-520,-590)))
k0=w.project(Point(A));side_=lane.buffer(4.6);sg=1 if Point(w.interpolate(k0+5)).x>w.interpolate(k0).x else -1;pts=[w.interpolate(k0).coords[0]]
for n in range(1,80):
    p=w.interpolate(k0+sg*n*.5)
    if side_.contains(p):break
    pts.append(p.coords[0])
print('garden',pts[0],pts[-1]);wall(A,pts[0]);run(LineString(pts),(4,1.3,[.36,.05,.04]));wall(pts[-1],B)
gar=Polygon([A,*pts,B]) if len(pts)>1 else Polygon();g=gar.centroid;print('garden area',round(gar.area),g)
def yard(i):h=H[i];c,s=math.cos(h[2]),-math.sin(h[2]);f=h[4]/2-(h[4]/2-h[7]-h[6]/2)/2;return [round(h[0]+s*f,1),round(h[1]+c*f,1)]
C['beasts']=[['horses',round(g.x,1),round(g.y,1),2,6],['horses',*yard(768),1,4],['dogs',*yard(5595),2,5],['dogs',*yard(770),1,4],['dogs',round(g.x,1),round(g.y,1),1,4]];print(C['beasts'])
for a,b,s in((.3,.35,1.0),(.7,.3,.95)):
    p=np.array(pts[0])*(1-a)+np.array(pts[-1])*a;q=np.array(A)*(1-a)+np.array(B)*a;p=p*(1-b-.1)+q*(b+.1);J['bazaar']['tr'].append(['pine' if a<.5 else 'fruit',round(float(p[0]),2),round(float(p[1]),2),s])
# ── nothing in the walls, no old wire fence before them ──
band=unary_union(new).buffer(.9);T=np.array(C['trees'],float).reshape(-1,3);k=[t for t in T if not band.contains(Point(t[0],t[1]))];print('trees out of the walls',len(T)-len(k));C['trees']=[int(v) if float(v).is_integer() else round(float(v),2) for t in k for v in t]
north=lambda x,z:x0<x<x1+10 and road.distance(Point(x,z))<20 and z<road.interpolate(road.project(Point(x,z))).y
sc=J['zip']['sc'];n=len(sc);J['zip']['sc']=[q for q in sc if not(q[0]=='wire' and north(q[1],q[2]))];print('wires',n-len(J['zip']['sc']),'walls',len(new))
C['fix12']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);wr('houses.json',H)
