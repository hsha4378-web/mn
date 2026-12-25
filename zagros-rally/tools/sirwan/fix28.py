# Told by the owner of the game, after the pattern of fix27: in every alley of Sirwan the houses stand in one row before the road, none further forward or back than its neighbour.
# A row is a line of plots that touch or nearly touch and face the same street. It turns until it is parallel with its street, its yard walls go on one line and its house fronts on another. Shops, the bazaar,
# public buildings and the row of fix27 stay as they are. A row that finds no place without cutting into a street or a neighbour gets the next best line, or stays.
#   fix28.py <map folder>       after fix27.py. Happens once (map.json city.fix28).
import sys,json,math,collections,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
if C.get('fix28'):sys.exit('fix28 is already in the map')
C['fix28']=1;D=set(J['drop'])
def rect(x,z,t,x0,x1,z0,z1):
    c,s=math.cos(t),math.sin(t);return shapely.Polygon([(x+c*u-s*v,z+s*u+c*v) for u,v in((x0,z0),(x1,z0),(x1,z1),(x0,z1))])
def shape(h):return rect(*h[:3],-h[3]/2,h[3]/2,-h[4]/2,h[4]/2) if h[3]>0 else rect(*h[:3],-h[5]/2,h[5]/2,-h[6]/2,h[6]/2)
E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E]);walk=lambda hw:2.3 if hw>3.9 else 1.25 if hw>2.7 else .5
LN=[shapely.LineString(R[O[i]:O[i+1],:2]) if e[3]>1 else shapely.LineString([(0,1e7),(1,1e7)]) for i,e in enumerate(E)];LT=shapely.STRtree(LN)
NEAR=shapely.STRtree([l.buffer(E[i][4]+.35) for i,l in enumerate(LN)]);WALK=shapely.STRtree([l.buffer(E[i][4]+walk(E[i][4])*.85) for i,l in enumerate(LN)])
# what belongs to others: parts and walls of public buildings, parks, houses without plots, shops, what fix4 to fix27 put there by hand
OB=[shapely.Polygon(p[1]) for p in J['parks']+C['parks']+C['pitch'] if len(p[1])>2]
for q in J['places']:
    if q.get('wall') and len(q['wall'])>2:OB.append(shapely.Polygon(q['wall']))
    OB+=[shapely.Polygon(a['p']) for a in q.get('parts',[]) if len(a['p'])>2]
OB+=[shape(h) for h in J['add'] if h]+[shapely.Point(o[1],o[2]).buffer(3) for o in J['own'] if o[0] in('barn','week','cam','gen','genc','mart','fish','wash','arch','rest','hut','stop')]
OB=shapely.STRtree([p.buffer(0) for p in OB])
live=lambda i:H[i] and i not in D
PL=[shape(h) if live(i) else shapely.Point(0,1e7) for i,h in enumerate(H)]
CELL=collections.defaultdict(set)
def cells(p):
    a,b,c,d=p.bounds;return[(i,j) for i in range(int(a//25),int(c//25)+1) for j in range(int(b//25),int(d//25)+1)] if b<1e6 else[]
for i,p in enumerate(PL):
    for k in cells(p):CELL[k].add(i)
def others(P,skip):
    s={i for k in cells(P) for i in CELL[k]}-skip;return s
ar=lambda T,P:sum(P.intersection(T.geometries[j]).area for j in T.query(P))
free=[i for i,h in enumerate(H) if live(i) and h[3]>0 and h[9]==0 and str(i) not in J['shops'] and not(len(h)>14 and isinstance(h[14],dict)) and not(len(h)>15 and h[15] and h[15].get('x')) and h[4]<45 and h[3]<45]
# the street before a front: distance along the view, its direction
def street(i):
    h=H[i];c,s=math.cos(h[2]),math.sin(h[2]);f=np.array([h[0]-s*h[4]/2,h[1]+c*h[4]/2]);ray=shapely.LineString([f+np.array([s,-c])*1.5,f+np.array([-s,c])*16]);b=None
    for j in LT.query(ray):
        q=ray.intersection(LN[j])
        if q.is_empty:continue
        p=q if q.geom_type=='Point' else q.representative_point();d=math.hypot(p.x-f[0],p.y-f[1]);l=LN[j].project(p);a,e=LN[j].interpolate(max(0,l-7)),LN[j].interpolate(l+7);t=math.atan2(e.y-a.y,e.x-a.x);g=(t-h[2]+math.pi/2)%math.pi-math.pi/2
        if abs(g)<math.radians(22) and (b is None or d<b[0]):b=(d,h[2]+g,j)
    return b
ST={}
wrap=lambda a:(a+math.pi)%(2*math.pi)-math.pi
# rows
rows=[]
def split(L):
    if len(L)<2:return
    a=H[L[0]][2];t=a+np.mean([wrap(H[i][2]-a) for i in L]);c,s=math.cos(t),math.sin(t);L=sorted(L,key=lambda i:c*H[i][0]+s*H[i][1])
    d=[wrap((ST[i][1] if ST[i] else H[i][2])-t) for i in L];m=max(range(1,len(L)),key=lambda k:abs(np.mean(d[max(0,k-3):k])-np.mean(d[k:k+3])))
    v=np.array([-s*H[i][0]+c*H[i][1]+H[i][4]/2 for i in L]);u=np.array([c*H[i][0]+s*H[i][1] for i in L])
    bad=max(d)-min(d)>math.radians(7)
    if not bad and len(L)>4:bad=np.abs(v-np.polyval(np.polyfit(u,v,1),u)).max()>3.2 and len(L)>6
    if bad and len(L)>2:
        if max(d)-min(d)<=math.radians(7):m=len(L)//2
        split(L[:m]);split(L[m:])
    else:rows.append((L,t))
def find(AN,VM):
    global ST,up,G
    ST={i:street(i) for i in free}
    up={i:i for i in free}
    def root(i):
        while up[i]!=i:up[i]=up[up[i]];i=up[i]
        return i
    G=collections.defaultdict(list)
    for i in free:G[(int(H[i][0]//40),int(H[i][1]//40))].append(i)
    def rel(i,j):
        a,b=H[i],H[j];c,s=math.cos(a[2]),math.sin(a[2]);x,z=b[0]-a[0],b[1]-a[1];u=c*x+s*z;v=-s*x+c*z;return u,v+b[4]/2*math.cos(b[2]-a[2])-a[4]/2
    for i in free:
        a=H[i];k=(int(a[0]//40),int(a[1]//40))
        for p in(-1,0,1):
            for q in(-1,0,1):
                for j in G[(k[0]+p,k[1]+q)]:
                    if j<=i or abs(wrap(H[j][2]-a[2]))>math.radians(AN):continue
                    u,v=rel(i,j)
                    if abs(u)-(a[3]+H[j][3])/2<5 and abs(u)>(a[3]+H[j][3])/2-2.5 and abs(v)<VM and not(ST[i] and ST[j] and ST[i][2]!=ST[j][2] and abs(u)-(a[3]+H[j][3])/2>2):up[root(i)]=root(j)
    g=collections.defaultdict(list)
    for i in free:g[root(i)].append(i)
    rows.clear()
    for L in g.values():split(L)
def jag(L):   # how far neighbours stand apart: fronts of the yards, fronts of the houses
    a=[];b=[]
    for i,j in zip(L,L[1:]):
        h,k=H[i],H[j];c,s=math.cos(h[2]),math.sin(h[2]);w=1 if (k[0]-h[0])*c+(k[1]-h[1])*s>0 else -1
        def P(q,e,y):cc,ss=math.cos(q[2]),math.sin(q[2]);return np.array([q[0]+cc*e*q[3]/2-ss*y,q[1]+ss*e*q[3]/2+cc*y])
        n=np.array([-s,c]);a.append(abs((P(k,-w,k[4]/2)-P(h,w,h[4]/2))@n));b.append(abs((P(k,-w,k[7]+k[6]/2)-P(h,w,h[7]+h[6]/2))@n))
    return a,b
def stats(t):
    A=[];B=[]
    for L,_ in rows:a,b=jag(L);A+=a;B+=b
    A=np.array(A);B=np.array(B);print(t,'pairs',len(A),'walls apart: mean %.2f, over .3 m %.0f%%'%(A.mean(),100*(A>.3).mean()),'| fronts: mean %.2f, over .3 m %.0f%%'%(B.mean(),100*(B>.3).mean()))
find(9,4.2);print('free',len(free),'rows',len(rows),'houses in rows',sum(len(L) for L,_ in rows));stats('before')
OLD={i:list(H[i]) for i in free}
def plan(L,t,mv,push):
    """the row L along the direction t, its front pushed back by push: new houses"""
    c,s=math.cos(t),math.sin(t);U=lambda x,z:c*x+s*z;V=lambda x,z:-s*x+c*z;m=np.mean([H[i][:2] for i in L],0)
    f=[];bk=[];cu=[];hb=[];fg=[]
    for i in L:
        h=H[i];cc,ss=math.cos(h[2]),math.sin(h[2]);F=(h[0]-ss*h[4]/2,h[1]+cc*h[4]/2);f.append(V(*F));cu.append(U(h[0],h[1]));bk.append(V(h[0]+ss*h[4]/2,h[1]-cc*h[4]/2));y=h[7]-h[6]/2;hb.append(V(h[0]-ss*y,h[1]+cc*y));fg.append(h[4]/2-h[7]-h[6]/2)
    vf=float(np.median(f))+mv-push;w=[H[i][3] for i in L];Y=min(4.5,max(1.7,float(np.median(fg))));a=[u-q/2 for u,q in zip(cu,w)];b=[u+q/2 for u,q in zip(cu,w)]
    for k in range(len(L)-1):
        if a[k+1]-b[k]<.7:b[k]=a[k+1]=(b[k]+a[k+1])/2
    N=[]
    for k,i in enumerate(L):
        h=list(H[i]);
        while len(h)<11:h.append(0)
        pw=b[k]-a[k];pd=vf-bk[k]
        if pw<3.2 or pw<w[k]-2.2 or pd<5.5:return None
        lo=h[10]-h[5]/2+h[3]/2;ro=h[3]/2-h[10]-h[5]/2;d0=h[6];front=vf-min(Y,pd*.45);d=front-hb[k]
        if d>d0+3.5:d=d0+3.5
        elif d<max(5.5,.75*d0):d=max(5.5,.75*d0) if d0>5.5 else d0
        d=min(d,front-bk[k]-.13)
        if d<2.5:return None
        nw=pw-lo-ro;dx=(lo-ro)/2;uc=(a[k]+b[k])/2;vc=vf-pd/2
        if nw<2.5:return None
        h[0]=round(c*uc-s*vc,2);h[1]=round(s*uc+c*vc,2);h[2]=round(wrap(t),4);h[3]=round(pw,2);h[4]=round(pd,2);h[5]=round(nw,2);h[6]=round(d,2);h[7]=round(front-d/2-vc,2);h[10]=round(dx,2);N.append(h)
    return N
def cost(i,P,skip):return ar(NEAR,P),ar(WALK,P),ar(OB,P)+sum(P.intersection(PL[j]).area for j in others(P,skip))
def put(i,h,P):
    for k in cells(PL[i]):CELL[k].discard(i)
    H[i]=h;PL[i]=P
    for k in cells(P):CELL[k].add(i)
turn=[];left=[];res=collections.Counter();done=[]
def lay(L,t0,depth=0):
    if len(L)<2:return
    st=[ST[i] for i in L if ST[i]];ts=[]
    if len(st)>=max(1,len(L)*.4):
        a=float(np.median([wrap(q[1]-t0) for q in st]))
        if abs(a)<math.radians(8):ts+=[t0+a,t0+a*.6]
    ts+=[t0];S=set(L);c0=[cost(i,PL[i],S) for i in L];best=None
    for t in ts:
        for push in(0,.35,.7,1.1,1.6,2.2,-.3):
            N=plan(L,t,0,push)
            if not N:continue
            bad=[]
            for k,i in enumerate(L):
                h=N[k];
                for trim in(0,.4,.8,1.3,1.9,2.6,3.4):
                    q=list(h)
                    if trim:
                        rm=q[4]/2+q[7]-q[6]/2-.13;q[4]=round(q[4]-trim,2);c,s=math.cos(q[2]),math.sin(q[2]);q[0]=round(q[0]-s*trim/2,2);q[1]=round(q[1]+c*trim/2,2);q[7]=round(q[7]-trim/2,2)
                        if trim>rm:e=trim-rm;q[6]=round(q[6]-e,2);q[7]=round(q[7]+e/2,2)
                        if q[6]<4 and q[6]<H[i][6]-.5:break
                    P=shape(q);n=cost(i,P,S);o=c0[k]
                    if n[0]<=o[0]+.15 and n[1]<=o[1]+.8 and n[2]<=o[2]+.6:N[k]=q;break
                else:bad.append(k);continue
                if trim and q is not N[k]:bad.append(k)
            if best is None or len(bad)<len(best[1]):best=(N,bad,t)
            if not bad:break
        if best and not best[1]:break
    if not best:res['no plan']+=len(L);left.extend(L);return
    N,bad,t=best
    if bad:
        # those that find no place here leave the row, the rest tries again
        if len(bad)>=len(L)-1 or depth>5:res['no place']+=len(L);left.extend(L);return
        b=set(bad);left.extend(L[k] for k in bad);res['left the row']+=len(bad);K=[i for k,i in enumerate(L) if k not in b];lay(K,t0,depth+1);return
    turn.append(math.degrees(abs(wrap(t-t0))));done.append(L)
    for k,i in enumerate(L):put(i,N[k],shape(N[k]));res['laid']+=1
for AN,VM in((9,4.2),(12,5.5),(12,5.5)):
    # again with what is left: neighbours that stood further apart, or lay along another piece of the street
    find(AN,VM);stats('found');res.clear();turn.clear();done.clear();left.clear()
    for L,t in sorted(rows,key=lambda r:-len(r[0])):lay(L,t)
    print(dict(res),'rows laid',len(done),'turned mean %.1f max %.1f degrees'%(np.mean(turn),max(turn)));stats('after')
rows=[(L,0) for L in done];stats('laid rows')
done=[[i] for i in free if H[i]!=OLD[i]];mv=np.array([math.hypot(H[i][0]-math.sin(H[i][2])*H[i][4]/2-OLD[i][0]+math.sin(OLD[i][2])*OLD[i][4]/2,H[i][1]+math.cos(H[i][2])*H[i][4]/2-OLD[i][1]-math.cos(OLD[i][2])*OLD[i][4]/2) for L in done for i in L]);print('fronts moved by',np.percentile(mv,[50,90,99,100]).round(2));ho=lambda q:np.array([q[i][5]*q[i][6] for L in done for i in L]).mean();print('house area',round(ho(OLD),1),round(ho(H),1))
# what stands in the yards goes along with them; no trunk stays in a wall or a house
hs=[i for L in done for i in L];OT=shapely.STRtree([shape(OLD[i]).buffer(.3) for i in hs]);body=[rect(*H[i][:3],H[i][10]-H[i][5]/2-.5,H[i][10]+H[i][5]/2+.5,H[i][7]-H[i][6]/2-.5,H[i][7]+H[i][6]/2+.5) for i in hs];ring=[PL[i].buffer(.35).difference(PL[i].buffer(-.7)) for i in hs];BT=shapely.STRtree(body);RT=shapely.STRtree(ring)
def follow(x,z):
    q=OT.query(shapely.Point(x,z),predicate='within')
    if not len(q):return x,z
    i=hs[q[0]];a,b=OLD[i],H[i];c,s=math.cos(a[2]),math.sin(a[2]);X,Z=x-a[0],z-a[1];u=(c*X+s*Z)*b[3]/a[3];v=-s*X+c*Z-a[4]/2+b[4]/2;c,s=math.cos(b[2]),math.sin(b[2]);return round(b[0]+c*u-s*v,2),round(b[1]+s*u+c*v,2)
inw=lambda x,z:len(BT.query(shapely.Point(x,z),predicate='within'))>0 or len(RT.query(shapely.Point(x,z),predicate='within'))>0
T=J['bazaar']['tr'];n0=sum(inw(t[1],t[2]) for t in T);k=[]
for q in T:
    q[1:3]=follow(q[1],q[2])
    if not inw(q[1],q[2]):k.append(q)
print('trees',len(T),'in walls',n0,'gone',len(T)-len(k));J['bazaar']['tr']=k
P=lambda x,z:shapely.Point(x,z);sc=J['zip']['sc'];X=[]
for q in sc:
    if q[0] in('kb','wire','flat','rail','mesh'):continue
    if inw(q[1],q[2]):X.append((q[0],q[1],q[2]))
print('things in walls',len(X),X[:14]);print('own',[(o[0],o[1],o[2]) for o in J['own'] if o[0] not in('row','pad') and inw(o[1],o[2])]);print('waiting cars',sum(inw(q[0],q[1]) for q in J['bazaar']['cars']),'people',sum(inw(q[0],q[1]) for q in J['bazaar']['sp']))
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
