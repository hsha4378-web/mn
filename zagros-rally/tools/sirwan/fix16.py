# The road from Sirwan to Said Sadiq, as fix15.py does it for the one to Halabja: no small bends or humps, both carriageways side by side at an even distance and at one height.
#   fix16.py <map folder>       after fix15.py. Happens once (map.json city.fix16). All of it is reckoned with z turned round, so that the road runs towards larger z.
import sys,json,math,numpy as np,shapely,shapely.affinity
from shapely.geometry import LineString as LS,Point
from scipy.spatial import cKDTree
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix16'):sys.exit('fix16 is already in the map')
R[:,1]*=-1
for n in N:n[1]=-n[1]
A=[883,884,887,996,993,5003,989,1025,969,970,4911,971,961,962,1185,1186,1187,1188,1189,1190,1191,1192,1193,1194,1195,1196,1197,1198,1199,1200,1201,1202,1203,1305,1306,1307,1308,1309,1310,1311,1312,1264,1265]
B=[1266,1313,1314,1315,1316,1317,1318,1319,1320,1321,1304,1338,1339,1342,1343,1344,1345,1204,1205,1206,1207,1208,1209,1210,1211,963,964,965,966,967,972,973,974,4825,1045,975,1026,988,1005,5004,997,885,882]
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
# smoothed twice, so that real curves are not cut short
m=np.array(m);g1=np.stack([smooth(m[:,k],90,ST) for k in(0,1)],1);c=2*g1-np.stack([smooth(g1[:,k],90,ST) for k in(0,1)],1);print('centre moves at most %.1f m'%np.hypot(*(c-m)[m[:,1]<3800].T).max());L=LS(c);S=np.arange(0,L.length,2.)
at=lambda u:np.array(L.interpolate(u).coords[0]);Q=np.array([at(u) for u in S]);T=np.gradient(Q,axis=0);T/=np.hypot(*T.T)[:,None];X=np.stack([-T[:,1],T[:,0]],1)
def cut(l,p_,s,h):
    o=[];y=[];w=[]
    for p,x in zip(Q,X):
        k=l.intersection(LS([p-x*45,p+x*45]));pts=[k] if k.geom_type=='Point' else [v for v in getattr(k,'geoms',[]) if v.geom_type=='Point']
        if not pts:o.append(np.nan);y.append(np.nan);w.append(np.nan);continue
        v=min(pts,key=lambda v:v.distance(Point(p)));u=l.project(v);o.append((np.array(v.coords[0])-p)@x);y.append(np.interp(u,s,p_[:,2]));w.append(h[min(np.searchsorted(s,u),len(h)-1)])
    i=np.arange(len(o));f=lambda v:np.interp(i,i[~np.isnan(v)],np.array(v)[~np.isnan(v)]);return f(np.array(o)),f(np.array(y)),f(np.array(w))
oa,ya,wa=cut(la,a,sa,ha);ob,yb,wb=cut(lb,b,sb,hb);sg=np.sign(np.median(oa));assert (np.sign(oa)==sg).all() and (np.sign(ob)==-sg).all()
z=Q[:,1];ramp=lambda v:np.clip(v,0,1);sm=lambda t:t*t*(3-2*t);end=sm(ramp((4060-z)/260));on=sm(ramp((z-790)/90))*end;oy=sm(ramp((z-740)/160))*end
med=abs(oa-ob)-wa-wb;k=(z>800)&(z<3800);print('median was %.1f to %.1f m, middle %.1f'%(med[k].min(),med[k].max(),np.median(med[k])))
HW=5.0;MED=3.5+(np.clip(np.median(med[z>1500]),4.1,9)-3.5)*sm(ramp((z-900)/600));print('now',MED[-1])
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
def mv(q,k):x,y=disp(q[k],-q[k+1]);q[k],q[k+1]=round(x,2),round(-y,2)
def deep(o):           # every pair of numbers in a list of points
    if len(o)>=2 and all(isinstance(v,(int,float)) for v in o[:2]):mv(o,0)
    else:
        for v in o:
            if isinstance(v,list):deep(v)
t=C['trees'];n=0
for i in range(0,len(t),3):
    if t[i+1]<-700:mv(t,i)
for q in J['zip']['sc']:
    if q[2]<-700:
        mv(q,1);n+=1
        for w in q[4:]:
            if isinstance(w,list) and w and (isinstance(w[0],list) or len(w)==2 and all(isinstance(v,(int,float)) for v in w)):deep(w)
for q in J['bazaar']['tr']+J['bazaar']['pr']:
    if isinstance(q[2],(int,float)) and q[2]<-700:mv(q,1)
for q in J['bazaar']['cars']:
    if q[1]<-700:mv(q,0)
for q in J['bazaar']['can']:
    if q[1][0][1]<-700:deep(q[1])
asph=shapely.union_all([LS(R[O[i]:O[i+1],:2]).buffer(E[i][4]+.3,cap_style='flat') for i in big]);shapely.prepare(asph)
for i in range(0,len(t),3):
    if t[i+1]<-700 and asph.contains(Point(t[i],-t[i+1])):print('tree on the road',t[i:i+2])
for i,h in enumerate(H):
    if h and i not in J['drop'] and h[3] and h[1]<-700 and KT.query((h[0],-h[1]))[0]<60:
        cs,sn=math.cos(h[2]),-math.sin(h[2]);p=shapely.Polygon([(h[0]+cs*x*h[3]/2+sn*y*h[4]/2,-(h[1]-sn*x*h[3]/2+cs*y*h[4]/2)) for x,y in((-1,-1),(1,-1),(1,1),(-1,1))])
        if asph.intersects(p) and asph.intersection(p).area>.3:
            # a house that would stand on the road moves back from it
            free=shapely.union_all([LS(R[O[e]:O[e+1],:2]).buffer(E[e][4]+1.5) for e in range(len(E)) if E[e][3]>1 and np.hypot(*(R[O[e]:O[e+1],:2]-(h[0],-h[1])).T).min()<120]+[asph.buffer(3)])
            d,g=next((d,g) for d in np.arange(1,60,1.) for g in np.arange(0,6.28,.2) if shapely.affinity.translate(p,math.cos(g)*d,math.sin(g)*d).distance(free)>0)
            h[0]=round(h[0]+math.cos(g)*d,2);h[1]=round(h[1]-math.sin(g)*d,2);print('house',i,'moved back',d)
print('moved',n,'nodes',len(nn),'points',len(near));C['fix16']=1
# two turning loops ran along inside both carriageways: now each is the short cut through the median that it stands for
P=[R[O[i]:O[i+1]] for i in range(len(E))]
for i in(960,968):
    q=P[i];P[i]=np.array([q[0]*(1-u)+q[-1]*u for u in np.linspace(0,1,len(q))],'<f4');P[i][:,3]=0      # as many points as before: the surface (city.sf) is kept point by point
P[966]=P[966].copy();P[966][:,3]=0      # the little stream goes through a pipe: at the ends of the bridge there was a dip of 25 cm
R=np.concatenate(P);C['under']=[i for i in C['under'] if i not in(960,968)]
R[:,1]*=-1
for n in N:n[1]=-n[1]
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);wr('houses.json',H);R.tofile(W+'roads.bin')
