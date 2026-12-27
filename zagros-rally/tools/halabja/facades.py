"""Where the shops of Halabja's centre stand: the readings in read/shops.txt are lines of sight (camera point + two bearings); where they meet the line of the fronts is the shop.
The lines of the fronts were traced on the satellite picture along the streets of the map; for small streets they follow from the usual width of a shop (3.6 m)."""
import math,heapq,statistics as st,numpy as np
BR=lambda h,half,x:math.radians(h+(-180 if half=='t' else 0)+180*x/1500)
# main streets: way points on the map, then (from, to, metres from the middle) for the left and the right side
MAIN=[
 ('bazaar',[(4490,8130),(4431,8214),(4356,8312),(4291,8381),(4202,8460),(4105,8591)],
  [(28,76,-8),(80,136,-7.2),(178,266,-5.6),(268,297,-6.6),(316,346,-6.4),(350,386,-8),(386,404,-7.6),(414,434,-7),(434,476,-7),(478,500,-6.4),(508,560,-5.6),(562,600,-7)],
  [(0,28,5.4),(32,52,8.2),(58,76,8.5),(84,132,10),(136,176,8),(182,230,7),(230,262,7.8),(272,312,6.8),(312,348,7),(414,474,6.6),(508,606,5.6)]),
 ('south',[(4401,8258),(4395,8310),(4383,8414),(4395,8496),(4409,8535),(4410,8586),(4395,8630)],
  [(30,75,-5.6),(79,112,-5.6),(118,133,-5.6),(148,192,-5.8),(226,252,-6.6),(262,302,-8),(334,356,-7)],
  [(26,74,5.8),(74,115,6),(117,132,8),(132,147,6),(177,208,5.6),(228,276,5.6),(280,330,8),(332,362,5.6)]),
 ('great mosque',[(4400,8613),(4293,8566),(4130,8490),(4000,8440)],
  [(8,46,-11.6),(50,143,-6.6),(143,190,-6.4),(212,226,-6.4),(227,270,-5.7),(272,303,-5.7),(314,330,-6.6),(332,354,-6.4),(354,440,-5.8)],
  [(2,58,6),(58,140,6.4),(140,190,7.4),(190,230,7.4),(230,268,6.8),(293,322,7.6),(322,354,9.6),(354,440,9.8)])]
# wide roads with two carriageways, traced on the satellite picture itself: the points of one carriageway, then the fronts as above (no shops are made up here)
WIDE=[
 ('boulevard',[(4485,8130),(4523,8083),(4590,7996),(4663,7900),(4719,7808),(4774,7716),(4800,7672)],
  [(8,48,-7.5),(75,104,-10),(117,160,-12),(168,234,-16.5),(235,262,-15.5),(280,326,-18),(340,386,-25),(388,470,-30)],
  [(0,55,10),(60,106,11),(125,160,12),(178,216,11),(232,250,13),(255,286,10),(398,428,11),(438,476,11),(477,497,14),(520,560,14),(575,595,14)]),
 ('ring',[(4872,7660),(4884,7692),(4912,7825),(4926,7897),(4949,8024),(4974,8176),(4981,8210),(4993,8295),(5001,8380),(5007,8493),(5012,8530)],
  [(60,115,-15.5),(168,200,-21.5),(204,262,-18),(268,300,-17),(345,398,-21.5),(700,716,-21),(742,792,-21),(836,880,-16)],
  [(32,60,8),(60,128,7),(128,148,8),(172,230,8),(238,286,8),(396,428,14.5),(440,470,14),(533,645,7),(648,718,5.5),(730,828,6),(845,872,8)])]
# small streets: the pictures taken in them, in order
SIDE=[[42,44,3,5],[30,28,27],[29,26,23],[48,61,47],[59,58,57,56],[40,45],[43,41],[39],[46],[4,7],[6],[10],[12],[49],[53],[67],[68,70],[73],[75,94],[82,149,147,146],[144,141],[142],[99],[102,101],[114,113,112],[121],[122],[124],[127],[128],[135],[137],[139],[140],
 [374,387,385,384,383],[394,392,393],[395,400,73],[456,460,459,102],[197,462,461],[455,454],[250,203,202],[205],[650],[444,442],[166,177],[175,39],[297],[291,164],[181],[174,172,173],[240,237],[212],[227],[219,214],[234],[510],[560],[587],[570],[259,590],[153],[157,156],[200],[458],[436,317,315],[327,322],[342,340],[360,357],[386],[381,390],[391],[398,397],[330],[428],[611],[606],[442]]
# where a side street is wide or narrow beyond what the widths say
FIX={}
class Net:
    def __init__(s,E,R):
        s.E=E;s.R=R[:,:2].astype(float);s.K=np.cumsum([0]+[e[3] for e in E]);s.ei=np.repeat(np.arange(len(E)),[e[3] for e in E]);s.hw=np.array([e[4] for e in E],float)[s.ei];s.adj={};nd={}
        for i,e in enumerate(E):
            for j in range(s.K[i],s.K[i+1]-1):
                l=float(np.hypot(*(s.R[j+1]-s.R[j])));s.adj.setdefault(j,[]).append((j+1,l));s.adj.setdefault(j+1,[]).append((j,l))
            nd.setdefault(e[0],[]).append(s.K[i]);nd.setdefault(e[1],[]).append(s.K[i+1]-1)
        for v in nd.values():
            for a in v:
                for b in v:
                    if a!=b:s.adj.setdefault(a,[]).append((b,.01))
    def near(s,x,z):return int(np.hypot(s.R[:,0]-x,s.R[:,1]-z).argmin())
    def route(s,a,b):
        D={a:0};P={};q=[(0,a)]
        while q:
            d,n=heapq.heappop(q)
            if n==b:break
            if d>D[n]:continue
            for m,l in s.adj.get(n,[]):
                if d+l<D.get(m,1e9):D[m]=d+l;P[m]=n;heapq.heappush(q,(d+l,m))
        r=[b]
        while r[-1]!=a:r.append(P[r[-1]])
        return r[::-1]
    def path(s,pts,ext=0):
        k=[s.near(*p) for p in pts];r=[]
        for a,b in zip(k,k[1:]):r+=s.route(a,b)
        r=r or k
        if ext:
            for _ in(0,1):                       # go on straight at both ends
                if len(r)<2:
                    e=s.ei[r[0]];j=r[0];r=[j,j+1] if j+1<s.K[e+1] else [j,j-1]
                g=0
                while g<ext:
                    a,b=s.R[r[-min(len(r),4)]],s.R[r[-1]];d=b-a;best=None
                    for m,l in s.adj.get(r[-1],[]):
                        if m in r[-6:]:continue
                        n=m
                        if l<.1:
                            nn=[q for q,w in s.adj[m] if w>.1]
                            if not nn:continue
                            n=nn[0]
                        v=s.R[n]-b;c=float(v@d)/((np.hypot(*v) or 1)*(np.hypot(*d) or 1))
                        if c>.8 and(best is None or c>best[0]):best=(c,m,l)
                    if not best:break
                    r.append(best[1]);g+=best[2]
                r=r[::-1]
        p=[s.R[r[0]]]
        for j in r[1:]:
            if np.hypot(*(s.R[j]-p[-1]))>.5:p.append(s.R[j])
        return rdp(np.array(p),.7)
def rdp(p,e):
    if len(p)<3:return p
    a,b=p[0],p[-1];d=b-a;L=np.hypot(*d) or 1;v=np.abs((p[:,0]-a[0])*d[1]-(p[:,1]-a[1])*d[0])/L;i=int(v.argmax())
    return np.vstack([rdp(p[:i+1],e)[:-1],rdp(p[i:],e)]) if v[i]>e else np.array([a,b])
class Way:
    def __init__(s,pts):s.p=pts;s.d=np.diff(pts,axis=0);s.L=np.hypot(*s.d.T);s.U=np.r_[0,np.cumsum(s.L)];s.t=s.d/s.L[:,None]
    def uv(s,x,z):
        b=None
        for i,l in enumerate(s.L):
            q=np.array([x,z])-s.p[i];a=float(q@s.t[i]);w=float(-q[0]*s.t[i][1]+q[1]*s.t[i][0]);c=min(max(a,0),l);e=math.hypot(a-c,w)
            if b is None or e<b[0]-1e-6:b=(e,s.U[i]+c,w,i)
        return b
    def pieces(s,a,b,off):
        """the straight pieces of a front between two places of the way, each with the outside on its street side"""
        out=[]
        for i in range(len(s.L)):
            u0,u1=max(a,s.U[i]),min(b,s.U[i+1])
            if u1-u0<1.5:continue
            n=np.array([-s.t[i][1],s.t[i][0]]);P=lambda u:s.p[i]+s.t[i]*(u-s.U[i])+n*off
            out.append((P(u0),P(u1),-n*math.copysign(1,off)))
        return out
def lines(net,PIC,SH):
    """all fronts: (name, a, b, the way it looks)"""
    F=[]
    for name,pts,Lf,Rt in MAIN:
        w=Way(net.path(pts))
        for a,b,o in Lf+Rt:F+=[(name,*q) for q in w.pieces(a,b,o)]
        # between two traced fronts of one side the row goes on in the same line (the mouths of streets are cut out below)
        for S in(Lf,Rt):
            S=sorted(S);E=[(max(0,S[0][0]-14),S[0][0],S[0][2])]+[(p[1],q[0],(p[2]+q[2])/2) for p,q in zip(S,S[1:])]+[(S[-1][1],min(float(w.U[-1]),S[-1][1]+14),S[-1][2])]
            for a,b,o in E:
                if 3<b-a<75:F+=[(name,*q) for q in w.pieces(a+.05,b-.05,o)]
    for name,pts,Lf,Rt in WIDE:
        w=Way(np.array(pts,float))
        for a,b,o in Lf+Rt:F+=[(name,*q) for q in w.pieces(a,b,o)]
    for g in SIDE:
        w=Way(net.path([PIC[n][:2] for n in g],45));est={-1:[],1:[]};name='side '+str(g[0])
        for n in g:
            e,u,v,i=w.uv(*PIC[n][:2]);a0=math.atan2(w.t[i][0],-w.t[i][1])
            for m,hf,x0,x1,*_ in SH:
                if m!=n:continue
                r=[(BR(PIC[n][2],hf,q)-a0+math.pi)%(2*math.pi)-math.pi for q in(x0,x1)]
                if r[0]*r[1]>0 and min(abs(math.sin(q)) for q in r)>.3:sd=1 if r[0]>0 else -1;est[sd].append((abs(1/math.tan(r[0])-1/math.tan(r[1])),sd*v))
        hw=float(net.hw[net.near(*PIC[g[0]][:2])])
        for sd in(-1,1):
            d=hw+2.4
            if est[sd]:k=[3.6/q+v for q,v in est[sd]];d=st.median(k) if len(k)>2 else (st.median(k)+d)/2
            d=FIX.get((g[0],sd),min(max(d,hw+1.6),hw+5));F+=[(name,*q) for q in w.pieces(0,w.U[-1],sd*d)]
    # no front stands on a street
    O=[]
    for name,a,b,n in F:
        l=math.dist(a,b);k=max(2,int(l/.5));keep=[];P=[a+(b-a)*(i/k) for i in range(k+1)];near=net.R[np.hypot(net.R[:,0]-(a[0]+b[0])/2,net.R[:,1]-(a[1]+b[1])/2)<l/2+20];hw=net.hw[np.hypot(net.R[:,0]-(a[0]+b[0])/2,net.R[:,1]-(a[1]+b[1])/2)<l/2+20]
        ok=[not len(near) or bool((np.hypot(near[:,0]-p[0],near[:,1]-p[1])>hw+.9).all()) for p in P]
        i=0
        while i<=k:
            if ok[i]:
                j=i
                while j<k and ok[j+1]:j+=1
                if (j-i)*l/k>2:O.append((name,P[i],P[j],n))
                i=j+1
            else:i+=1
    return O
def cast(p,a,F,far=62):
    d=np.array([math.sin(a),-math.cos(a)]);best=None
    for k,(nm,q,r,n) in enumerate(F):
        c=float(d@n)
        if c>-.13:continue                       # seen from behind or along the wall
        t=float((q-p)@n)/c
        if t<=0 or t>far:continue
        h=p+d*t;l=math.dist(q,r);u=float((h-q)@(r-q))/l
        if -2.6<=u<=l+2.6 and(best is None or t<best[0]):best=(t,k,u,-c)
    return best
def loose(PIC,SH,F,out,miss,net):
    """shops whose front no traced line has: the front runs along one of the streets near the camera, as far away as the usual width of a shop says"""
    G={};left=[]
    for j,w in miss:G.setdefault(SH[j][0],[]).append(j)
    for m,J in G.items():
        x,z,h=PIC[m];p=np.array([x,z]);d=np.hypot(net.R[:,0]-x,net.R[:,1]-z);D=[]
        for i in np.argsort(d)[:60]:
            if d[i]>32 or i+1>=len(net.R) or net.ei[i+1]!=net.ei[i]:continue
            v=net.R[i+1]-net.R[i];l=np.hypot(*v)
            if l<1:continue
            t=v/l
            if all(abs(float(t@q[0]))<.985 for q in D):D.append((t,d[i]))
        todo=list(J)
        while todo:
            best=None
            for t,dd in D:
                a0=math.atan2(t[0],-t[1])
                for sd in(-1,1):
                    S=[]
                    for j in todo:
                        r=[(BR(h,SH[j][1],q)-a0+math.pi)%(2*math.pi)-math.pi for q in SH[j][2:4]]
                        if r[0]*r[1]>0 and r[0]*sd>0 and min(abs(math.sin(q)) for q in r)>.2:S.append((j,abs(1/math.tan(r[0])-1/math.tan(r[1])),r))
                    if not S:continue
                    off=st.median([3.6/max(q[1],.05) for q in S]);sc=len(S)-st.pstdev([math.log(max(q[1],.05)) for q in S])*1.5-dd/40
                    if best is None or sc>best[0]:best=(sc,t,sd,S,min(max(off,4.5),26))
            if not best:left+=[(j,'no street') for j in todo];break
            _,t,sd,S,off=best;n=np.array([-t[1],t[0]])*sd;q=p+n*off;todo=[j for j in todo if j not in[e[0] for e in S]]
            # a traced front close to it is the better one
            for k,(nm,a,b,nn) in enumerate(F):
                e=(b-a)/math.dist(a,b)
                if abs(float(e@t))>.93 and float(nn@-n)>.9 and abs(float((a-q)@n))<6 and -12<float((q-a)@e)<math.dist(a,b)+12:
                    t=e*math.copysign(1,float(e@t));n=-nn;off=float((a-p)@n);break
            for j,_c,r in S:
                for ad in(0,1.5,3,4.5,6,8,10):             # further out until it is free of the street
                    o=off+ad;u0,u1=sorted(o/math.tan(abs(v)) for v in r);c=(u0+u1)/2;w=min(max(u1-u0,2.6),6.5);u0,u1=c-w/2,c+w/2;A,B=p+n*o+t*u0,p+n*o+t*u1
                    if max(abs(u0),abs(u1))<50 and all(float((np.hypot(net.R[:,0]-e[0],net.R[:,1]-e[1])-net.hw).min())>.7 for e in(A+(B-A)*f for f in(0,.25,.5,.75,1))):
                        F.append(('loose %d'%m,A,B,-n));out.append((len(F)-1,0.,float(w),.3/(1+o/40)/(1+ad/4),j));break
                else:left.append((j,'on a street'))
    return left
def place(PIC,SH,F,net=None):
    """for every reading: line, from, to, how well it was seen"""
    out=[];miss=[]
    for j,(m,hf,x0,x1,*r) in enumerate(SH):
        x,z,h=PIC[m];p=np.array([x,z]);H=[cast(p,BR(h,hf,x0+(x1-x0)*f),F) for f in(.5,.12,.88)]
        if not H[0]:miss.append((j,'nothing hit'));continue
        k=H[0][1];nm,q,e,n=F[k];l=math.dist(q,e);U=[]
        for xx in(x0,x1):
            a=BR(h,hf,xx);d=np.array([math.sin(a),-math.cos(a)]);c=float(d@n)
            U.append(None if c>-.06 else float((p+d*(float((q-p)@n)/c)-q)@(e-q))/l)
        if None in U:miss.append((j,'too flat'));continue
        a,b=max(0,min(U)),min(l,max(U))
        if b-a<1.2:miss.append((j,'too narrow %.1f'%(b-a)));continue
        out.append((k,a,b,H[0][3]/(1+H[0][0]/40),j))
    if net:miss=loose(PIC,SH,F,out,miss,net)
    return out,miss
