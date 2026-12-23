# The Gate of Halabja south-east of Sirwan: puts the two carriageways, the ring road and the opening in the median where the picture has them.
#   gate.py <map folder>        runs once (map.json city.gate)
# Everything is written in the frame of the gate: u to the right and v away from the town, in metres from the middle of the ring.
import sys,json,math,numpy as np
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));C=M['city']
if C.get('gate'):sys.exit('done before')
R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges'];N=M['nodes'];O=np.cumsum([0]+[e[3] for e in E]);sf=C['sf'];l=math.hypot(.382,.924);ax,az=.382/l,.924/l;cx,cz=973.5,2396.5
to=lambda u,v:(cx+u*az+v*ax,cz-u*ax+v*az);fr=lambda x,z:((x-cx)*az-(z-cz)*ax,(x-cx)*ax+(z-cz)*az)
P=[R[O[i]:O[i+1]].copy() for i in range(len(E))];S=[sf[O[i]:O[i+1]] for i in range(len(E))]
old=np.concatenate([P[i] for i in(1737,1738,1755,1756,1757,1758,1759,1760,1763,1764,1769)])
def y(x,z):d=np.hypot(old[:,0]-x,old[:,1]-z)+.5;k=np.argsort(d)[:4];w=1/d[k]**2;return float((old[k,2]*w).sum()/w.sum())
def curve(p,st=6.5):# through all the points, evenly spaced
    p=np.array(p,float);q=np.vstack([2*p[0]-p[1],p,2*p[-1]-p[-2]]);o=[]
    for i in range(1,len(q)-2):
        a,b,c,d=q[i-1:i+3];t0=0;t1=np.hypot(*(b-a))**.5;t2=t1+np.hypot(*(c-b))**.5;t3=t2+np.hypot(*(d-c))**.5
        for t in np.linspace(t1,t2,24,endpoint=False):
            A1=(t1-t)/t1*a+t/t1*b;A2=(t2-t)/(t2-t1)*b+(t-t1)/(t2-t1)*c;A3=(t3-t)/(t3-t2)*c+(t-t2)/(t3-t2)*d;B1=(t2-t)/t2*A1+t/t2*A2;B2=(t3-t)/(t3-t1)*A2+(t-t1)/(t3-t1)*A3;o.append((t2-t)/(t2-t1)*B1+(t-t1)/(t2-t1)*B2)
    o=np.array(o+[p[-1]]);s=np.r_[0,np.cumsum(np.hypot(*np.diff(o,axis=0).T))];n=max(2,round(s[-1]/st));g=np.linspace(0,s[-1],n+1);return np.c_[np.interp(g,s,o[:,0]),np.interp(g,s,o[:,1])]
def put(i,p,a,b,hw,one=1,st=6.5):
    q=curve(p,st);w=[to(*v) for v in q];P[i]=np.array([[x,z,y(x,z),0] for x,z in w],'f4');S[i]='0'*len(w);E[i][:]=[a,b,4,len(w),hw,one]
def node(i,u,v):x,z=to(u,v);h=y(x,z);N[i]=[round(x,2),round(z,2),round(h,2)]+N[i][3:]
F=lambda i,k:fr(*P[i][k][:2])
a0,b0,e0,f0,g0=F(1738,0),F(1737,-1),F(1764,-1),F(1762,0),F(4357,-1)
node(2151,-8.1,-62);node(2163,9.5,-64);node(2174,-6,62);node(2189,-5.9,84);node(2209,14.6,64);node(2249,16.6,162);node(2139,8.5,-160)
u1,u2=len(N),len(N)+1;N.append([0,0,0]+N[2183][3:]);N.append([0,0,0]+N[2183][3:]);node(u1,8.2,-96);node(u2,-7.7,-93)
L=4.6
put(1738,[a0,(-12.8,-200),(-12.1,-165),(-11,-138),(-8.7,-113),(-7.7,-93)],2102,u2,4.4)
put(1769,[(-7.7,-93),(-7.7,-78),(-8.1,-62)],u2,2151,L)
put(1759,[(-8.1,-62),(-9.2,-35),(-9.8,-12),(-9.9,4),(-8.9,18),(-7,31),(-6.1,45),(-6,62)],2151,2174,L)
put(1763,[(-6,62),(-5.9,73),(-5.9,84)],2174,2189,L)
put(1764,[(-5.9,84),(-6,110),(-5.8,140),(-5.2,170),(-3.2,193),e0],2189,2254,4.4)
put(1760,[(16.6,162),(15.8,140),(15.3,115),(15,90),(14.6,64)],2249,2209,L)
put(1758,[(14.6,64),(13.9,42),(13.2,24),(12.7,4),(12.3,-18),(11,-42),(9.5,-64)],2209,2163,L)
put(1737,[(9.5,-64),(8.6,-80),(8.2,-96)],2163,u1,L)
put(1755,[(8.2,-96),(8.3,-128),(8.5,-160)],u1,2139,4.5)
put(1740,[(8.5,-160),(9,-195),b0],2139,2119,4.4)
put(1756,[(-8.1,-62),(-12,-53),(-18,-46),(-25,-39),(-32,-30.5),(-38,-20.5),(-41.3,-9),(-42,1),(-40.5,11),(-36.5,21),(-30,30),(-22.5,37),(-15.5,43.5),(-9.8,52),(-6,62)],2151,2174,4.1,1,5)
put(1757,[(14.6,64),(17,53.5),(21.8,43.5),(28.5,34.5),(36,25.5),(42.3,15),(46,5),(46.9,-3),(45.6,-14),(42,-24),(36,-33),(28,-41.5),(20,-48.5),(13.7,-56),(9.5,-64)],2209,2163,4.1,1,5)
put(1754,[(8.2,-96),(4,-98.5),(-3.5,-96),(-7.7,-93)],u1,u2,3.6,0,3)
def bend(i,k,m):# moves the end of a road that is not redrawn
    d=np.array(k)-np.array(F(i,-1 if m<0 else 0));n=len(P[i]);r=range(n) if m>0 else range(n-1,-1,-1);s=0;q=None
    for j in r:
        c=np.array(fr(*P[i][j][:2]));s+=0 if q is None else np.hypot(*(c-q));q=c;w=max(0,1-s/45)
        if w<=0:break
        P[i][j][:2]=to(*(c+d*w))
bend(1762,(16.6,162),-1);bend(1761,(16.6,162),-1);bend(4357,(8.5,-160),-1);bend(1770,(-5.9,84),1)
# the second turning place that the map had beside this one is not there
del E[1739],P[1739],S[1739];C['cross']=[[a-(a>1739),*r] for a,*r in C.get('cross',[]) if a!=1739]
C['sf']=''.join(S);C['gate']=1;np.concatenate(P).astype('<f4').tofile(W+'roads.bin');json.dump(M,open(W+'map.json','w'),separators=(',',':'),ensure_ascii=False);print(len(E),len(C['sf']),sum(e[3] for e in E),len(N))
