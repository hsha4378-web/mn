"""Puts the hand-traced public places of Sirwan (places1.py, places2.py) and every name OpenStreetMap knows into one file for the game.
python3 tools/sirwan/places.py <www/map/sirwan>      after city.py, roofs.py and tones.py
Output places.json: places, the houses they replace (drop), buildings with shops to add (add), names of shops (shops: house number -> one entry per shop),
parks and paths, name boards that stand alone, planted islands, steps."""
import sys,json,math,os
import numpy as np
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from places2 import P,PARKS,ISLES,STANDS,ROWS,BUMPS
import outer as OUT
def corners(x,z,w,d,t):c,s=math.cos(t),math.sin(t);return [(x+c*a*w/2-s*b*d/2,z+s*a*w/2+c*b*d/2) for a,b in((-1,-1),(1,-1),(1,1),(-1,1))]
def farm(p,h,s,r):P.append(dict(k='farm',name='',at=tuple(round(sum(q[i] for q in p)/len(p),1) for i in(0,1)),parts=[dict(p=p,h=h,s=s,r=r)],wall=None,wh=2))
for q in OUT.FARM:farm(*q)
for x,z,w,d,t,r in OUT.SHED:farm(corners(x,z,w,d,t),2.7,'l',r)
for q,h,s,L in OUT.ROOMS:          # walls without a roof; the walls inside are given as shares of the first side and of the fourth
    farm(q,h,s,0);f=lambda u,v:[round((1-v)*((1-u)*q[0][k]+u*q[1][k])+v*((1-u)*q[3][k]+u*q[2][k]),2) for k in(0,1)];P[-1]['parts'][0]['n']=[f(a,b)+f(c,d) for a,b,c,d in L]
# halls, greenhouses and fields under low arches around the town, found in the big picture (around.py)
AR=json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'around.json')))
for x,z,t,w,d,h,r in AR['halls']:farm(corners(x,z,w,d,t),h,'g',r)
OUT.TUNNEL+=[(*q,1) for q in AR['tun']];OUT.LOW+=[tuple(q) for q in AR['low']]
for q in OUT.LOW:P.append(dict(k='field',name='',at=tuple(round(sum(e[i] for e in q[0])/len(q[0]),1) for i in(0,1)),parts=[],wall=None,wh=2,pave=[dict(p=list(q[0]),k='s')]))
next(q for q in P if q['k']=='nursery')['pave']=[dict(p=list(q[0]),k='s') for q in OUT.SEED]
import bazaar as BZ
W=sys.argv[1];M=json.load(open(W+'/map.json'));H=json.load(open(W+'/houses.json'))
R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4);hw=np.zeros(len(R));kd=np.zeros(len(R),int);o=0
for a,b,k,n,w,one in M['edges']:hw[o:o+n]=w;kd[o:o+n]=k;o+=n
# points of OpenStreetMap do not lie exactly on the picture everything was traced from: streets.json says how far to move them (as in city.py)
FIT={k:np.array(v,float) for k,v in json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'streets.json'))).items() if k not in('main','hold')}
def moved(x,z):
    q,f=FIT['shift'],FIT['fine'];w=np.exp(-((q[:,0]-x)**2+(q[:,1]-z)**2)/2/170**2);far=(w@q[:,2:]+1e-3*np.median(q[:,2:],0))/(w.sum()+1e-3)
    d=np.hypot(f[:,0]-x,f[:,1]-z);i=np.argsort(d)[:10];w=np.exp(-d[i]**2/2/14**2);d=((w[:,None]*f[i,2:]/10).sum(0)+.02*far)/(w.sum()+.02);return x+float(d[0]),z+float(d[1])
def road(x,z,kmin=1):
    d=np.hypot(R[:,0]-x,R[:,1]-z)-hw;d=np.where(kd>=kmin,d,1e9);i=int(d.argmin());return float(d[i]),float(R[i,0]),float(R[i,1])
SA=np.flatnonzero(np.r_[np.diff(np.repeat(np.arange(len(M['edges'])),[e[3] for e in M['edges']]))==0,False]);SD=(R[SA+1,:2]-R[SA,:2]).astype(float);SL=(SD**2).sum(1)+1e-9
def near(p,m=14):          # the pieces of street around an outline
    q=np.array(p,float);a,b=q.min(0)-m,q.max(0)+m;P0,P1=R[SA,:2],R[SA+1,:2];return np.flatnonzero((np.maximum(P0,P1)>a).all(1)&(np.minimum(P0,P1)<b).all(1))
def edge(x,z,K):
    if not len(K):return 99.
    i=SA[K];t=np.clip(((x-R[i,0])*SD[K,0]+(z-R[i,1])*SD[K,1])/SL[K],0,1);return float((np.hypot(R[i,0]+SD[K,0]*t-x,R[i,1]+SD[K,1]*t-z)-hw[i]).min())
def trim(p,gap=.25,far=4.5):
    """an outline drawn by hand may reach a little into a street: such sides move in; also gives how far each side moved"""
    n=len(p);K=near(p);A=sum(p[i][0]*p[(i+1)%n][1]-p[(i+1)%n][0]*p[i][1] for i in range(n));L=[];S=[]
    for i in range(n):
        (ax,az),(bx,bz)=p[i],p[(i+1)%n];l=math.hypot(bx-ax,bz-az) or 1;ux,uz=(bx-ax)/l,(bz-az)/l;nx,nz=(-uz,ux) if A>0 else (uz,-ux);m=0
        for k in range(int(l)+2):
            x,z=ax+ux*min(k,l),az+uz*min(k,l);s=0
            if edge(x,z,K)>=gap:continue
            while s<far and edge(x+nx*s,z+nz*s,K)<gap:s+=.2
            if s<far:m=max(m,s)
        L.append((ax+nx*m,az+nz*m,ux,uz));S.append((nx*m,nz*m))
    if not any(a or b for a,b in S):return p,S
    q=[]
    for i in range(n):
        (ax,az,ux,uz),(bx,bz,vx,vz)=L[i-1],L[i];c=ux*vz-uz*vx
        if abs(c)<.2:q.append((p[i][0]+(S[i-1][0]+S[i][0])/2,p[i][1]+(S[i-1][1]+S[i][1])/2));continue
        t=((bx-ax)*vz-(bz-az)*vx)/c;q.append((ax+ux*t,az+uz*t))
    if n<8 and min(obb(q)[4:])<min(2.6,min(obb(p)[4:])*.8):          # too thin now: move it as a whole instead
        k=max(range(n),key=lambda i:math.hypot(*S[i]));return [(x+S[k][0],z+S[k][1]) for x,z in p],[S[k]]*n
    return q,S
def inside(p,x,z):
    c=False;j=len(p)-1
    for i in range(len(p)):
        if (p[i][1]>z)!=(p[j][1]>z) and x<(p[j][0]-p[i][0])*(z-p[i][1])/(p[j][1]-p[i][1])+p[i][0]:c=not c
        j=i
    return c
def dist(p,x,z):
    b=1e9
    for i in range(len(p)):
        ax,az=p[i];bx,bz=p[(i+1)%len(p)];dx,dz=bx-ax,bz-az;t=min(1,max(0,((x-ax)*dx+(z-az)*dz)/(dx*dx+dz*dz+1e-9)));b=min(b,math.hypot(ax+dx*t-x,az+dz*t-z))
    return b
def obb(p):
    best=None
    for i in range(len(p)):
        dx,dz=p[(i+1)%len(p)][0]-p[i][0],p[(i+1)%len(p)][1]-p[i][1];l=math.hypot(dx,dz)
        if l<.5:continue
        ux,uz=dx/l,dz/l;a=[q[0]*ux+q[1]*uz for q in p];b=[-q[0]*uz+q[1]*ux for q in p];w,d=max(a)-min(a),max(b)-min(b)
        if best is None or w*d<best[0]:
            ca,cb=(max(a)+min(a))/2,(max(b)+min(b))/2;best=(w*d,ca*ux-cb*uz,ca*uz+cb*ux,ux,uz,w,d)
    _,x,z,ux,uz,w,d=best
    if d>w:ux,uz,w,d=-uz,ux,d,w
    return x,z,ux,uz,w,d          # middle, direction of the long side, length, depth
r1=lambda p:[[round(a,1),round(b,1)] for a,b in p]
def clear_of(p,gap=.4,far=3.2):
    """a small building that stands with a corner in a lane: moved away from it as a whole"""
    p=[tuple(e) for e in p];n=len(p);o=p
    for _ in range(12):
        K=near(p);q=p+[((p[i][0]+p[(i+1)%n][0])/2,(p[i][1]+p[(i+1)%n][1])/2) for i in range(n)];e,(x,z)=min((edge(*c,K),c) for c in q)
        if e>=gap:return p
        g=[edge(x+.2,z,K)-edge(x-.2,z,K),edge(x,z+.2,K)-edge(x,z-.2,K)];l=math.hypot(*g) or 1;k=min(.6,gap-e+.05);p=[(a+g[0]/l*k,b+g[1]/l*k) for a,b in p]
    if math.dist(p[0],o[0])>=far:print('  stands in a lane',[round(v,1) for v in o[0]],'moved',round(math.dist(p[0],o[0]),1),'rest',round(e,2))
    return p if math.dist(p[0],o[0])<far else o
places=[];add=[];drop=set();names={}
for n,q in enumerate(P):
    s=dict(q);wall=s.get('wall');parts=[dict(p=r1(clear_of(trim(a['p'])[0]) if s['k']=='farm' and 'n' not in a else trim(a['p'])[0]),h=a['h'],s=a['s'],r=a['r'],**({'n':a['n']} if 'n' in a else {})) for a in s['parts'] if a['s']!='x']
    if wall:
        new,S=trim(wall);G=[]
        for x,z in s.get('gate') or []:          # a gate stays in its wall
            i=min(range(len(wall)),key=lambda i:dist([wall[i],wall[(i+1)%len(wall)]],x,z));G.append((x+S[i][0],z+S[i][1]))
        if s.get('gate'):s['gate']=G
        wall=s['wall']=new
    for a in parts:
        if a['s'] in 'vk':          # rows of shops are built like the other shops of the town
            x,z,ux,uz,w,d=obb(a['p']);fx,fz=s.get('front') or road(x,z)[1:];nx,nz=-uz,ux
            if (fx-x)*nx+(fz-z)*nz<0:nx,nz=-nx,-nz
            add.append([round(x,1),round(z,1),round(math.atan2(-nx,nz),3),0,0,round(w,1),round(d,1),0,1,1,0,7 if a['s']=='k' else 0,.7])
            a['s']='-'
    parts=[a for a in parts if a['s']!='-']
    for i,h in enumerate(H):
        x,z=h[0],h[1];hx=x-math.sin(h[2])*h[7]+math.cos(h[2])*h[10];hz=z+math.cos(h[2])*h[7]+math.sin(h[2])*h[10]
        if (wall and (inside(wall,hx,hz) or inside(wall,x,z))) or any(inside(a['p'],hx,hz) or inside(a['p'],x,z) or dist(a['p'],hx,hz)<min(h[5],h[6])*.42 for a in q['parts'] if a['s']!='x') or any(inside(c.get('p') or [(0,0)]*3,hx,hz) for c in s.get('court',[])):drop.add(i)
    if wall and not s.get('gate'):
        best=None
        for i in range(len(wall)):
            (ax,az),(bx,bz)=wall[i],wall[(i+1)%len(wall)];l=math.hypot(bx-ax,bz-az)
            if l<9:continue
            for t in np.linspace(.3,.7,5):
                x,z=ax+(bx-ax)*t,az+(bz-az)*t;v=road(x,z)[0]+abs(t-.5)*3
                if best is None or v<best[0]:best=(v,x,z)
        s['gate']=[best[1:]]
    e={k:v for k,v in s.items() if k not in('parts','p') and v is not None and v!=[]};e['parts']=parts
    for k in('wall','gate'):
        if e.get(k):e[k]=r1(e[k])
    e['pave']=[dict(p=r1(a['p']),k=a.get('k','c')) if isinstance(a,dict) else dict(p=r1(a),k='c') for a in s.get('pave',[])]
    e['court']=[dict(p=r1(c['p']),k=c['k']) if 'p' in c else dict(c=c['c'],w=c['w'],d=c['d'],k=c['k']) for c in s.get('court',[])]
    x,z=e['at'];e['road']=[round(v,1) for v in road(*(e['gate'][0] if e.get('gate') else (x,z)))[1:]];places.append(e)
# courts given by middle and size lie along the streets
for e in places:
    for c in e['court']:
        if 'c' in c:
            u,v=(.878,-.478),(.478,.878);x,z=c.pop('c');w,d=c.pop('w')/2,c.pop('d')/2;c['p']=r1([(x+u[0]*w*a+v[0]*d*b,z+u[1]*w*a+v[1]*d*b) for a,b in((-1,-1),(1,-1),(1,1),(-1,1))])
# farm houses round the town: the front looks at the nearest street
for x,z in OUT.GONE:
    d,i=min((math.hypot(h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10]-x,h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10]-z),i) for i,h in enumerate(H))
    if d<4:drop.add(i)
def blocked(x,z,m=0):
    return any(inside(a['p'],x,z) or dist(a['p'],x,z)<m for e in places if abs(e['at'][0]-x)+abs(e['at'][1]-z)<160 for a in e['parts'])
for x,z,w,d,t in OUT.BOX:
    near_=min(math.hypot(h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10]-x,h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10]-z) for i,h in enumerate(H) if i not in drop)
    if near_<min(w,d)*.7 or blocked(x,z):print('  farm house already there',x,z);continue
    q=corners(x,z,w,d,t);e=clear_of(q);x,z=round(x+e[0][0]-q[0][0],1),round(z+e[0][1]-q[0][1],1)
    _,rx,rz=road(x,z);l=math.hypot(rx-x,rz-z) or 1;b=None
    for k in range(4):
        a=t+k*math.pi/2;nx,nz=math.cos(a),math.sin(a);W_=(d,w)[k%2];v=(nx*(rx-x)+nz*(rz-z))/l+(.25 if W_==max(w,d) else 0)
        if b is None or v>b[0]:b=(v,nx,nz,W_,(w,d)[k%2])
    add.append([x,z,round(math.atan2(-b[1],b[2]),3),0,0,round(b[3],1),round(b[4],1),0,1,0,0,0,.72])
# the rows of the bazaar take the place of what the town's list has there
for u,v in BZ.DROP:
    x,z=BZ.xz(u,v);d,i=min((math.hypot(h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10]-x,h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10]-z),i) for i,h in enumerate(H))
    if d<4:drop.add(i)
    else:print('no house at',u,v,round(d,1))
# names of shops: to the nearest building with shops, or the nearest house becomes one
add.append([462.5,497.2,2.673,0,0,5,4.5,0,1,1,0,2,.8])     # a barber's little shop, newer than the picture
live=[i for i in range(len(H)) if i not in drop];ALL=[(i,H[i]) for i in live]+[(-1-k,a) for k,a in enumerate(add)];made={}
def mid(h):return h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10],h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10]
def shop(x,z,name,kind,far=26):
    b=None
    for i,h in ALL:
        if h[9]!=1:continue
        hx,hz=mid(h);d=max(0,math.hypot(hx-x,hz-z)-max(h[5],h[6])/2)
        if d<far and (b is None or d<b[0]):b=(d,i,h)
    if b is None:
        c=min((((mid(h)[0]-x)**2+(mid(h)[1]-z)**2)**.5,i,h) for i,h in ALL if h[9]!=1 and i>=0);i,h=c[1],c[2]
        hx,hz=mid(h);t=h[2];row=[round(hx,1),round(hz,1),t,0,0,min(h[5],11),min(h[6],9),0,1,1,0,h[11],h[12]];drop.add(i);add.append(row);b=(c[0],-len(add),row);ALL.append((b[1],row));print('   made a shop of a house',round(c[0]),'m away for',name)
    i,h=b[1],b[2];n=max(1,round(h[5]/3.6));ux,uz=math.cos(h[2]),math.sin(h[2]);hx,hz=mid(h);u=((x-hx)*ux+(z-hz)*uz)+h[5]/2;k=min(n-1,max(0,int(u/h[5]*n)));L=names.setdefault(i,[None]*n)
    for j in sorted(range(n),key=lambda j:abs(j-k)):
        if L[j] is None:L[j]=dict(n=name,k=kind);break
    else:print('no room for',name)
for a in((-99,31,'کارگەی نانی حەمزە','bread'),(288,75,'هەرزان بازاڕی باران','market'),(-251,-302,'نوسینگەی کێلەسپی بۆ پێداویستی کشتوکاڵی','farm'),(-228,-520,'نوسینگەی کێلەسپی بۆ پێداویستی کشتوکاڵی','farm'),
 (461,504,'سەرتاشخانەی کارزان','barber'),(413,518,'پێشانگای سەردار','phone'),(570,593,'هەفتە بازاڕی ئاوین','market'),(-223,-133,'هەفتە بازاڕی سیروان','market'),(-183,-144,'پێشانگای سارا','market'),(-201,-123,'نوسینگەی چوار وەرز','office'),(-192,-129,'نوسینگەی کشتوکاڵی سیروان','farm'),(-248,-123,'چایخانە','tea'),(-726,-566,'خەونە تازەکان','hotel')):shop(*moved(*a[:2]),*a[2:])
# boards on two posts beside the nearest street
boards=[]
def board(x,z,text,kind,off=2.2,kmin=1):
    d,rx,rz=road(x,z,kmin);l=math.hypot(x-rx,z-rz) or 1;i=int(np.hypot(R[:,0]-rx,R[:,1]-rz).argmin());o=hw[i]+off;nx,nz=(x-rx)/l,(z-rz)/l;boards.append([round(rx+nx*o,1),round(rz+nz*o,1),round(math.atan2(-nx,-nz),3),text,kind])
for a in((-323,197,'یاریگای شەهید والی','sport'),(-944,-791,'باخی وەرزێر','park'),(-1360,-1200,'گردی چراخ','place')):board(*moved(*a[:2]),*a[2:])
board(*moved(-236,-121),'چواڕیانی سیروان','place',1.2,2)
keep=[p for p in M['city']['paths'] if abs(p[0][0])>700 or abs(p[0][1])>1300];parks=[];paths=[]
for q in PARKS:
    e=dict(huts=q['huts']);L=q['paths'];rings=[];i=0
    while i<len(L):
        if L[i]=='ring':rings.append(L[i+1]);i+=2
        else:paths.append(r1(L[i]));i+=1
    e['rings']=rings;e['gate']=q.get('gate');e['line']=q.get('line');e['dry']=r1(q['dry']) if q.get('dry') else None;parks.append([q['name'],r1(q['p']),e])
    for i,h in enumerate(H):
        if inside(q['p'],*mid(h)):drop.add(i)
for x,z,r in ISLES:print('island',x,z,'distance to the nearest road edge',round(road(x,z)[0],1))
pitch=[p for p in M['city']['pitch'] if p[1][0][1]<700]
# buildings behind the bazaar that would stand in its rows: the 360-degree pictures show where their fronts really are
for q in places:
    if q['k']=='hall' and abs(q['at'][0]-BZ.xz(129.9,-11.3)[0])<2:
        for a in q['parts']:a['p']=[BZ.xz(u,min(v,-.7),1) for u,v in[(BZ.UX*(x+310)+BZ.UZ*(z+260),BZ.VX*(x+310)+BZ.VZ*(z+260)) for x,z in a['p']]]
    if q['k']=='hall' and q.get('wall') and abs(q['at'][0]+190)<3:   # its yard wall runs behind those shops, not in front of them
        q['wall']=[BZ.xz(u,48.6,1) if 60<u<106 and v<40 else BZ.xz(u,v,1) for u,v in[(BZ.UX*(x+310)+BZ.UZ*(z+260),BZ.VX*(x+310)+BZ.VZ*(z+260)) for x,z in q['wall']]]
    if q['k']=='hall':          # two roofs once taken for parts of a hall are rows of shops
        q['parts']=[a for a in q['parts'] if not(25<BZ.VX*(a['p'][0][0]+310)+BZ.VZ*(a['p'][0][1]+260)<50 and 55<BZ.UX*(a['p'][0][0]+310)+BZ.UZ*(a['p'][0][1]+260)<106)]
    if q['k']=='garage' and q.get('wall') and abs(q['at'][0]+238)<3:
        q['parts']=[];q['wall']=[BZ.xz(u,min(v,.1),1) for u,v in[(BZ.UX*(x+310)+BZ.UZ*(z+260),BZ.VX*(x+310)+BZ.VZ*(z+260)) for x,z in q['wall']]]
for i,h in enumerate(add):          # the shops of the side street behind «Sea» end before its own front
    if abs(h[0]+253.5)<1 and abs(h[1]+126.9)<1:h[0],h[1]=BZ.xz(144,-18.9);h[5]=13.2;names.pop(-1-i,None)
k0=len(add);add+=BZ.ROW;names.update({-1-k0-i:v for i,v in BZ.NAMES.items()});add+=BZ.HOUSE
for i,h in enumerate(H):          # whatever else would stand inside a row or under a roof of the bazaar
    if i not in drop and any(inside(q,*mid(h)) for q in BZ.CLEAR):print('  also taken away: house',i,[round(v,1) for v in mid(h)]);drop.add(i)
for r in BZ.ROW:          # nothing may stand in a street
    c,s_=math.cos(r[2]),-math.sin(r[2]);e=min(edge(r[0]+c*a*r[5]/2+s_*b*r[6]/2,r[1]-s_*a*r[5]/2+c*b*r[6]/2,near([r[:2]],40)) for a in(-1,-.5,0,.5,1) for b in(-1,0,1))
    if e<.3:print('  row of the bazaar',[round(v,1) for v in r[:2]],[q[1] for q in r[14]['u']],'reaches into a street by',round(.3-e,1))
# where people walk through the bazaar: a line on each side that keeps clear of goods, cars, posts and walls (least cost, one step per metre)
def strip(side,u0,u1,v0,v1):
    U=np.arange(u0,u1+.1,1.);V=np.arange(v0,v1+.01,.25);X=-310+BZ.UX*U[:,None]+BZ.VX*V;Z=-260+BZ.UZ*U[:,None]+BZ.VZ*V;D=np.full(X.shape,9.);C=np.ones(X.shape)
    def uv(x,z):return BZ.UX*(x+310)+BZ.UZ*(z+260),BZ.VX*(x+310)+BZ.VZ*(z+260)
    def field(p,far=2.2):          # distance to an outline, 0 inside
        q=[uv(*a) for a in p];i0=np.searchsorted(U,min(a[0] for a in q)-far);i1=np.searchsorted(U,max(a[0] for a in q)+far);j0=np.searchsorted(V,min(a[1] for a in q)-far);j1=np.searchsorted(V,max(a[1] for a in q)+far)
        if i0>=i1 or j0>=j1:return None
        u,v=np.meshgrid(U[i0:i1],V[j0:j1],indexing='ij');d=np.full(u.shape,9.);c=np.zeros(u.shape,bool)
        for k in range(len(q)):
            (a,b),(e,f)=q[k-1],q[k];l=(e-a)**2+(f-b)**2+1e-9;t=np.clip(((u-a)*(e-a)+(v-b)*(f-b))/l,0,1);d=np.minimum(d,np.hypot(a+(e-a)*t-u,b+(f-b)*t-v))
            if len(q)>2:c^=((b>v)!=(f>v))&(u<(e-a)*(v-b)/((f-b) or 1e-9)+a)
        d[c]=0;return (slice(i0,i1),slice(j0,j1)),d
    def hard(p):
        r=field(p)
        if r:D[r[0]]=np.minimum(D[r[0]],r[1])
    def soft(p,c,w):
        r=field(p)
        if r:C[r[0]]+=np.where(r[1]<w,c,0)
    def rect(x,z,yaw,w,d):c,s=math.cos(yaw),math.sin(yaw);return [(x+c*a*w/2+s*b*d/2,z-s*a*w/2+c*b*d/2) for a,b in((-1,-1),(1,-1),(1,1),(-1,1))]
    for h in [h for i,h in enumerate(H) if i not in drop]+add:
        x,z=mid(h)
        if u0-9<uv(x,z)[0]<u1+9 and v0-22<uv(x,z)[1]<v1+22:
            hard(rect(x,z,-h[2],h[5],h[6]))
            if h[9]==1:
                b=h[14] if len(h)>14 and h[14] else {};n=-math.sin(h[2]),math.cos(h[2]);g=h[6]/2;soft(rect(x+n[0]*(g+.7),z+n[1]*(g+.7),-h[2],h[5],1.4),3.5,.35)
                if b.get('k') in(2,3):soft(rect(x+n[0]*(g+b['d']-.1),z+n[1]*(g+b['d']-.1),-h[2],h[5],.1),1.6,.4)
    for e in places:
        for a in e['parts']:
            if a['s'] not in 'cf':hard(a['p'])
        w=e.get('wall') or []
        for k in range(len(w)):
            if not any(dist([w[k-1],w[k]],*g)<.6 for g in e.get('gate') or []):hard([w[k-1],w[k]])
    for x,z,a,_ in BZ.CARS:hard(rect(x,z,a,1.9,4.7))
    for q in BZ.PR:hard(rect(q[1],q[2],q[3],.5 if q[0]=='stool' else 1.5,.5 if q[0]=='stool' else .9))
    for x,z,_,_ in BZ.SP:soft(rect(x,z,0,.4,.4),2,.4)
    for i in range(0,len(U)):          # not on the road
        K=near([(X[i,0],Z[i,0]),(X[i,-1],Z[i,-1])],8)
        for j in range(len(V)):
            if edge(X[i,j],Z[i,j],K)<.15:C[i,j]+=6
    C+=np.where(D<.34,80,0)+1.6*np.clip(1.1-D,0,None);n=len(V);best=C[0].copy();back=[]
    for i in range(1,len(U)):
        O=np.stack([np.concatenate([np.full(max(0,k),1e9),best[max(0,-k):n-max(0,k)],np.full(max(0,-k),1e9)])+.35*abs(k) for k in(-2,-1,0,1,2)]);k=O.argmin(0);back.append(k-2);best=O.min(0)+C[i]
    j=int(best.argmin());L=[j]
    for k in back[::-1]:j=j-int(k[j]);L.append(j)
    L=L[::-1];bad=sum(C[i,j]>60 for i,j in enumerate(L));print('  walk',side,'cost',round(float(best.min()/len(U)),2),'metres without room',bad,[int(U[i]) for i,j in enumerate(L) if C[i,j]>60][:20]);v=[float(V[j]) for j in L];v=[sum(v[max(0,i-1):i+2])/len(v[max(0,i-1):i+2]) for i in range(len(v))];return dict(u=u0,v=[round(a,2) for a in v[::2]])
bz=dict(wl=BZ.WL,tr=BZ.TR,can=BZ.CAN,pr=BZ.PR,cars=BZ.CARS,sp=BZ.SP,zone=BZ.ZONE,clear=BZ.CLEAR,walk=dict(n=strip('N',-150,310,27,44),s=strip('S',-150,310,-8,9)))
# sheets on posts over yards, cut into pieces a few metres long; none over a street or on top of a house
import random
rnd=random.Random(7);sheets=[];skipped=0
for x,z,l,w,t,k,col in OUT.SHEET:
    nl,nw=max(1,math.ceil(l/6.6)),max(1,math.ceil(w/6.6));c,s_=math.cos(t),math.sin(t);h=2.3+rnd.random()*.35
    for i in range(nl):
        for j in range(nw):
            u,v=((i+.5)/nl-.5)*l,((j+.5)/nw-.5)*w;X,Z=x+c*u-s_*v,z+s_*u+c*v;q=corners(X,Z,l/nl-.06,w/nw-.06,t);K=near(q,8)
            if min(edge(*e,K) for e in q+[(X,Z)])<.35 or blocked(X,Z) or any(abs(h_[0]-X)+abs(h_[1]-Z)<40 and inside(corners(*mid(h_),h_[5],h_[6],h_[2]),X,Z) for h_ in [e for n,e in enumerate(H) if n not in drop]+add):skipped+=1;continue
            A=sum(q[n][0]*q[(n+1)%4][1]-q[(n+1)%4][0]*q[n][1] for n in range(4));q=q if A<0 else q[::-1]
            e=rnd.random()*.12;col_=[round(min(.6,.55*b+.85*a),2) for a,b in zip(col,(.07,.13,.34))] if col[2]>col[0]*1.3 else list(col);sheets.append([k,r1(q),round(h+e,2),round(h+e+.12+.05*w/nw,2),col_,15])
print('sheets over yards',len(sheets),'left out',skipped)
outer=dict(sheet=sheets,tun=[[list(a),list(b),*o] for a,b,*o in OUT.TUNNEL+OUT.ARCH],low=[[r1(p),a,d] for p,a,d in OUT.LOW],seed=[[r1(p),st,w,k] for p,_,_,w,st,k in OUT.SEED],blk=[[r1(p),list(d)] for p,d in OUT.BLOCKS],heap=[list(q) for q in OUT.HEAPS],kerb=[[r1(p),h,w] for p,h,w in OUT.KERB])
out=dict(places=places,drop=sorted(drop),add=add,shops={str(i):v for i,v in names.items()},parks=parks,paths=paths+keep,pitch=pitch,boards=boards,isles=ISLES,stands=[r1(a) for a in STANDS],rows=[[k,d,s,r1(a)] for k,d,s,a in ROWS],bumps=BUMPS,bazaar=bz,outer=outer)
json.dump(out,open(W+'/places.json','w'),ensure_ascii=False,separators=(',',':'));print(len(places),'places',len(drop),'houses replaced',len(add),'rows of shops',len(boards),'boards',os.path.getsize(W+'/places.json')//1024,'KB')
for i,v in names.items():print(i,[q and q['n'] for q in v])
