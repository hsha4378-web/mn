#!/usr/bin/env python3
"""The bazaars of Halabja, Khurmal and Said Sadiq: along the main streets only shops, both sides, in one line 2 m behind the kerb with the door to that street (the pavement is those 2 m).
Shops that stood too far back, on the pavement or with the door to a side street come to the line; houses on these streets go (their numbers stay empty) and shops fill the gaps.
Behind them nothing stays empty but car parks, gardens and public places (OPEN and centre.json): side streets get houses where a plot was free, what is left inside a block gets
small buildings, and everything grows to the sides and backwards until it meets its neighbour. Carts and stalls come along. Then levels.mjs of the town.
  tools/bazaar.py halabja|khurmal|sadiq [--dry]     may be run again; tools/straight.py has to run before it, not after"""
import sys,os,json,math,collections,numpy as np
HERE=os.path.dirname(os.path.abspath(__file__));sys.path.insert(0,HERE+'/halabja');TOWN=sys.argv[1]
from shapely.geometry import Polygon,LineString,Point
from shapely import unary_union
from shapely.strtree import STRtree
from align import plot,Grid
from centre import pick,rnd,WALL,UPW
from outlines import CARPARKS,PARKS
W=HERE+'/../app/src/main/assets/www/map/'+TOWN+'/';PAVE=2.0
# the streets, each by points on it
CFG=dict(halabja=dict(ways=[[(3932,8402),(4000,8440),(4130,8490),(4293,8566),(4400,8613),(4460,8638)],[(4108,8588),(4155,8500),(4202,8460),(4291,8381),(4356,8312),(4431,8214),(4490,8130),(4530,8080)],
      [(4401,8262),(4395,8310),(4383,8414),(4395,8496),(4409,8535),(4418,8560),(4402,8612)],[(3928,8420),(3965,8467),(4020,8471),(4078,8470)]],
  # car parks, the garden on the hill, the wood, the school yard: as the satellite picture shows them
  open=[[(4307,8396),(4322,8389),(4378,8420),(4374,8436),(4352,8434),(4312,8412)],[(4046,8341),(4080,8341),(4080,8388),(4052,8388)],[(4306,8480),(4330,8466),(4356,8474),(4366,8500),(4362,8530),(4340,8547),(4312,8530)],
        [(4424,8516),(4470,8530),(4560,8600),(4560,8660),(4470,8630),(4426,8600),(4432,8560)],[(3930,8267),(3986,8267),(3986,8366),(3930,8380)]]),
 khurmal=dict(ways=[[(8672,-5070),(8765,-5046),(8791,-5036),(8822,-5001),(8845,-4945),(8859,-4901),(8868,-4865),(8895,-4780),(8915,-4715)],[(8765,-5046),(8788,-5080),(8849,-5126)],
      [(8664,-5055),(8732,-4982),(8776,-4949),(8841,-4895),(8862,-4868)],[(8893,-4842),(8922,-4760),(8953,-4662)],[(8800,-5095),(8820,-5060),(8866,-4993)]],
  open=[[(8838,-5054),(8853,-5050),(8948,-4912),(9012,-4835),(8998,-4825),(8930,-4900),(8908,-4918),(8884,-4952),(8864,-4990),(8836,-5030)],[(8922,-4822),(9120,-4760),(9120,-4690),(8966,-4676)],[(8783,-5016),(8800,-5014),(8812,-4990),(8800,-4984)],
        [(8627,-5104),(8676,-5104),(8676,-5072),(8627,-5080)]],),
 # the squares and car parks between the shops, the banks of the river; every street of class 3 inside area is a street of shops, and the lanes of the old bazaar (near: middle, how far)
 sadiq=dict(ways=[],area=[(-7560,-11300),(-7100,-11330),(-6700,-11260),(-6480,-11420),(-6230,-11440),(-6180,-11330),(-6420,-11230),(-6330,-11060),(-5960,-11080),(-5960,-10930),(-7060,-10880),(-7560,-11180)],near=(-6620,-11065,150),
  open=[[(-6560,-11176),(-6524,-11176),(-6512,-11120),(-6540,-11108),(-6566,-11130)],[(-6510,-11044),(-6498,-11046),(-6492,-11016),(-6512,-11016)],[(-6760,-11228),(-6728,-11236),(-6722,-11214),(-6752,-11204)],[(-6866,-11182),(-6838,-11186),(-6836,-11162),(-6862,-11158)]]))[TOWN]
WAYS=CFG['ways'];OPEN=[Polygon(p).buffer(0) for p in CFG['open']]
TR=['market','men','home','barber','elec','phone','shoe','pen','kids','sweet','tailor','fabric','market','kebab','veg']
M=json.load(open(W+'map.json'));R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4)[:,:2].astype(float);E=M['edges'];K=np.cumsum([0]+[e[3] for e in E])
for e in E:
    if not e[4]:e[4]=[0,4.3,5.2,5.6,9][e[2]]
H=json.load(open(W+'houses.json'));C=json.load(open(W+'centre.json'));cnt=collections.Counter()
import facades as FC
net=FC.Net(E,np.fromfile(W+'roads.bin','<f4').reshape(-1,4))
if 'area' in CFG:
    _A=Polygon(CFG['area'])
    for i in range(len(E)):
        q=R[K[i]:K[i+1]]
        if len(q)<2:continue
        l=LineString(q);m=q[len(q)//2]
        if l.length>24 and (E[i][2]==3 and _A.contains(Point(m)) or E[i][2]==2 and math.dist(m,CFG['near'][:2])<CFG['near'][2]):WAYS.append([tuple(q[0]),tuple(m),tuple(q[-1])])
    print('streets of shops',len(WAYS))
def storeys(x,z,w,D):                                          # Said Sadiq: storeys above the shops, the more the nearer to the middle; how many is a guess
    d=math.dist((x,z),(-6640,-11100))/560;f=rnd(round(x),round(z),'F');n=0 if d>1.5 else int(f*1.9) if d>.8 else int(f*2.9) if d>.45 else 1+int(f*3.2);c=[[.50,.47,.40],[.44,.42,.38],[.54,.46,.34],[.58,.56,.50],[.52,.42,.30],[.60,.52,.42]][int(rnd(round(x),'u')*6)]
    return [[0,round(w,2),.12,3.15,'wall',c,round(D-.5,1),round(3.15*q,2)] for q in range(n)]
# nothing stands over the channel of Said Sadiq, and its banks stay free
CHANNEL=[];_V=np.fromfile(W+'rivers.bin','<f4').reshape(-1,3);_o=0
for _q in M['rivers']:
    if len(_q)>3:CHANNEL+=[LineString(_V[_o+i:_o+i+2,:2]).buffer(max(_q[3][i:i+2])+2.4) for i in range(_q[1]-1)]
    _o+=_q[1]
if TOWN=='sadiq':CHANNEL+=[Polygon(g[0],g[1:]).buffer(0) for g in json.load(open(os.path.dirname(os.path.abspath(__file__))+'/sadiq/empty.json'))]   # where the picture shows no roofs nothing is filled in
class Way:
    def __init__(s,P):
        P=np.array(P,float)[:,:2];P=P[np.r_[True,np.hypot(*np.diff(P,axis=0).T)>.05]];s.p=P;s.hw=np.array([float(net.hw[net.near(*v)]) for v in P]);d=np.hypot(*np.diff(s.p,axis=0).T);s.s=np.r_[0,np.cumsum(d)];s.l=s.s[-1];s.g=LineString(s.p)
    def at(s,t):
        x=np.array([np.interp(t,s.s,s.p[:,k]) for k in(0,1)]);a,b=(np.array([np.interp(min(max(t+o,0),s.l),s.s,s.p[:,k]) for k in(0,1)]) for o in(-4,4));e=(b-a)/math.dist(a,b);return x,e,float(np.interp(t,s.s,s.hw))
    def spot(s,a,b,sd):                                        # the front line from a to b along the street on side sd: middle, direction to the street, width
        x,e,hw=s.at(a);y,f,hv=s.at(b);p=x+np.array([-e[1],e[0]])*sd*(hw+PAVE);q=y+np.array([-f[1],f[0]])*sd*(hv+PAVE);d=q-p;w=np.hypot(*d);n=np.array([d[1],-d[0]])/w*sd;m=(p+q)/2
        o=max(0,max(float(hh+PAVE-(v-m)@n) for t in np.linspace(a,b,5) for v,_,hh in[s.at(t)]));return m-n*o,n,float(w)
WY=[Way(net.path(p)) for p in WAYS];mine={i for i in range(len(E)) if K[i+1]-K[i]>1 and any(max(w.g.distance(Point(v)) for v in R[K[i]:K[i+1]])<.6 for w in WY)}
def shape(m,n,w,D):
    u=np.array([n[1],-n[0]]);return Polygon([m-u*w/2,m+u*w/2,m+u*w/2-n*D,m-u*w/2-n*D])
def poly(p):return Polygon(p).buffer(0)
RD=[(i,LineString(R[K[i]:K[i+1]]).buffer(E[i][4]+.45,cap_style=2)) for i in range(len(E)) if K[i+1]-K[i]>1];RT=STRtree([r[1] for r in RD])
SO=[poly(a['p']) for q in C['places'] for a in q.get('parts',[]) if len(a.get('p',[]))>2]+[poly(q['wall']) for q in C['places'] if len(q.get('wall') or [])>2]+CHANNEL+([poly(q['p']) for q in CARPARKS+PARKS] if TOWN=='halabja' else [])+OPEN;ST=STRtree(SO)
N0=len(H);SH={i:plot(h) for i,h in enumerate(H) if h};ID=list(SH);T=STRtree([SH[i] for i in ID])
def front(h):
    n=np.array([-math.sin(h[2]),math.cos(h[2])]);return np.array(h[:2])+n*(h[4]/2 if h[3] else h[7]+h[6]/2),n
# who looks at a bazaar street, and from how far
own=collections.defaultdict(list);faces=set();out=set()
for i,h in enumerate(H):
    if not h:continue
    f,n=front(h);b=None
    for k,w in enumerate(WY):
        if w.g.distance(Point(f))>32:continue
        s=w.g.project(Point(f));x,e,hw=w.at(s);v=x-f;d=np.hypot(*v);c=(v@n)/max(d,.01)
        if c<.72 or 0>=s or s>=w.l:continue
        g=d-hw
        if g<24 and (b is None or g<b[0]):b=(g,k,s,1 if (f-x)@np.array([-e[1],e[0]])>0 else -1,x)
    if b is None:continue
    ray=LineString([f+n*.3,b[4]]);o=[ID[j] for j in T.query(ray,predicate='intersects') if ID[j]!=i]
    if any(RD[j][0] not in mine and RD[j][1].intersection(ray).length>2 for j in RT.query(ray)) or any(SO[j].intersects(ray) for j in ST.query(ray)):continue
    if h[9]:own[b[1],b[3]].append([b[2],b[0],i,bool(o)])
    elif not o or b[0]<14:faces.add(i)
POOL=[]
def units(i):
    h=H[i];n=(h[15] if len(h)>15 else 0) or []
    if len(h)>14 and h[14]:POOL.extend([h[0],h[1],u[1],u[2],n[k] if k<len(n) else None] for k,u in enumerate(h[14]['u']))
for i,h in enumerate(H):
    if h and h[9] and not any(i==q[2] for v in own.values() for q in v) and (any(w.g.distance(Point(front(h)[0]))<(36 if TOWN=='halabja' else 30) for w in WY) and not any(o.distance(Point(h[:2]))<12 for o in OPEN[-2:-1] if TOWN=='khurmal') or i>22420 and TOWN=='halabja' and any(o.contains(Point(h[:2])) for o in OPEN)):units(i);out.add(i);cnt['shops of side streets']+=1
MINE={q[2] for v in own.values() for q in v}|out;PL=[];NEW=[];BIG={}
def ok(P,fr,me=()):
    if any(RD[j][1].intersection(P).area>.5 for j in RT.query(P)) or any(SO[j].intersection(P).area>.5 or SO[j].intersection(fr).area>1 for j in ST.query(P.union(fr))):return False
    if any(q.intersection(P).area>.3 or q.intersection(fr).area>.6 for q in PL):return False
    return not any(ID[j] not in MINE and H[ID[j]] and H[ID[j]][9] and SH[ID[j]].intersection(P).area>.5 for j in T.query(P))
def fit(m,n,w,Ds):
    fr=shape(m+n*1.9,n,max(.4,w-.5),1.8)
    for last,Ds_ in((0,Ds),(1,Ds)):                            # rather a shallow shop than a house of the street behind less
        for D in Ds_:
            P=shape(m,n,w,D)
            if ok(P,fr) and (last or not any(not H[ID[j]][9] and ID[j] not in faces and SH[ID[j]].intersection(P).area>2 for j in T.query(P) if H[ID[j]])):return P,D
    return None
for (k,sd),v in sorted(own.items()):
    w=WY[k];got=[]                                            # what stands nearer to the street has its place first
    for s,g,i,bl in sorted(v,key=lambda q:(q[3],q[1]>7,-H[q[2]][3])):
        h=H[i];W2=h[3] or h[5];a,b=s-W2/2,s+W2/2;hit=[q for q in got if a<q[1]-.05 and b>q[0]+.05];best=None
        for d in sorted([0]+[q[1]+W2/2-s+.02 for q in got]+[q[0]-W2/2-s-.02 for q in got]+[x for t in(1.5,3,4.5,6,8,10,13,16,20) for x in(t,-t)],key=abs):
            if abs(d)>26 or a+d<0 or b+d>w.l or any(a+d<q[1] and b+d>q[0] for q in got):continue
            m,n,wd=w.spot(a+d,b+d,sd);r=fit(m,n,W2,[t for t in(h[6],8.5,7,6,5) if t<=h[6]])
            if r:best=(a+d,b+d,m,n,*r);break
        if not best:
            units(i);out.add(i);cnt['shop rows without room']+=1;continue
        a,b,m,n,P,D=best;got.append((a,b));PL.append(P);c=m-n*D/2;old=front(h)[0];cnt['shop rows in the line']+=1;cnt['moved more than 1 m']+=math.dist(old,m)>1
        h[0],h[1],h[2]=round(float(c[0]),2),round(float(c[1]),2),round(math.atan2(-n[0],n[1])%(2*math.pi),3);h[4]=round(D+.1,2) if h[3] else 0;h[7]=0;h[13]=None;BIG[i]=D
        if D<h[6] and len(h)>14 and h[14]:
            for u in h[14].get('up',[]):u[6]=round(D-.5,1)
        h[6]=D;NEW.append((i,P,m,n,old))
for i in out:H[i]=None
# the gaps
for k,w in enumerate(WY):
    for sd in(1,-1):
        run=[];s=.5
        def end():
            global run
            if len(run)>1:
                a,b=run[0],run[-1]+3.4;m,n,wd=w.spot(a,b,sd);r=fit(m,n,wd-.05,(9,8,7,6,5))
                if r:
                    P,D=r;S=(round(float(m[0])),round(float(m[1])));u=[];NM=[];ww=round((wd-.05)/len(run),2);l=''
                    for j in range(len(run)):
                        t=pick([q for q in TR if q!=l],S,j,'t');l=t;q=min(POOL,key=lambda q:(q[4] is None,math.dist(q[:2],m)),default=None);q=q if q and (q[4] or math.dist(q[:2],m)<120) else None
                        if q:POOL.remove(q);u.append([ww,q[2],q[3]]);NM.append(q[4]);continue
                        NM.append(None);u.append([ww,t,1 if rnd(S,j,'o')<.6 else 0])
                    B=dict(u=u,w=pick(WALL,S,1),k=1,aw=[[.58,.24,.03],[.62,.60,.56]])
                    if TOWN=='sadiq':
                        B['up']=storeys(*m,ww*len(run),D)
                        if not B['up']:del B['up']
                    elif rnd(S,2)<.25:B['up']=[[0,round(ww*len(run),2),.12,3.15,'wall',pick(UPW,S,3),round(D-.5,1)]]
                    c=m-n*D/2;H.append([round(float(c[0]),2),round(float(c[1]),2),round(math.atan2(-n[0],n[1])%(2*math.pi),3),round(ww*len(run)+.1,2),round(D+.1,2),round(ww*len(run),2),D,0,1,1,0,int(rnd(S,5)*4),round(.4+rnd(S,6)*.4,2),None,B]+([NM] if any(NM) else []));PL.append(P);NEW.append((len(H)-1,P,m,n,None));cnt['new rows']+=1;cnt['new shops']+=len(run)
            run=[]
        while s+3.4<w.l:
            m,n,wd=w.spot(s,s+3.4,sd)
            if fit(m,n,wd-.05,(5,)) and not any(SO[j].intersects(shape(m,n,wd,16)) for j in ST.query(shape(m,n,wd,16))):       # not before a public building
                run.append(s);s+=3.4
                if len(run)>6:end()
            else:
                if run:end();s+=.0
                s+=.5
        end()
NT=STRtree(PL)
for i,h in enumerate(H[:N0]):
    if h and not h[9] and (i in faces or any(PL[j].intersection(SH[i]).area>1.5 or shape(NEW[j][2]+NEW[j][3]*1.9,NEW[j][3],1,1.8).intersects(SH[i]) for j in NT.query(SH[i].buffer(2)))):H[i]=None;cnt['houses gone']+=1
# ── nothing empty behind the shops
ZONE=unary_union([w.g.buffer(125 if TOWN=='halabja' else 105) for w in WY]);HARD=[q[1] for q in RD if q[1].intersects(ZONE)]+[q.buffer(.7) for q in SO if q.intersects(ZONE)];HT=STRtree(HARD);G=Grid();P={}
for i,h in enumerate(H):
    if h and ZONE.distance(Point(h[:2]))<30:P[i]=plot(h,.06);G.add(i,P[i])
for i in list(P):                                              # the pavement before the shops of the main streets stays free
    if P[i] and i in {q[0] for q in NEW}:
        n=np.array([-math.sin(H[i][2]),math.cos(H[i][2])]);G.add(('f',i),shape(np.array(H[i][:2])+n*(H[i][6]/2+1.9),n,H[i][5],1.8))
WYB=unary_union([w.g.buffer(float(max(w.hw))+7.5) for w in WY])   # the first line on a main street is for shops alone
clearof=lambda p,me=None:not any(HARD[j].intersects(p) for j in HT.query(p)) and not G.hit(p,me)
LK=[(h[0],h[1],h[16]) for h in H if h and len(h)>16 and h[16] and ZONE.contains(Point(h[:2]))];XY=np.array([q[:2] for q in LK]) if LK else None
def lk(x,z):
    k=np.argsort(np.hypot(XY[:,0]-x,XY[:,1]-z))[:7];return json.loads(json.dumps(LK[k[int(rnd(round(x),round(z),'l')*len(k))]][2]))
def put(h):H.append(h);i=len(H)-1;P[i]=plot(h,.06);G.add(i,P[i])
# free plots along the side streets
for e in range(len(E)):
    if e in mine or K[e+1]-K[e]<2:continue
    g=LineString(R[K[e]:K[e+1]])
    if not g.intersects(ZONE):continue
    for sd in(1,-1):
        s=0.
        while s<g.length:
            done=False
            for w in(9.5,8,6.5):
                if s+w>g.length+3:continue
                a,b=(np.array(g.interpolate(min(t,g.length)).coords[0]) for t in(s,s+w));l=math.dist(a,b)
                if l<w*.7:continue
                d=(b-a)/l;n=np.array([d[1],-d[0]])*sd;m=(a+b)/2-n*(E[e][4]+1.35)          # n looks at the street
                if not ZONE.contains(Point(m)) or WYB.intersects(shape(m,n,w-.6,5)) or not clearof(shape(m+n*.9,n,w-.6,.8)):continue
                for D in(15,12.5,10.5,8.5,6.5):
                    if clearof(shape(m,n,w-.1,D)):break
                else:continue
                c=m-n*D/2;t=math.atan2(-n[0],n[1])%(2*math.pi);bd=min(D-(4.2 if D>12 else 2.8 if D>8 else .6),10.5);o=round(-(D-bd)/2+.25,2) if D>8 else 0;x,z=float(c[0]),float(c[1])
                put([round(x,2),round(z,2),round(t,3),round(w-.1,2),D,round(w-.7,2),round(bd,2),o,2 if rnd(round(x),round(z),2)<.2 else 1,0,0,int(rnd(round(x),round(z))*8),.5,None,0,0,lk(x,z)]);cnt['new houses']+=1;done=True;break
            s+=w if done else 1.
# inside the blocks: small buildings on what no street reaches
def room():
    x0,z0,x1,z1=ZONE.bounds;gx,gz=np.meshgrid(np.arange(x0,x1,2.),np.arange(z0,z1,2.));return [(a,b) for a,b in zip(gx.ravel(),gz.ravel())]
from shapely import contains_xy
gx=np.array(room());gx=gx[contains_xy(ZONE,gx[:,0],gx[:,1])];CEN=[(i,H[i][0],H[i][1],H[i][2]) for i in P if isinstance(i,int) and H[i]];CX=np.array([q[1:3] for q in CEN])
RL=unary_union(HARD[:sum(1 for q in RD if q[1].intersects(ZONE))])
# not between two carriageways, not on a narrow strip: only where a block is at least 18 m deep, and 3 m from any kerb
BLK=ZONE.buffer(30).difference(RL).buffer(-9).buffer(6.5);gx=gx[contains_xy(BLK,gx[:,0],gx[:,1])]
for w,D in((13,11),(10,10),(8.5,8),(7,6.5)):
    for x,z in gx:
        q=Point(x,z)
        if G.hit(q.buffer(.6)):continue
        t=CEN[int(np.argmin(np.hypot(CX[:,0]-x,CX[:,1]-z)))][3];n=np.array([-math.sin(t),math.cos(t)]);p=shape(np.array([x,z])+n*D/2,n,w,D)
        if not clearof(p) or RL.distance(p)<2.5 or WYB.intersects(p):continue
        h=[round(float(x),2),round(float(z),2),round(t,3),0,0,w-.1,D-.1,0,2 if w>8 and rnd(round(x),round(z),2)<.22 else 1,0,0,int(rnd(round(x),round(z))*8),round(.3+rnd(round(z))*.5,2),None];put(h);cnt['buildings inside']+=1
# everything grows until it meets its neighbour
def grow(h,side,g):
    o=json.loads(json.dumps(h[:14]));c,s_=math.cos(h[2]),math.sin(h[2]);dx,dz=((0,-g/2),(-g/2,0),(g/2,0))[side];o[0]+=c*dx-s_*dz;o[1]+=s_*dx+c*dz
    j=(4,3,3)[side];k=(6,5,5)[side]
    if h[3]:o[j]+=g
    o[k]+=g;return o
new=set(range(N0,len(H)));tot=0
base={i:(H[i][3] or H[i][5],H[i][4] or H[i][6]) for i in P if isinstance(i,int) and H[i]}
for step in(2.,1.,.5,.25):
    for rn in range(9 if step==2 else 4):
        any_=0
        for i in base:
            h=H[i]
            if not ZONE.contains(Point(h[:2])) or i not in P:continue
            bw,bd=base[i];sh=h[9]
            for side in(0,1,2):
                q=h[4] if h[3] else h[6]
                if side==0 and q+step>(24 if sh else max(bd*1.7,bd+6)) or side and (h[3] or h[5])+step>(bw+3.4 if sh else max(bw*1.45,bw+3.5)):continue
                o=grow(h,side,step)
                if side and sh and any((RL.distance(P[i])<1.0,)) and 0:continue
                p=plot(o,.06)
                if not clearof(p,i) and not (any(HARD[j].intersects(P[i]) for j in HT.query(P[i])) and 0):continue
                if side and sh and G.hit(shape(np.array(o[:2])+np.array([-math.sin(o[2]),math.cos(o[2])])*(o[6]/2+1.9),np.array([-math.sin(o[2]),math.cos(o[2])]),o[5]-.3,1.8),('f',i)) and G.hit(shape(np.array(o[:2])+np.array([-math.sin(o[2]),math.cos(o[2])])*(o[6]/2+1.7),np.array([-math.sin(o[2]),math.cos(o[2])]),o[5]-.3,1.2),i):continue
                if side and sh and len(h)>14 and h[14]:
                    k=o[5]/h[5]
                    for u in h[14]['u']:u[0]=round(u[0]*k,3)
                    for u in h[14].get('up',[]):u[0]=round(u[0]*k,2);u[1]=round(u[1]*k,2)
                if side==0 and sh and len(h)>14 and h[14]:
                    for u in h[14].get('up',[]):u[6]=round(u[6]+step,1)
                h[:14]=o;h[13]=None;G.pop(i,P[i]);P[i]=p;G.add(i,p);any_+=1
        tot+=any_
        if not any_:break
for i in base:
    h=H[i]
    for k in(0,1,3,4,5,6):h[k]=round(float(h[k]),2)
cnt['steps grown']=tot;Z_=ZONE.difference(unary_union(HARD));print('empty before the pavements, of the ground of the blocks',round(1-unary_union([p for p in P.values()]).intersection(Z_).area/Z_.area,3))
PL=[P[q[0]] if q[0] in P else q[1] for q in NEW]+[p for i,p in P.items() if i not in {q[0] for q in NEW}];NEW=[(i,P[i],np.array(H[i][:2])+np.array([-math.sin(H[i][2]),math.cos(H[i][2])])*H[i][6]/2,n,o) for i,_,m,n,o in NEW];NT=STRtree(PL)
# carts, stalls, men and parked cars: in front of the shops on the pavement, none in a wall
FR=[shape(m+n*(PAVE+.2),n,math.dist(*P.exterior.coords[:2]),PAVE+.2) for i,P,m,n,o in NEW]
def seat(q,x,z,off):
    """the place before the shop next to it, off metres before its wall"""
    p=np.array([x,z]);P_=Point(x,z);j=min(range(len(NEW)),key=lambda j:PL[j].distance(P_));d=PL[j].distance(P_)
    if d>13:return p,False
    m,n=NEW[j][2:4];r=(p-m)@n;hw=math.dist(*PL[j].exterior.coords[:2])/2;u=np.array([n[1],-n[0]]);t=min(max((p-m)@u,-hw+.6),hw-.6)
    if -11<r<.3+off or r<11 and d<9 and (p-m)@n>0 and any(RD[j_][0] in mine for j_ in RT.query(P_.buffer(12))) and abs((p-m)@u)<hw+1:return m+n*off+u*t,True
    return p,False
def clean(key,ix,off,gap):
    A=[];S_=[]
    for q in C[key]:
        p,mv=seat(q,q[ix],q[ix+1],off);b=Point(p)
        if mv and any(math.dist(p,s)<gap for s in S_):                # a little further along
            for d in(2.7,-2.7,5.4,-5.4,8.1,-8.1,11,-11,14,-14):
                e=WY[min(range(len(WY)),key=lambda k:WY[k].g.distance(b))].g;t=e.project(b);v=e.interpolate(t+d);u=e.interpolate(t);r,m2=seat(q,p[0]+v.x-u.x,p[1]+v.y-u.y,off)
                if m2 and all(math.dist(r,s)>=gap for s in S_):p=r;b=Point(p);break
            else:cnt[key+' dropped']+=1;continue
        if any(PL[j].distance(b)<.35 for j in NT.query(b.buffer(1))) or mv and any(RD[j][1].contains(b) for j in RT.query(b)):cnt[key+' dropped']+=1;continue
        if mv:S_.append(p);q[ix],q[ix+1]=round(float(p[0]),2),round(float(p[1]),2);cnt[key+' moved']+=1
        A.append(q)
    C[key]=A
clean('pr',1,1.05,2.6);clean('sp',0,.6,1.2)
for key,ix,r in(('cars',0,1.3),('tr',1,.8)):
    n0=len(C[key]);C[key]=[q for q in C[key] if not any(PL[j].distance(Point(q[ix],q[ix+1]))<r or j<len(FR) and FR[j].distance(Point(q[ix],q[ix+1]))<.2 for j in NT.query(Point(q[ix],q[ix+1]).buffer(4)))];cnt[key+' gone']=n0-len(C[key])
n0=len(C['wl']);C['wl']=[q for q in C['wl'] if not any((PL[j].union(FR[j]) if j<len(FR) else PL[j]).intersection(LineString(q[:2])).length>.4 for j in NT.query(LineString(q[:2]).buffer(3)))];cnt['walls gone']=n0-len(C['wl'])
t=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);tx,tz=t[:,0]/4+M['x'],t[:,1]/4+M['z'];bz=ZONE.bounds;keep=np.ones(len(t),bool)
for i in np.nonzero((tx>bz[0])&(tx<bz[2])&(tz>bz[1])&(tz<bz[3]))[0]:
    b=Point(tx[i],tz[i]);keep[i]=not any(PL[j].distance(b)<.5 for j in NT.query(b.buffer(1)))
cnt['trees gone']=int((~keep).sum())
print(dict(cnt),len(H),'names without a place',[q[4]['n'] for q in POOL if q[4]],'streets',[round(w.l) for w in WY])
if '--dry' not in sys.argv:
    json.dump(H,open(W+'houses.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(C,open(W+'centre.json','w'),ensure_ascii=False,separators=(',',':'));t[keep].tofile(W+'trees.bin');M['nt']=int(keep.sum())*3;json.dump(json.load(open(W+'map.json'))|{'nt':M['nt']},open(W+'map.json','w'),ensure_ascii=False,separators=(',',':'))
