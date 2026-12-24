# The dual carriageway from the bazaar crossing to the Basharat road: a median of one width all along, straight kerbs, and the shops and houses beside it in one line behind the pavement; as told by the person who lives there.
#   fix11.py <map folder>       after fix10.py. Happens once (map.json city.fix11).
import sys,json,math,numpy as np,shapely
from shapely.geometry import LineString as LS,Point
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix11'):sys.exit('fix11 is already in the map')
MED,HW=3.0,3.0;adj={}
for i,e in enumerate(E):adj.setdefault(e[0],[]).append(i);adj.setdefault(e[1],[]).append(i)
def walk(n):
    S=[];P=[];V=[n];d=np.array([-.9,.43])
    while 1:
        b=None
        for i in adj[n]:
            if i in S or not E[i][5]:continue
            p=R[O[i]:O[i+1],:2];p=p if E[i][0]==n else p[::-1];q=p[min(3,len(p)-1)]-p[0];s=q/np.hypot(*q)@d
            if b is None or s>b[0]:b=(s,i,p)
        if not b or b[0]<.5:return S,np.vstack(P),V
        s,i,p=b;S.append(i);P.append(p);n=E[i][1] if E[i][0]==n else E[i][0];V.append(n);v=p[-1]-p[max(-4,-len(p))];d=v/np.hypot(*v)
SA,A,VA=walk(1286);SB,B,VB=walk(1280);a,b=LS(A),LS(B)
# the middle line, as a smooth curve over the length u along the road
U=np.array([-.8889,.4581]);X=np.array([-U[1],U[0]]);z0=A[0].astype(float);t=[];w=[]
for s in np.arange(4,a.length-14,4):
    p=np.array(a.interpolate(s).coords[0]);q=np.array(b.interpolate(b.project(Point(p))).coords[0]);m=(p+q)/2-z0;t.append(m@U);w.append(m@X)
f=np.poly1d(np.polyfit(t,w,4));df=f.deriv()
def side(p,sg):      # the point of a carriageway beside p; sg -1 or 1
    u=(np.asarray(p,float)-z0)@U;n=X-U*df(u);n/=np.hypot(*n);return z0+U*u+X*f(u)+n*sg*(MED/2+HW)
sgA=np.sign((A[len(A)//2]-z0)@X-f((A[len(A)//2]-z0)@U));END=(a.length-12)
mv={}
for SS,V,sg in((SA,VA,sgA),(SB,VB,-sgA)):
    for n in V[:-1]:mv[n]=side(N[n][:2],sg)
    mv[V[-1]]=np.array(N[V[-1]][:2],float)
    for i in SS:
        E[i][4]=HW;P=R[O[i]:O[i+1]];p0,p1=mv[E[i][0]],mv[E[i][1]];T=np.linspace(0,1,len(P))
        for k in range(len(P)):
            q=p0*(1-T[k])+p1*T[k];P[k,:2]=q if V[-1] in E[i][:2] and (q-z0)@U>END-6 else side(q,sg)
        P[0,:2],P[-1,:2]=p0,p1
dual=set(SA+SB)
for n,q in mv.items():      # what joins the road comes along
    old=np.array(N[n][:2],float);d=q-old;N[n][:2]=[round(float(v),2) for v in q]
    for i in adj[n]:
        if i in dual:continue
        P=R[O[i]:O[i+1]];o=P[::-1] if E[i][1]==n else P;s=np.r_[0,np.cumsum(np.hypot(*np.diff(o[:,:2],axis=0).T))];k=np.clip(1-s/min(14,max(s[-1],1)),0,1)[:,None];o[:,:2]+=(k*d).astype('f4')
line={1:LS(np.vstack([side(p,sgA) for p in A[:-1]])),-1:LS(np.vstack([side(p,-sgA) for p in B[:-1]]))}
if len(sys.argv)>2:      # only looking: how far the fronts stand from the kerb
    for g,l in line.items():
        for k,h in [(i,h) for i,h in enumerate(H) if h and i not in J['drop']]+[('add%d'%i,h) for i,h in enumerate(J['add']) if h]:
            c,s=math.cos(h[2]),-math.sin(h[2]);x=h[0]+s*h[7]+c*(h[10] or 0);z=h[1]+c*h[7]-s*(h[10] or 0)
            pts=[(x+c*u+s*h[6]/2,z-s*u+c*h[6]/2) for u in(-h[5]/2,h[5]/2)];pl=[(h[0]+c*u+s*h[4]/2,h[1]-s*u+c*h[4]/2) for u in(-h[3]/2,h[3]/2)] if h[3] else [];r=[round(l.distance(Point(p))-HW,1) for p in pts+pl]
            if min(r)<5:print('S' if g>0 else 'N',k,'shop' if h[9]==1 else 'house',r,'x',round(x),'size',h[5],h[6],'yaw',round(h[2],2))
    if sys.argv[2]=='look':sys.exit()
# ── the row beside the road: fronts at one distance from the kerb and square to it ──
GP=3.0
def put(h,g,gap,at=None,turn=True):      # h stands with its plot (or itself, without one) gap metres behind the kerb; at: place of its middle along the line
    l=line[g];c,s=math.cos(h[2]),-math.sin(h[2]);dep=h[4]/2 if h[3] else h[7]+h[6]/2;dx=0 if h[3] else (h[10] or 0);F=np.array([h[0]+s*dep+c*dx,h[1]+c*dep-s*dx]);u=l.project(Point(F)) if at is None else at
    q=np.array(l.interpolate(u).coords[0]);v=np.array(l.interpolate(min(u+3,l.length)).coords[0])-np.array(l.interpolate(max(u-3,0)).coords[0]);v/=np.hypot(*v);n=np.array([-v[1],v[0]]);n=n if n@(F-q)>0 else -n
    if turn:      # its front looks to (-sin, cos) of the turn: towards the road
        a=math.atan2(n[0],-n[1]);h[2]=round(a+2*math.pi*round((h[2]-a)/(2*math.pi)),4)
    c,s=math.cos(h[2]),-math.sin(h[2]);F2=q+n*(HW+gap);h[0]=round(float(F2[0]-s*dep-c*dx),2);h[1]=round(float(F2[1]-c*dep+s*dx),2);return u
h=H[2464];c0,s0=math.cos(h[2]),-math.sin(h[2]);k=J['add'][111];r=np.array([k[0]-h[0],k[1]-h[1]]);L_=(c0*r[0]-s0*r[1],s0*r[0]+c0*r[1]);dy=k[2]-h[2]
put(h,1,GP);c,s=math.cos(h[2]),-math.sin(h[2]);k[0]=round(h[0]+c*L_[0]+s*L_[1],2);k[1]=round(h[1]-s*L_[0]+c*L_[1],2);k[2]=round(h[2]+dy,4)      # the corner shop and its other side together
put(H[448],1,GP)
for i in(1493,1494,1495,1496,1497,1498,1499,2489):put(H[i],1,GP,turn=False)
for i in range(104,111):put(J['add'][i],1,4.0,turn=False)
h=H[459];h[4]=12.0;h[7]=round((12-h[6])/2,2);u=put(h,-1,GP)
h=H[5776];h[6]=5.0;h[7]=0;h[9]=1;h[11]=0;h[5]=7.2;del h[13:];h+=[None]*(14-len(h))+[{'u':[[1,'home',0,999],[1,'phone',1,-1]],'k':0,'w':[.44,.38,.29],'h':3.6,'c':[.44,.38,.29],'d':1.6}];put(h,-1,GP,u+15.2/2+3.6+.15)
put(H[5559],-1,2.0)
for w in J['bazaar']['wl']:      # the free wall of the house at the corner, in the same line
    if w[0]==[16.4,-282.6]:
        for k in(0,1):
            p=Point(w[k]);l=line[-1];q=np.array(l.interpolate(l.project(p)).coords[0]);v=np.array(w[k])-q;w[k]=[round(float(x),2) for x in q+v/np.hypot(*v)*(HW+GP)]
# ── nothing stands on the asphalt ──
asph=shapely.union_all([shapely.LineString(R[O[i]:O[i+1],:2]).buffer(HW+.5) for i in dual]);shapely.prepare(asph);on=lambda x,z:asph.contains(Point(x,z))
T=np.array(C['trees'],float).reshape(-1,3);k=[t for t in T if not on(t[0],t[1])];tr=J['bazaar']['tr'];kt=[t for t in tr if not on(t[1],t[2])];print('trees off the road',len(T)-len(k),len(tr)-len(kt));C['trees']=[int(v) for t in k for v in t];J['bazaar']['tr']=kt
for nm in('pr','cars','can','sp'):
    q=[t for t in J['bazaar'][nm] if isinstance(t[1],(int,float)) and on(t[1],t[2])]
    if q:print(nm,'on the asphalt',q[:6])
print([q[:6] for q in J['own'] if q[0]!='pad' and on(q[1],q[2])],[q[:4] for q in J['zip']['sc'] if isinstance(q[1],(int,float)) and on(q[1],q[2])][:8])
C['fix11']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);wr('houses.json',H);R.tofile(W+'roads.bin')
