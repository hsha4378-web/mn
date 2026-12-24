# The main street: its median straight and of one width from the north end of the town past the nursery, both carriageways equally wide; rails, kerbs, trees and side streets come along. As told by the person who lives there and as the satellite picture shows it.
#   fix13.py <map folder>       after fix12.py. Happens once (map.json city.fix13).
import sys,json,math,numpy as np,shapely
from shapely.geometry import LineString as LS,Point
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix13'):sys.exit('fix13 is already in the map')
MED,HW=4.1,4.7
D=[i for i,e in enumerate(E) if e[2]==4 and e[5]==1]
def chain(s,end):
    c=[s]
    while E[c[-1]][1]!=end:c.append(next(i for i in D if E[i][0]==E[c[-1]][1] and i not in c))
    return c
A=chain(975,1794);B=chain(202,733)
def prof(c):
    p=[];h=[]
    for i in c:
        q=R[O[i]:O[i+1],:2].astype(float).tolist();k=1 if p else 0;p+=q[k:];h+=[E[i][4]]*(len(q)-k)
    p=np.array(p);return p,np.array(h),np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))]
a,ha,sa=prof(A);b,hb,sb=prof(B);la,lb=LS(a),LS(b)
# the middle of the two, smoothed
m=[]
for u in np.arange(30,la.length-20,4):
    p=np.array(la.interpolate(u).coords[0]);q=np.array(lb.interpolate(lb.project(Point(p))).coords[0]);m.append((p+q)/2)
m=np.array(m);g=np.exp(-.5*(np.arange(-24,25)*4/32)**2);g/=g.sum();pad=lambda v:np.r_[2*v[0]-v[24:0:-1],v,2*v[-1]-v[-2:-26:-1]]
c=np.stack([np.convolve(pad(m[:,k]),g,'valid') for k in(0,1)],1);L=LS(c);S=np.arange(0,L.length,2.)
at=lambda u:np.array(L.interpolate(u).coords[0]);T=[at(min(u+3,L.length))-at(max(u-3,0)) for u in S];T=np.array([t/np.hypot(*t) for t in T]);Q=np.array([at(u) for u in S]);X=np.stack([-T[:,1],T[:,0]],1)
def cut(l,s,h):      # how far from the middle a carriageway lies, and its half width there
    o=[];w=[]
    for p,x in zip(Q,X):
        k=l.intersection(LS([p-x*25,p+x*25]));pts=[k] if k.geom_type=='Point' else [y for y in getattr(k,'geoms',[]) if y.geom_type=='Point']
        if not pts:o.append(np.nan);w.append(np.nan);continue
        y=min(pts,key=lambda y:y.distance(Point(p)));o.append((np.array(y.coords[0])-p)@x);w.append(h[min(np.searchsorted(s,l.project(y)),len(h)-1)])
    o=np.array(o);w=np.array(w);i=np.arange(len(o));k=~np.isnan(o);return np.interp(i,i[k],o[k]),np.interp(i,i[k],w[k])
oa,wa=cut(la,sa,ha);ob,wb=cut(lb,sb,hb);sg=np.sign(np.median(oa));assert (np.sign(oa)==sg).all() and (np.sign(ob)==-sg).all()
z=Q[:,1];ramp=lambda v:np.clip(v,0,1);on=ramp((z+850)/50)*ramp((760-z)/50)
# half widths: 4.7 between the two big crossings, as before (5) outside
nw=np.where((z>-795)&(z<189),HW,5.0);med=abs(oa-ob)-wa-wb;print('median was %.1f to %.1f m wide'%(med[on>.9].min(),med[on>.9].max()))
P0=np.stack([-abs(oa)-wa-14,-abs(oa)-wa,-abs(oa)+wa,abs(ob)-wb,abs(ob)+wb,abs(ob)+wb+14],1);P1=P0.copy()
P1[:,2]=-MED/2;P1[:,3]=MED/2;P1[:,1]=-MED/2-2*nw;P1[:,4]=MED/2+2*nw;P1=P0+(P1-P0)*on[:,None]
from scipy.spatial import cKDTree
KT=cKDTree(Q)
def disp(x,y,far=True):
    d,i=KT.query((x,y))
    if d>60 or on[i]==0:return x,y
    r=np.array((x,y))-Q[i];u=r@T[i];t=(r@X[i])*-sg;j=min(max(i+u/2,0),len(Q)-1);j0=int(j);f=j-j0;j1=min(j0+1,len(Q)-1);p0=P0[j0]*(1-f)+P0[j1]*f;p1=P1[j0]*(1-f)+P1[j1]*f
    if t<=p0[0] or t>=p0[5] or not far and not p0[1]<t<p0[4]:return x,y
    k=(np.interp(t,p0,p1)-t)*-sg;return x+X[i][0]*k,y+X[i][1]*k
for i in range(len(R)):R[i,:2]=disp(*map(float,R[i,:2]))
for n in N:n[0],n[1]=[round(v,2) for v in disp(n[0],n[1])]
for i in A+B:
    q=R[(O[i]+O[i+1])//2];
    if -850<q[1]<760:E[i][4]=HW if -795<q[1]<189 else 5.0
def mv(q,k,far=True):q[k],q[k+1]=[round(v,2) for v in disp(q[k],q[k+1],far)]
t=C['trees']
for i in range(0,len(t),3):t[i],t[i+1]=[round(v,2) for v in disp(t[i],t[i+1])]
n=0
for q in J['zip']['sc']:
    o=q[1:3];mv(q,1);n+=o!=q[1:3]
    for w in q[4:6]:
        if isinstance(w,list) and len(w)==2 and all(isinstance(v,(int,float)) for v in w):mv(w,0)
for q in J['bazaar']['tr']+J['bazaar']['pr']:mv(q,1,q in J['bazaar']['tr'])
for q in J['bazaar']['cars']:mv(q,0)
# nothing built stands on the asphalt
asph=shapely.union_all([LS(R[O[i]:O[i+1],:2]).buffer(E[i][4]+.1,cap_style='flat') for i in A+B]);shapely.prepare(asph)
for i,h in enumerate(H):
    if h and i not in J['drop'] and h[3]:
        cs,sn=math.cos(h[2]),-math.sin(h[2]);p=shapely.Polygon([(h[0]+cs*x*h[3]/2+sn*y*h[4]/2,h[1]-sn*x*h[3]/2+cs*y*h[4]/2) for x,y in((-1,-1),(1,-1),(1,1),(-1,1))])
        if asph.intersects(p) and asph.intersection(p).area>.3:
            a_=asph.intersection(p).area;q=Point(h[0],h[1]);l=min((la,lb),key=lambda l:LS([l.interpolate(l.project(q)),q]).length);k=l.interpolate(l.project(q));v=np.array([h[0]-k.x,h[1]-k.y]);v/=np.hypot(*v)
            h[0]=round(h[0]+v[0]*.9,2);h[1]=round(h[1]+v[1]*.9,2);print('house off the road',i,round(a_,1))
for q in J['add']:
    if q and asph.contains(Point(q[0],q[1])):print('shop on the road',q[:3])
allr=shapely.union_all([LS(R[O[i]:O[i+1],:2]).buffer(E[i][4]-.1,cap_style='flat') for i in range(len(E)) if E[i][2]>=2 and E[i][3]>1]);k=len(J['zip']['sc'])
J['zip']['sc']=[q for q in J['zip']['sc'] if not(q[0]=='kb' and disp(q[1],q[2]) is not None and KT.query(q[1:3])[0]<40 and -850<q[2]<760 and allr.intersection(LS(q[4:6])).length>.4)];print('moved',n,'kerbs in the way',k-len(J['zip']['sc']))
C['fix13']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);wr('houses.json',H);R.tofile(W+'roads.bin')
