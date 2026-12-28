#!/usr/bin/env python3
"""The bazaar streets of Halabja: only shops, both sides, in one line 2 m behind the kerb with the door to the street (the pavement is those 2 m).
Shops that stood too far back or on the pavement come to the line, houses on these streets go (their numbers stay empty) and shops fill the gaps;
side streets, public buildings, parks and car parks stay open. Carts and stalls come along. Then levels.mjs.
  bazaar.py [--dry]     may be run again"""
import sys,os,json,math,collections,numpy as np
HERE=os.path.dirname(os.path.abspath(__file__));sys.path.insert(0,HERE)
from shapely.geometry import Polygon,LineString,Point
from shapely.strtree import STRtree
from align import plot
from centre import pick,rnd,WALL,UPW
from outlines import CARPARKS,PARKS
W=HERE+'/../../app/src/main/assets/www/map/halabja/';PAVE=2.0
# the streets, each by points on it
WAYS=[[(3932,8402),(4000,8440),(4130,8490),(4293,8566),(4400,8613),(4460,8638)],[(4108,8588),(4155,8500),(4202,8460),(4291,8381),(4356,8312),(4431,8214),(4490,8130),(4530,8080)],
      [(4401,8262),(4395,8310),(4383,8414),(4395,8496),(4409,8535),(4418,8560),(4402,8612)],[(3928,8420),(3965,8467),(4020,8471),(4078,8470)]]
TR=['market','men','home','barber','elec','phone','shoe','pen','kids','sweet','tailor','fabric','market','kebab','veg']
M=json.load(open(W+'map.json'));R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4)[:,:2].astype(float);E=M['edges'];K=np.cumsum([0]+[e[3] for e in E])
for e in E:
    if not e[4]:e[4]=[0,4.3,5.2,5.6,9][e[2]]
H=json.load(open(W+'houses.json'));C=json.load(open(W+'centre.json'));cnt=collections.Counter()
import facades as FC
net=FC.Net(E,np.fromfile(W+'roads.bin','<f4').reshape(-1,4))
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
SO=[poly(a['p']) for q in C['places'] for a in q.get('parts',[]) if len(a.get('p',[]))>2]+[poly(q['wall']) for q in C['places'] if len(q.get('wall') or [])>2]+[poly(q['p']) for q in CARPARKS+PARKS];ST=STRtree(SO)
SH={i:plot(h) for i,h in enumerate(H) if h};ID=list(SH);T=STRtree([SH[i] for i in ID])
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
MINE={q[2] for v in own.values() for q in v};PL=[];NEW=[]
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
            out.add(i);cnt['shop rows without room']+=1;continue
        a,b,m,n,P,D=best;got.append((a,b));PL.append(P);c=m-n*D/2;old=front(h)[0];cnt['shop rows in the line']+=1;cnt['moved more than 1 m']+=math.dist(old,m)>1
        h[0],h[1],h[2]=round(float(c[0]),2),round(float(c[1]),2),round(math.atan2(-n[0],n[1])%(2*math.pi),3);h[4]=round(D+.1,2) if h[3] else 0;h[7]=0;h[13]=None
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
                    P,D=r;S=(round(float(m[0])),round(float(m[1])));u=[];ww=round((wd-.05)/len(run),2);l=''
                    for j in range(len(run)):
                        t=pick([q for q in TR if q!=l],S,j,'t');l=t;u.append([ww,t,1 if rnd(S,j,'o')<.6 else 0])
                    B=dict(u=u,w=pick(WALL,S,1),k=1,aw=[[.58,.24,.03],[.62,.60,.56]])
                    if rnd(S,2)<.25:B['up']=[[0,round(ww*len(run),2),.12,3.15,'wall',pick(UPW,S,3),round(D-.5,1)]]
                    c=m-n*D/2;H.append([round(float(c[0]),2),round(float(c[1]),2),round(math.atan2(-n[0],n[1])%(2*math.pi),3),round(ww*len(run)+.1,2),round(D+.1,2),round(ww*len(run),2),D,0,1,1,0,int(rnd(S,5)*4),round(.4+rnd(S,6)*.4,2),None,B]);PL.append(P);NEW.append((len(H)-1,P,m,n,None));cnt['new rows']+=1;cnt['new shops']+=len(run)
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
for i,h in enumerate(H[:max(ID)+1]):
    if h and not h[9] and (i in faces or any(PL[j].intersection(SH[i]).area>1.5 or shape(NEW[j][2]+NEW[j][3]*1.9,NEW[j][3],1,1.8).intersects(SH[i]) for j in NT.query(SH[i].buffer(2)))):H[i]=None;cnt['houses gone']+=1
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
    n0=len(C[key]);C[key]=[q for q in C[key] if not any(PL[j].distance(Point(q[ix],q[ix+1]))<r or FR[j].distance(Point(q[ix],q[ix+1]))<.2 for j in NT.query(Point(q[ix],q[ix+1]).buffer(4)))];cnt[key+' gone']=n0-len(C[key])
n0=len(C['wl']);C['wl']=[q for q in C['wl'] if not any(PL[j].union(FR[j]).intersection(LineString(q[:2])).length>.4 for j in NT.query(LineString(q[:2]).buffer(3)))];cnt['walls gone']=n0-len(C['wl'])
t=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);S0=(M.get('X0',0),M.get('Z0',0))
print(dict(cnt),len(H),'faces',len(faces),'way lengths',[round(w.l) for w in WY],'tree range',t.min(0),t.max(0),[k for k in M if k!='edges'][:20])
if '--dry' not in sys.argv:
    json.dump(H,open(W+'houses.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(C,open(W+'centre.json','w'),ensure_ascii=False,separators=(',',':'))
