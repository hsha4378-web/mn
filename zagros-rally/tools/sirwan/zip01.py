# The north-west of Sirwan as 60 pictures of 360 degrees show it (town_01): the gravel road and its junction, the dual road with its planted median, the municipality's yards, the pitch, every house of the north-eastern lanes.
#   zip01.py <map folder>       after cross.py. Streets, houses and green.jpg change once (map.json city.zip1); places.json can be made again as often as one likes.
# Only positions, sizes, kinds and colours read off by eye are kept here; the pictures themselves are neither in the repository nor in the app. x east, z south, metres.
import sys,json,math,random,numpy as np,shapely
from PIL import Image,ImageDraw
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4).copy();E=M['edges'];N=M['nodes']
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);O=np.cumsum([0]+[e[3] for e in E]);rng=random.Random(1)
def path(i,p,z0=None,z1=None):
    """puts edge i on the line p with the samples it has"""
    p=np.array(p,float);a=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];r=slice(O[i],O[i+1]);n=E[i][3];t=np.linspace(0,a[-1],n);h=R[r,2].copy()
    R[r,0]=np.interp(t,a,p[:,0]);R[r,1]=np.interp(t,a,p[:,1]);R[r,2]=np.linspace(h[0] if z0 is None else z0,h[-1] if z1 is None else z1,n) if z0 is not None or z1 is not None else h
# ── streets ──
idx={(e[0],e[1]):i for i,e in enumerate(E)};GR=[idx[a] for a in((606,634),(634,664),(664,700)) if a in idx]
if not C.get('zip1'):
    sf=list(C['sf'])
    # the gravel road from the north-west meets the main road at once, not 80 m farther on
    i=idx[736,700];P=R[O[i]:O[i+1]].copy();k=int(np.argmin(np.hypot(P[:,0]+703,P[:,1]+1058)));s=P[k];n=len(N);N.append([round(float(s[0]),2),round(float(s[1]),2),round(float(s[2]),2)])
    path(i,P[:k+1,:2],P[0,2],s[2]);E[i][1]=n;q=P[k:];E.append([n,700,4,len(q),3.7,1]);R=np.concatenate([R,q]).astype('f4');sf+=['0']*len(q);O=np.cumsum([0]+[e[3] for e in E])
    i=idx[664,700];E[i][1]=n;a=R[O[i]];path(i,[a[:2],[-713,-1060.5],s[:2]],a[2],s[2])
    for i in GR:
        E[i][2]=2;E[i][4]=3.7
        for k in range(O[i],O[i+1]):sf[k]=':'
    # worn asphalt without lines round the municipality's plot
    for a in((734,699),(658,699),(699,722)):
        i=idx[a];E[i][2]=2
        for k in range(O[i],O[i+1]):sf[k]='3' if a!=(699,722) else ':'
    # clean asphalt between the houses in the east
    for i in(980,982,983,979):
        for k in range(O[i],O[i+1]):sf[k]='0'
    # the lane along the orchard starts at the end of the street and runs before the houses
    i=idx[837,866];x,z=R[O[idx[847,837]]][:2];E[i][0]=847;e=R[O[i+1]-1];path(i,[[x,z],[-482.2,-908],[-485,-929],[-487.6,-945],[-490.4,-957],[-489.6,-965],[-484,-970.5],[-472,-975.5],e[:2]])
    for k in range(O[i],O[i+1]):sf[k]=':'
    # the way into the orchard passes behind the office, not through it
    i=idx[776,733];q=R[O[i]:O[i+1],:2];q=q[q[:,1]<-908];path(i,[*q,[-573,-912.5],[-586,-912.5],[-600,-909.5],[-612,-903],N[733][:2]])
    C['sf']=''.join(sf)
def line(i,off,a=None,b=None,st=4.):
    """points beside edge i, off metres to the right of its way, between two values of z"""
    r=R[O[i]:O[i+1],:2].astype(float);s=np.r_[0,np.cumsum(np.hypot(*np.diff(r,axis=0).T))];t=np.arange(0,s[-1],st);p=np.c_[np.interp(t,s,r[:,0]),np.interp(t,s,r[:,1])];d=np.gradient(p,axis=0);d/=np.hypot(*d.T)[:,None]
    p=p+np.c_[-d[:,1],d[:,0]]*off;return [tuple(map(float,q)) for q in p if (a is None or a<=q[1]) and (b is None or q[1]<=b)]
EA=idx[733,775];WE=[next(i for i,e in enumerate(E) if e[0]==736 and e[2]==4),len(E)-1,idx[700,722]]   # the lanes to the north and to the south
west=sorted((p for i in WE for p in line(i,0,st=2)),key=lambda p:p[1]);east=sorted(line(EA,0,st=2),key=lambda p:p[1])
zs=np.arange(-1525,-893,2.);wx=np.interp(zs,[p[1] for p in west],[p[0] for p in west]);ex=np.interp(zs,[p[1] for p in east],[p[0] for p in east])
WX=lambda z:float(np.interp(z,zs,wx));EX=lambda z:float(np.interp(z,zs,ex));MX=lambda z:(WX(z)+EX(z))/2;GAP=((-1066,-1054),(-1306,-1294));gap=lambda z:any(a<z<b for a,b in GAP)
r1=lambda p:[round(float(v),1) for v in p]
# ── houses ──
DROP=[295,5703,5821,2535]
GREY=['p',[.275,.285,.305],.45];GREY2=['p',[.34,.35,.365],.35];BLK=['b'];SILV=['s',[.50,.51,.52],.25];BEI=['c',[.60,.50,.36],.35]
RED=[.30,.045,.035];DKR=[.17,.02,.02];WHI=[.60,.60,.57];BLA=[.03,.03,.032];BRN=[.16,.085,.045];GRY=[.27,.28,.29];BGR=[.33,.40,.43];ORA=[.50,.13,.03];CRE=[.55,.49,.36]
L={286:dict(w=GREY,y=['p',[.36,.35,.33]],yh=1.45,g=BRN,p=0,st=1,tr=0),285:dict(w=GREY,s=BLK,y=GREY,yh=1.5,g=GRY,p=0),284:dict(w=BLK,s=BLK,y=BLK,yh=1.6,g=WHI,tr=1),
 283:dict(w=GREY,s=BLK,y=BLK,yh=1.9,g=BLA,gk=2,c=[.55,.49,.36],tr=1),282:dict(w=GREY,s=BLK,y=BLK,yh=1.8,g=RED,tr=1),281:dict(w=GREY2,s=SILV,y=['r',[.40,.39,.37],.4],yh=1.9,g=WHI,gk=2,p=1,t=[.16,.15,.14],tr=1),
 287:dict(w=GREY,s=GREY,y=GREY,yh=1.7,g=[.62,.27,.32],p=1,t=[.30,.29,.28]),288:dict(w=GREY,s=GREY,y=GREY,yh=1.7,g=GRY),1134:dict(w=GREY2,s=BLK,y=GREY,yh=1.35,g=CRE,p=1,t=[.42,.40,.37]),
 1135:dict(w=GREY,s=GREY,y=GREY,yh=1.7,g=BLA,gk=2,fr=[.7,.7,.68]),1136:dict(w=GREY2,s=GREY,y=GREY,yh=1.6,g=DKR,fr=[.7,.7,.68]),1137:dict(w=['c',[.27,.075,.05],.35],s=['c',[.26,.075,.052],.4],y=['c',[.47,.23,.215],.3],yh=1.7,g=[.42,.55,.62],bo=1,t=[.60,.52,.44]),
 1138:dict(w=['c',[.27,.075,.05],.35],s=GREY,y=['c',[.47,.23,.215],.3],yh=1.7,g=[.42,.55,.62],t=[.60,.52,.44]),1139:dict(w=['t',[.24,.25,.27],.4],s=BLK,y=BLK,yh=1.8,g=[.34,.08,.04]),1140:dict(w=GREY,s=BLK,y=BLK,yh=1.5,g=GRY,u=1,p=0),
 279:dict(w=['c',[.50,.66,.38],.2],s=['c',[.50,.66,.38],.25],y=['c',[.51,.67,.39],.3],yh=1.45,c=[.62,.33,.35],t=[.62,.33,.35],g=WHI,fr=[.72,.72,.70],p=0),280:dict(w=GREY,s=BLK,y=BLK,yh=1.6,g=GRY),
 1145:dict(w=GREY,s=BLK,y=GREY,yh=1.7,g=DKR,st=1),1144:dict(w=GREY,s=BLK),1152:dict(w=['r',[.46,.45,.43],.35],s=GREY,y=['r',[.46,.45,.43],.35],yh=1.9,g=BLA,gk=2),1151:dict(w=GREY,s=BLK,y=GREY,yh=1.7,g=BRN),1150:dict(w=GREY2,s=GREY,y=BLK,yh=1.7,g=BRN,tr=1),1149:dict(w=GREY,s=BLK,y=GREY,yh=1.7,g=GRY),
 1146:dict(w=GREY,s=GREY,y=GREY,yh=1.6,g=BRN),1147:dict(w=GREY2,s=BLK,y=GREY,yh=1.7,g=BRN),1148:dict(w=GREY,s=SILV,y=GREY,yh=1.7,g=BRN),
 1234:dict(w=BLK,s=BLK,y=BLK,yh=1.5,g=GRY,u=1,p=0,tr=0),1241:dict(w=['c',[.66,.66,.64],.3],s=SILV,y=BLK,yh=1.7,g=ORA,tr=1),1240:dict(w=GREY,s=BLK,y=BLK,yh=1.7,g=RED),5788:dict(w=BLK,s=BLK,y=BLK,yh=1.5,g=RED),1249:dict(w=BLK,s=SILV,y=BLK,yh=1.5,g=GRY,st=1,p=0),2536:dict(w=BLK,s=BLK,y=BLK,yh=1.2,g=GRY,u=1,p=0,tr=0),1242:dict(w=GREY,s=SILV,y=BLK,yh=1.7,g=WHI),
 1099:dict(w=BEI,s=BLK,y=BLK,yh=1.9,g=BGR,t=[.17,.035,.028],pp=['c',[.17,.035,.028],.3],c=[.40,.38,.34]),5857:dict(w=GREY,s=GREY,y=GREY,yh=1.7,g=WHI,st=1,tr=1),1111:dict(w=GREY,s=GREY,y=GREY,yh=1.7,g=WHI,tr=1),
 1112:dict(w=['c',[.64,.56,.42],.25],s=['c',[.62,.54,.41],.3],y=['c',[.64,.57,.44],.3],yh=1.9,g=BRN,t=[.17,.035,.028],pp=['c',[.17,.035,.028],.3],c=[.14,.10,.08]),1122:dict(w=['c',[.62,.53,.39],.3],s=BEI,y=['c',[.60,.52,.40],.35],yh=1.9,g=BRN,t=[.17,.035,.028],pp=['c',[.17,.035,.028],.3]),
 289:dict(w=['p',[.24,.235,.225],.6],s=BLK,y=GREY,yh=1.4,g=WHI,gk=2,st=1),290:dict(w=GREY,s=BLK,y=BLK,yh=1.5,g=WHI,gk=2),291:dict(w=['p',[.30,.29,.27],.85],s=BLK,y=BLK,yh=1.7,g=RED,tr=1),5802:dict(w=['p',[.30,.29,.27],.85],s=SILV,y=BLK,yh=1.6,g=RED,tr=1),292:dict(w=GREY,s=SILV,y=BLK,yh=1.4),
 299:dict(w=BEI,s=BEI,y=BEI,yh=1.9,g=WHI,c=[.42,.17,.05]),300:dict(w=BEI,s=BEI,y=BEI),301:dict(w=BEI,s=BEI,y=BEI),293:dict(w=BEI,s=GREY,y=BEI,yh=1.9,g=WHI,c=[.42,.17,.05]),5757:dict(w=GREY,s=GREY,y=BEI,yh=1.9,c=[.42,.17,.05]),316:dict(w=GREY,s=GREY,p=0,fr=GRY)}
for i in range(1098,1111):   # the row of beige villas with dark red cornices
    if i!=1099:L[i]=dict(w=['c',[[.62,.52,.36],[.66,.58,.44],[.60,.47,.33]][i%3],.3],s=[BEI,BLK,GREY][i*7%3],y=['c',[.58,.50,.38],.4] if i%2 else BLK,yh=1.9,g=[BRN,BGR,WHI,BLA][i*5%4],t=[.17,.035,.028],pp=['c',[.17,.035,.028],.3])
SEEN=[(-485.9,-929),(-441.8,-951.9),(-488.3,-959.2),(-460.9,-973),(-461.4,-824.2),(-460.3,-850.7),(-427.7,-858.8),(-476.3,-889.5),(-367.2,-827),(-284.9,-836.1),(-337.8,-838.7),(-308.1,-848.5),(-367.7,-862.2),(-389.4,-875),(-418.9,-905),(-244.8,-830)]
for k in L.values():
    if k['w'][0] in'pbrt':k.setdefault('t',[.33,.34,.35])
GUESS=[]
for i,h in enumerate(H):
    if not h or i in L or i in J['drop'] or len(h)>14 and isinstance(h[14],dict) or len(h)>9 and h[9]==1 or min(math.hypot(h[0]-x,h[1]-z) for x,z in SEEN)>46:continue
    q=random.Random(i);GUESS.append(i);L[i]=dict(w=q.choice([GREY,GREY,GREY2,BLK,GREY]),s=q.choice([BLK,BLK,GREY,SILV]),y=q.choice([BLK,BLK,GREY]),yh=round(q.uniform(1.5,1.9),2),g=q.choice([BRN,GRY,WHI,BLA,RED,BGR,DKR]),t=[.33,.34,.35])
def trim(i,side,m):
    """moves one side of the yard inwards by m metres: F front, B back, L, R; the house stays where it is"""
    h=H[i];c,s=math.cos(h[2]),math.sin(h[2]);a={'R':-m/2,'L':m/2}.get(side,0);b={'F':-m/2,'B':m/2}.get(side,0);h[0]=round(h[0]+c*a-s*b,2);h[1]=round(h[1]+s*a+c*b,2);h[3 if side in'LR' else 4]-=m;h[10]=round(h[10]-a,2);h[7]=round(h[7]-b,2)
    h[3]=round(h[3],2);h[4]=round(h[4],2)
if not C.get('zip1'):
    for h in H:
        if h:
            while len(h)<11:h.append(0)
    trim(286,'F',8);trim(292,'B',12.6)
    for i in(281,285,289,290,1134,1140,1145,1147,1148,1151,1152,1234,1240,1242,1250,1111,1144,1143,1142,2480,279):   # what looks like roof up to the wall is a covered yard: every house has one behind a gate
        h=H[i];fg=h[4]/2-h[7]-h[6]/2;m=min(3.2,h[6]*.28)
        if fg<2.6:m=max(0,min(m,3.2-fg));h[6]=round(h[6]-m,2);h[7]=round(h[7]-m/2,2)
    trim(2532,'F',2);trim(281,'F',.7);trim(1136,'F',.7);trim(1134,'L',.6);trim(287,'L',.3)
    for i,sd,m in((279,'R',1.7),(287,'L',1.3),(1152,'R',1.5),(1146,'R',1.4),(1147,'R',0)):   # a strip of yard along the side street, so that the wall of the house has its windows
        h=H[i];h[5]=round(h[5]-m,2);h[10]=round(h[10]+(-m/2 if sd=='R' else m/2),2)
    H[316]=[-609.6,-795.2,-2.07,0,0,14.,8.4,0,1,0,0,0,.73,0,0]
    for i,k in L.items():
        h=H[i]
        if not h:continue
        while len(h)<15:h.append([0,.5,None,0][len(h)-11] if len(h)<15 else 0)
        h[14]=h[14] or 0;H[i]=h[:15]+[k]
    # ── how green the ground is ──
    G=Image.open(W+'green.jpg');qt=G.quantization;d=ImageDraw.Draw(G);T=lambda p:[((x+1000)/2,(z+1300)/2) for x,z in p]
    mz=[z for z in range(-1298,-896,4)]
    d.polygon(T([(WX(z)+4.6,z) for z in mz]+[(EX(z)-4.6,z) for z in mz[::-1]]),fill=205)
    for f,s in((WX,-1),(EX,1)):d.polygon(T([(f(z)+s*6.2,z) for z in mz]+[(f(z)+s*13,z) for z in mz[::-1]]),fill=225)
    d.polygon(T([(-672,-853),(-655,-884),(-641,-886),(-601,-803),(-633,-785),(-660,-826)]),fill=240);d.polygon(T([(-598,-868),(-590,-872),(-568,-828),(-576,-824)]),fill=215)
    d.polygon(T([(-699,-868),(-687,-846),(-676,-866),(-684,-900)]),fill=235);d.polygon(T([(-250,-829),(-240,-833),(-236,-826),(-247,-820)]),fill=235);d.polygon(T([(-274,-829),(-240,-842),(-232,-868),(-287,-868)]),fill=225)
    for a in GAP:
        if a[0]>-1300:d.rectangle(T([(WX(-1060)-14,a[0]),(EX(-1060)+3,a[1])]),fill=0)
    G.save(W+'green.jpg',qtables=qt)
    n=2048;F=np.fromfile(W+'ground.bin','u1').reshape(n,n);I=Image.fromarray(F>>4);d=ImageDraw.Draw(I);T=lambda p:[((x+4096)/4,(z+4096)/4) for x,z in p];mz=range(-1524,-1296,4)
    d.polygon(T([(WX(z)-14,z) for z in mz]+[(EX(z)+14,z) for z in list(mz)[::-1]]),fill=13);r=R[O[GR[0]]:O[GR[0]+1],:2];d.polygon(T([(-915,-1428),(-835,-1455),(-770,-1330),(-772,-1160),(-790,-1180)]),fill=13);((F&15)|(np.array(I)<<4)).astype('u1').tofile(W+'ground.bin')
    C['zip1']=1;R.astype('<f4').tofile(W+'roads.bin');wr('map.json',M);wr('houses.json',H)
# ── things ──
B=J['bazaar'];old=J.get('zip')
if old:
    for k,n in old['n'].items():del B[k][n:]
Z={'n':{k:len(B[k]) for k in('wl','tr','can','pr','cars')},'sc':[],'clear':[],'conc':[i for i,e in enumerate(E) if 924<=i<=940 or 977<=i<=985]};S=Z['sc'];put=lambda k,x,z,yaw=0,*a:S.append([k,round(float(x),2),round(float(z),2),round(float(yaw),3),*a])
def wire(p,h=1.3,style=0,k='wire',*a):
    for u,v in zip(p,p[1:]):
        l=math.hypot(v[0]-u[0],v[1]-u[1]);n=max(1,round(l/19));q=[(u[0]+(v[0]-u[0])*t/n,u[1]+(v[1]-u[1])*t/n) for t in range(n+1)]
        for e,f in zip(q,q[1:]):put(k,(e[0]+f[0])/2,(e[1]+f[1])/2,0,r1(e),r1(f),h,style,*a)
tree=lambda k,x,z,s:B['tr'].append([k,round(float(x),1),round(float(z),1),round(float(s),2)])
flat=lambda p,ly,col=None,dy=.05:put('flat',sum(q[0] for q in p)/len(p),sum(q[1] for q in p)/len(p),0,[r1(q) for q in p],ly,col,dy)
# the median: saplings in the north, olives, delineators, boards
for z in np.arange(-1520,-1070,7.):
    if not gap(z):tree('olive' if rng.random()<.25 else 'shrub' if rng.random()<.3 else 'poplar',MX(z)+rng.uniform(-.5,.5),z,rng.uniform(.16,.28))
for z in np.arange(-1048,-950,6.5):tree('olive',MX(z),z,rng.uniform(.42,.6))
for z in np.arange(-945,-900,7.):tree('shrub',MX(z),z,rng.uniform(.6,.9))
for a,b in GAP:
    for z in(a-.6,b+.6):
        for x in(-1.6,0,1.6):put('del',MX(z)+x,z,0,1)
    put('chev',MX(a-2.5),a-2.5,math.pi,1);put('chev',MX(b+2.5),b+2.5,0,1)
for z in np.arange(-1500,-920,36.):
    if not gap(z):put('del',WX(z)-4.9,z,0,0);put('del',EX(z)+4.9,z,0,1)
for x,z,w,h,y,c,t in((-670.7,-977.5,3.4,2.1,1.7,[.04,.30,.12],'پارێزگاریکردن لە درەخت و نەمام'),):
    for a in(.75,.75-math.pi):put('bill',x,z,a,w,h,y,c,t,'park')
put('bill',-656.2,-943.5,.4+math.pi,1.5,1.1,1.6,[.05,.19,.42]);put('bill',WX(-1115)-9,-1115,math.pi*.88,4.2,2.4,2.6,[.05,.19,.42])
put('bill',WX(-1240)-9.5,-1240,math.pi*1.02,3.6,2.2,2.4,[.62,.61,.57]);put('bill',-664,-853.5,-2.2,1.5,1.1,1.3,[.68,.68,.65])
# gravel: the junction, the crossing of the median, the municipality's fork
flat([(-734,-1078),(-722,-1080),(WX(-1070)-3.5,-1072),(WX(-1048)-3.5,-1046),(-714,-1044),(-722,-1054)],'gravel',[.27,.25,.22]);flat([(WX(-1064)+3.5,-1064.5),(EX(-1064)-3.5,-1063.5),(EX(-1057)-3.5,-1056),(WX(-1057)+3.5,-1056.5)],'gravel',[.27,.25,.22]);flat([(WX(-1304)+3.5,-1304),(EX(-1304)-3.5,-1304),(EX(-1296)-3.5,-1296),(WX(-1296)+3.5,-1296)],'gravel',[.27,.25,.22])
flat([(-672,-876),(-664,-905),(-651,-910),(-643,-892),(-654,-884)],'gravel',[.29,.27,.235])
# wire fences along the gravel road, dark ditch grass on the other side
for i in GR[:2]:p=line(i,5.6,st=19);wire(p,1.35)
p=line(GR[0],-6.2,st=6)
for x,z in p[::2]:tree('shrub',x+rng.uniform(-1,1),z,rng.uniform(.3,.5))
wire([(EX(-895)+10,-1088),(EX(-1105)+9.5,-1105)] if 0 else [(EX(-1078)+8,-1078),(EX(-1100)+8,-1100)],1.,0,'rail')
# the belt of conifers and broad-leaved trees east of the main road
for z in np.arange(-1190,-905,3.4):
    if -1075<z<-1048 or -1042<z<-1012:continue
    for o in(9.5,13.5):
        if rng.random()<.86:
            k='pine' if rng.random()<.5 else 'oak' if rng.random()<.7 else 'poplar';tree(k,EX(z)+o+rng.uniform(-1.2,1.2),z+rng.uniform(-1,1),rng.uniform(.38,.62) if k!='poplar' else rng.uniform(.4,.6))
blue=[.045,.13,.34];hut=lambda x,z,w,l,h,a,c=blue:B['can'].append([0,[r1((x+u*math.cos(a)+v*math.sin(a),z-u*math.sin(a)+v*math.cos(a))) for u,v in((-w/2,-l/2),(w/2,-l/2),(w/2,l/2),(-w/2,l/2))],h,h+.25,c,15])
hut(-662,-1036.5,3.4,3,2.2,.3);hut(-621.8,-910.8,5,4.4,2.3,.45);wire([(-655,-1048),(-660,-1040)],1.6);wire([(-660,-1032),(-655,-1014)],1.6)
# the two monuments at the entrance, low yellow blocks, rail and clipped trees farther in
for x,z in((-631.7,-894.6),(-625.8,-883.3)):put('mon',x,z,.49)
for a,b in((-638.5,-905),(-629,-889)):tree('olive',a,b,.55)
wire([(-620.5,-872),(-606.5,-843)],1.6,.75,'kb')
MI=lambda z:tuple(np.interp(z,[-891,-845.3,-794.3],[-630,-606.6,-580.6]) for _ in(0,))[0]
wire([(-591.5,-815),(-583,-798)],.95,0,'rail')
for z in(-838,-832,-826,-820,-812,-805,-798):tree('oak' if z%4 else 'olive',MI(z),z,.3 if z%4 else .5)
# ── the municipality's plot between the roads ──
Z['clear']+=[[[-676,-852],[-656,-886],[-641,-890],[-599,-800],[-633,-783],[-664,-822]],[[-700,-870],[-688,-846],[-674,-868],[-668,-905],[-684,-908]],[[-706,-866],[-700,-806],[-712,-798],[-782,-812],[-741,-870]]]
Z['clear']+=[[r1((WX(z)-7,z)) for z in range(-1520,-890,30)]+[r1((EX(z)+7,z)) for z in range(-1520,-890,30)][::-1]]
yw=lambda dx,dz:math.atan2(dx,dz)
put('exc',-661.7,-867,yw(6,-8.5));put('exc',-669.4,-858.5,yw(4.5,-7));put('dump',-645.8,-859,yw(-5.5,-9.5));put('dump',-670.6,-839.6,yw(-6,-7),[.66,.27,.02]);put('dump',-664.6,-842.6,yw(12,9));put('exc',-658.5,-843,yw(7,-3.5));put('lorry',-663.3,-829.4,2.4,[.62,.40,.05]);put('load',-681.7,-871,.35,[.64,.24,.03]);put('grad',-669.6,-904,.3)
B['can'].append([1,[[-683.3,-879.6],[-680.4,-878.8],[-673.2,-904.2],[-676.1,-905]],2.7,3.,[.10,.20,.36],15]);B['wl'].append([[-684.2,-879],[-677,-905.6],2.2,'plaster',[.06,.30,.38]])
put('cabin',-686.5,-891.5,.3,6,5,2.6,[.55,.56,.57])
for k in range(12):put('dead',-688.5+rng.uniform(-3,2.5),-846-k*2.3+rng.uniform(-.8,.8),rng.uniform(0,6),round(rng.uniform(6.5,10),1))
wire([(-690,-846),(-684.8,-872)],1.4,1);wire([(-700.5,-868),(-690,-846)],1.4,1);wire([(-660.5,-820),(-637,-783)],1.3,1);wire([(-676,-812),(-662,-789)],1.3,1);wire([(-655,-888),(-672.5,-856)],1.2)
for k in range(46):x=rng.uniform(-672,-640);z=-856+rng.uniform(-22,24)*.9;(z<-852-(x+672)*.0) and x+.55*z<-1110 and tree('shrub',x,z,rng.uniform(.3,.5))
# the pitch behind its netting
P4=[(-658,-837.5),(-633.3,-850.8),(-605.8,-806.7),(-636.7,-791.7)];wire(P4+[P4[0]],8.5,0,'mesh');flat(P4,'grass',[.10,.21,.05],.045)
for a,b in((P4[0],P4[3]),(P4[1],P4[2])):
    dx,dz=b[0]-a[0],b[1]-a[1];l=math.hypot(dx,dz);sg=1 if a is P4[0] else -1
    for t in(.12,.37,.63,.88):put('mast',a[0]+dx*t-sg*-dz/l*-1.1*-1,a[1]+dz*t-sg*dx/l*1.1*-1,yw(-dz*-sg,dx*-sg),11)
C2=[((P4[a][0]+P4[b][0])/2,(P4[a][1]+P4[b][1])/2) for a,b in((0,1),(3,2))]
for (x,z),(u,v) in zip(C2,C2[::-1]):
    a=yw(u-x,v-z);B['pr'].append(['goal',round(x+math.sin(a)*1.6,1),round(z+math.cos(a)*1.6,1),round(a,2),.8])
# ── the blue and white office with its yard of cabins ──
pl=J['places'];p3=pl[3];assert p3['at']==[-552,-868];p3['parts']=[a for a in p3['parts'] if a['s'] in'lc' and a['p'][0]!=[-566,-895]]
put('office',-581.5,-898,-1.116,14,14);put('cabin',-580,-873.7,2.036,11,13,3.3);put('cabin',-568.7,-844.7,2.036,10,20,3.3);put('cabin',-552.9,-864.5,.446,10,26,3.3);put('cabin',-564.5,-884.7,2.036,6.5,19,2.9);put('cabin',-560.3,-896.3,2.036,3.2,10,2.6,[.62,.63,.63])
put('low',-564.5,-862,.35);put('low',-560,-866.5,.35)
B['wl'].append([[-606.7,-896.5],[-594.6,-872.6],1.5,'rail',[.30,.47,.60],[[11,15.5,None,1]]])
for x,z in((-612.2,-893.5),(-609.6,-888.2),(-606.4,-881.5)):B['cars'].append([x,z,round(yw(9,19)+math.pi,2),0])
for x,z in((-603.5,-893),(-598.8,-884),(-594.5,-875.5)):tree('olive',x,z,.55)
tree('pine',-601,-900,.45);B['wl'].append([[-567.9,-823.3],[-558.6,-806.4],1.9,'plaster',[.55,.47,.34]]);B['wl'].append([[-495.2,-861.5],[-477.4,-830],1.9,'plaster',[.52,.45,.34]])
# ── the pen of the sheep: low blocks under blue sheets ──
p=next(q for q in pl if q['at']==[-745,-832]);p['k']='farm';p['parts']=[];p.pop('gate',None);w=p.pop('wall')or 0;p['wall']=None;del p['wall']
Q=[(-780,-812),(-741,-868),(-704,-834),(-745,-778)]
for a,b in zip(Q,Q[1:]+Q[:1]):
    l=math.hypot(b[0]-a[0],b[1]-a[1]);n=max(1,round(l/20))
    for t in range(n):
        u,v=[r1((a[0]+(b[0]-a[0])*k/n,a[1]+(b[1]-a[1])*k/n)) for k in(t,t+1)];B['wl'].append([u,v,1.35,'block',None,[[1.5,5,[.24,.13,.08]]] if a==Q[2] and t==0 else []])
for t in range(5):f=lambda a,b,k:r1((a[0]+(b[0]-a[0])*k,a[1]+(b[1]-a[1])*k));A,D,E_,F_=(-741.5,-864.2),(-733.5,-858.4),(-766.3,-805.9),(-775,-814);B['can'].append([0,[f(A,F_,t/5),f(A,F_,(t+1)/5),f(D,E_,(t+1)/5),f(D,E_,t/5)],1.9,2.3,[blue,[.10,.22,.42]][t%2],15])
for q in([(-741,-821.5),(-733,-815),(-727,-822),(-740,-823.8)],[(-733,-815),(-723.7,-807.5),(-717,-816),(-726,-823)],[(-717,-816),(-710.5,-826),(-714,-829),(-720,-823)]):B['can'].append([0,[r1(e) for e in q],1.75,2.1,blue,15])
Z['clear'].append([[-690,-840],[-672,-828],[-640,-780],[-706,-780],[-710,-795]]);tree('oak',-681,-812,.95)
for k in range(40):x=rng.uniform(-690,-668);z=rng.uniform(-832,-795);x-(-683)<(z+848)*.6-5 and x>-705+(-z-806)*.6 and tree('shrub',x,z,rng.uniform(.35,.6))
Z['clear'].append([[-620,-908],[-592,-908],[-572,-836],[-592,-832]])
for x,z in((-604,-903),(-598,-890),(-596,-884),(-591,-878)):tree('oak',x,z,rng.uniform(.38,.5))
# ── sheds, pond and rows of trees in the north-east ──
J['outer']['tun']=[q for q in J['outer']['tun'] if math.hypot((q[0][0]+q[1][0])/2+467,(q[0][1]+q[1][1])/2+959)>9]
B['can'].append([0,[[-475.2,-965.5],[-469.8,-968],[-459,-952.7],[-464.4,-950.2]],1.75,2.1,blue,15]);Z['clear'].append([[-485,-972],[-468,-976],[-446,-950],[-458,-938],[-480,-942]]);B['wl']+=[[[-475.4,-965.4],[-464.6,-950],1.6,'block',None],[[-459,-952.7],[-464.6,-950],1.6,'block',None]]
hut(-352.5,-856.5,5.5,4,2.1,.2);wire([(-355,-852),(-346,-852),(-345,-861),(-356,-862)],1.2)
flat([(-268.2,-855.5),(-262,-859.5),(-255.5,-861.8),(-250,-860),(-248.6,-856),(-251,-851.5),(-256,-850),(-265.5,-850.5)],'water',[.018,.028,.018],.07)
for k in range(44):a=k/44*6.283+rng.uniform(-.06,.06);tree('shrub',-258.3+math.cos(a)*(11.4+rng.uniform(0,1.3)),-855.8+math.sin(a)*(6.8+rng.uniform(0,1.2)),rng.uniform(.32,.55))
wire([(-288.5,-862),(-275.5,-831)],1.3);wire([(-275.5,-831),(-240,-844.5)],1.3)
for k in range(15):tree('pine',-277+k*2.6,-866.3+k*.12,rng.uniform(.42,.58))
wire([(-413,-912),(-398,-916),(-393.5,-906),(-405.5,-900.5)],1.5)
put('cabin',-470,-911.5,1.13,5,7.5,2.5,[.60,.61,.61],[.62,.62,.60])
HW=[0,4.3,5.2,5.6,9];LN=[shapely.LineString(R[O[i]:O[i+1],:2]).buffer((e[4] if len(e)>4 and e[4] else HW[e[2]])+.15,cap_style=2) for i,e in enumerate(E)];TR=shapely.STRtree(LN);on=lambda g:len(TR.query(g,predicate='intersects'))>0
x,z=-427,-860
while on(shapely.Point(x,z).buffer(1.3)):x+=.04;z+=.1
put('trafo',x,z,.42)
# nothing of all this stands in a street
S[:]=[q for q in S if not on(shapely.LineString(q[4:6]) if q[0] in('wire','rail') else shapely.Point(q[1:3])) or q[0]=='flat'];n=Z['n']['tr'];B['tr'][n:]=[q for q in B['tr'][n:] if not on(shapely.Point(q[1:3]))]
J['drop']=sorted(set(J['drop'])|set(DROP));J['zip']=Z;wr('places.json',J);print('things',len(S),'trees',len(B['tr'])-Z['n']['tr'],'houses by the pictures',len(L)-len(GUESS),'guessed',len(GUESS))
