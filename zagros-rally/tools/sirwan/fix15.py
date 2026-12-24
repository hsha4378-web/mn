# The road from Sirwan to Halabja: straight, both carriageways side by side at an even distance and at one height, without the bends and humps that the survey of the map left in it.
#   fix15.py <map folder>       after fix14.py. Happens once (map.json city.fix15).
import sys,json,math,numpy as np,shapely
from shapely.geometry import LineString as LS,Point
from scipy.spatial import cKDTree
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix15'):sys.exit('fix15 is already in the map')
A=[406,208,209,1731,1732,1733,1734,1737,1767,1757,1761,1762,1763,1764,1765,1766,1746,1747,1799,1800,1801,1802,1803,13,14,15,16,17]
B=[12,18,1827,1804,1805,1806,1807,1808,1809,1810,1745,1750,1760,1758,1756,1736,1753,1738,1739,1723,1724,1725,202,203,204,205,206,207,411]
for c in(A,B):assert all(E[a][1]==E[b][0] for a,b in zip(c,c[1:]))
def prof(c):
    p=[];h=[]
    for i in c:
        q=R[O[i]:O[i+1]].astype(float).tolist();k=1 if p else 0;p+=q[k:];h+=[E[i][4]]*(len(q)-k)
    p=np.array(p);return p,np.array(h),np.r_[0,np.cumsum(np.hypot(*np.diff(p[:,:2],axis=0).T))]
a,ha,sa=prof(A);b,hb,sb=prof(B);la,lb=LS(a[:,:2]),LS(b[:,:2])
def smooth(v,sg,st):    # beyond the ends it goes on the way it goes there
    r=int(3*sg/st);g=np.exp(-.5*(np.arange(-r,r+1)*st/sg)**2);g/=g.sum();return np.convolve(np.r_[2*v[0]-v[r:0:-1],v,2*v[-1]-v[-2:-r-2:-1]],g,'valid')
ST=4;m=[]
for u in np.arange(0,la.length,ST):
    p=np.array(la.interpolate(u).coords[0]);q=np.array(lb.interpolate(lb.project(Point(p))).coords[0]);m.append((p+q)/2)
m=np.array(m);c=np.stack([smooth(m[:,k],110,ST) for k in(0,1)],1);L=LS(c);S=np.arange(0,L.length,2.)
at=lambda u:np.array(L.interpolate(u).coords[0]);Q=np.array([at(u) for u in S]);T=np.gradient(Q,axis=0);T/=np.hypot(*T.T)[:,None];X=np.stack([-T[:,1],T[:,0]],1)
def cut(l,p_,s,h):
    o=[];y=[];w=[]
    for p,x in zip(Q,X):
        k=l.intersection(LS([p-x*45,p+x*45]));pts=[k] if k.geom_type=='Point' else [v for v in getattr(k,'geoms',[]) if v.geom_type=='Point']
        if not pts:o.append(np.nan);y.append(np.nan);w.append(np.nan);continue
        v=min(pts,key=lambda v:v.distance(Point(p)));u=l.project(v);o.append((np.array(v.coords[0])-p)@x);y.append(np.interp(u,s,p_[:,2]));w.append(h[min(np.searchsorted(s,u),len(h)-1)])
    i=np.arange(len(o));f=lambda v:np.interp(i,i[~np.isnan(v)],np.array(v)[~np.isnan(v)]);return f(np.array(o)),f(np.array(y)),f(np.array(w))
oa,ya,wa=cut(la,a,sa,ha);ob,yb,wb=cut(lb,b,sb,hb);sg=np.sign(np.median(oa));assert (np.sign(oa)==sg).all() and (np.sign(ob)==-sg).all()
z=Q[:,1];ramp=lambda v:np.clip(v,0,1);sm=lambda t:t*t*(3-2*t);on=sm(ramp((z-740)/90));oy=sm(ramp((z-420)/300))
med=abs(oa-ob)-wa-wb;k=z>800;print('median was %.1f to %.1f m, middle %.1f'%(med[k].min(),med[k].max(),np.median(med[k])))
HW=5.0;MED=4.1+(np.clip(np.median(med[z>1500]),4.1,9)-4.1)*sm(ramp((z-900)/600));print('now',MED[-1])
P0=np.stack([-abs(oa)-wa-30,-abs(oa)-wa,-abs(oa)+wa,abs(ob)-wb,abs(ob)+wb,abs(ob)+wb+30],1);P1=P0.copy()
P1[:,2]=-MED/2;P1[:,3]=MED/2;P1[:,1]=-MED/2-2*HW;P1[:,4]=MED/2+2*HW;P1=P0+(P1-P0)*on[:,None]
y0=(ya+yb)/2;y1=smooth(y0,170,2);print('height: from the old at most %.1f m; steepest %.1f %%'%(abs(y1-y0)[z>720].max(),100*abs(np.gradient(y1,2))[z>720].max()))
KT=cKDTree(Q)
def loc(x,y):
    d,i=KT.query((x,y));r=np.array((x,y))-Q[i];u=r@T[i];t=(r@X[i])*-sg;j=min(max(i+u/2,0),len(Q)-1);j0=int(j);return d,i,t,j0,j-j0,min(j0+1,len(Q)-1)
def disp(x,y):
    d,i,t,j0,f,j1=loc(x,y)
    if d>80 or on[i]==0:return x,y
    p0=P0[j0]*(1-f)+P0[j1]*f;p1=P1[j0]*(1-f)+P1[j1]*f
    if t<=p0[0] or t>=p0[5]:return x,y
    k=(np.interp(t,p0,p1)-t)*-sg;return x+X[i][0]*k,y+X[i][1]*k
def lift(x,y,h):       # new height of a point of a road: the big road's own beside and on it, the old one from 90 m away
    d,i,t,j0,f,j1=loc(x,y);w=oy[i]
    if w==0 or d>110:return h
    g=1-sm(min(1,max(0,(abs(t)-22)/80)));n=y1[j0]*(1-f)+y1[j1]*f;o=(ya if t<0 else yb);o=o[j0]*(1-f)+o[j1]*f
    if abs(h-o)>3.5 and abs(t)>P0[j0][4]:return h
    return h+w*g*(n-o)
big=set(A+B);nn={}
for i,n in enumerate(N):
    if n[1]>380 and KT.query(n[:2])[0]<115:nn[i]=(disp(n[0],n[1]),lift(n[0],n[1],n[2]) if len(n)>2 else None)
for i,(p,h) in nn.items():
    N[i][0],N[i][1]=round(p[0],2),round(p[1],2)
    if h is not None:N[i][2]=round(h,2)
R0=R.copy();near=np.where((R[:,1]>380)&(KT.query(R[:,:2])[0]<115))[0]
for k in near:
    x,y,h=map(float,R[k,:3]);p=disp(x,y);w=1
    for i in(1754,1755):       # the ring round the gate stays where the gate stands; only its ends go along
        if O[i]<=k<O[i+1]:w=max(0,1-min(np.hypot(x-R0[O[i],0],y-R0[O[i],1]),np.hypot(x-R0[O[i+1]-1,0],y-R0[O[i+1]-1,1]))/30)
    R[k,:2]=x+(p[0]-x)*w,y+(p[1]-y)*w;R[k,2]=lift(x,y,h)
# a side road reaches the big one at the height of the big one
Y={}
for i in big:
    if E[i][1]!=E[i][0]:Y[E[i][0]]=float(R[O[i],2]);Y[E[i][1]]=float(R[O[i+1]-1,2])
for i,e in enumerate(E):
    if i in big or e[3]<2:continue
    q=R[O[i]:O[i+1]];u=np.r_[0,np.cumsum(np.hypot(*np.diff(q[:,:2].astype(float),axis=0).T))]
    if q[:,1].max()<700:continue
    for n,d in((e[0],u),(e[1],u[-1]-u)):
        if n in Y and N[n][1]>700:
            v=Y[n]-float(q[0 if d is u else -1,2])
            if abs(v)<3:q[:,2]+=v*(1-np.array([sm(min(1,max(0,(x-7)/38))) for x in d]))*(1 if u[-1]>45 else np.clip(1-d/u[-1],0,1))
for n,y in Y.items():
    if N[n][1]>700 and len(N[n])>2:N[n][2]=round(y,2)
for i in big:
    if R[(O[i]+O[i+1])//2,1]>830:E[i][4]=HW
def mv(q,k):q[k],q[k+1]=[round(v,2) for v in disp(q[k],q[k+1])]
t=C['trees'];n=0
for i in range(0,len(t),3):
    if t[i+1]>700:mv(t,i)
for q in J['zip']['sc']:
    if q[2]>700:
        mv(q,1);n+=1
        for w in q[4:6]:
            if isinstance(w,list) and len(w)==2 and all(isinstance(v,(int,float)) for v in w):mv(w,0)
for q in J['bazaar']['tr']+J['bazaar']['pr']:
    if q[2]>700:mv(q,1)
# the links that lie inside the big road go under it
G=shapely.union_all([LS(R[O[i]:O[i+1],:2]).buffer(E[i][4]+.9) for i in big]);shapely.prepare(G)
for i in(1830,1828,1749,1748):
    for k in range(O[i]+1,O[i+1]-1):
        if G.contains(Point(R[k,0],R[k,1])):R[k,2]-=.2
asph=shapely.union_all([LS(R[O[i]:O[i+1],:2]).buffer(E[i][4]+.3,cap_style='flat') for i in big]);shapely.prepare(asph)
for i in range(0,len(t),3):
    if t[i+1]>700 and asph.contains(Point(t[i],t[i+1])):print('tree on the road',t[i:i+2])
for i,h in enumerate(H):
    if h and i not in J['drop'] and h[3] and h[1]>700 and KT.query(h[:2])[0]<60:
        cs,sn=math.cos(h[2]),-math.sin(h[2]);p=shapely.Polygon([(h[0]+cs*x*h[3]/2+sn*y*h[4]/2,h[1]-sn*x*h[3]/2+cs*y*h[4]/2) for x,y in((-1,-1),(1,-1),(1,1),(-1,1))])
        if asph.intersects(p) and asph.intersection(p).area>.3:print('house on the road',i,h[:2],round(asph.intersection(p).area,1))
g=(z>2290)&(z<2470);print('at the gate the carriageways move at most %.1f m'%abs((P1-P0)[g][:,1:5]).max());print('moved',n,'nodes',len(nn),'points',len(near));C['fix15']=1;C['under']=[960,968,1830,1828,1749,1748]   # map.js: where the big road covers one of these, only the big road counts
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);R.tofile(W+'roads.bin')
