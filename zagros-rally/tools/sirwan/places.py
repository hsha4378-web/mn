"""Puts the hand-traced public places of Sirwan (places1.py, places2.py) and every name OpenStreetMap knows into one file for the game.
python3 tools/sirwan/places.py <www/map/sirwan>      after city.py, roofs.py and tones.py
Output places.json: places, the houses they replace (drop), buildings with shops to add (add), names of shops (shops: house number -> one entry per shop),
parks and paths, name boards that stand alone, planted islands, steps."""
import sys,json,math,os
import numpy as np
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from places2 import P,PARKS,ISLES,STANDS,ROWS,BUMPS
W=sys.argv[1];M=json.load(open(W+'/map.json'));H=json.load(open(W+'/houses.json'))
R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4);hw=np.zeros(len(R));kd=np.zeros(len(R),int);o=0
for a,b,k,n,w,one in M['edges']:hw[o:o+n]=w;kd[o:o+n]=k;o+=n
def road(x,z,kmin=1):
    d=np.hypot(R[:,0]-x,R[:,1]-z)-hw;d=np.where(kd>=kmin,d,1e9);i=int(d.argmin());return float(d[i]),float(R[i,0]),float(R[i,1])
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
places=[];add=[];drop=set();names={}
for n,q in enumerate(P):
    s=dict(q);wall=s.get('wall');parts=[dict(p=r1(a['p']),h=a['h'],s=a['s'],r=a['r']) for a in s['parts'] if a['s']!='x']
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
# names of shops: to the nearest building with shops, or the nearest house becomes one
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
for a in((-99,31,'کارگەی نانی حەمزە','bread'),(288,75,'هەرزان بازاڕی باران','market'),(-266,-180,'نوسینگەی کێلەسپی بۆ پێداویستی کشتوکاڵی','farm'),(-251,-302,'نوسینگەی کێلەسپی بۆ پێداویستی کشتوکاڵی','farm'),(-228,-520,'نوسینگەی کێلەسپی بۆ پێداویستی کشتوکاڵی','farm'),
 (461,504,'سەرتاشخانەی کارزان','barber'),(413,518,'پێشانگای سەردار','phone'),(570,593,'هەفتە بازاڕی ئاوین','market'),(-223,-133,'هەفتە بازاڕی سیروان','market'),(-183,-144,'پێشانگای سارا','market'),(-201,-123,'نوسینگەی چوار وەرز','office'),(-248,-123,'چایخانە','tea'),(-726,-566,'خەونە تازەکان','hotel')):shop(*a)
# boards on two posts beside the nearest street
boards=[]
def board(x,z,text,kind,off=2.2,kmin=1):
    d,rx,rz=road(x,z,kmin);l=math.hypot(x-rx,z-rz) or 1;i=int(np.hypot(R[:,0]-rx,R[:,1]-rz).argmin());o=hw[i]+off;nx,nz=(x-rx)/l,(z-rz)/l;boards.append([round(rx+nx*o,1),round(rz+nz*o,1),round(math.atan2(-nx,-nz),3),text,kind])
for a in((-323,197,'یاریگای شەهید والی','sport'),(-944,-791,'باخی وەرزێر','park'),(-1360,-1200,'گردی چراخ','place'),(31,717,'مەشتەلی سیروان','park')):board(*a)
board(-236,-121,'چواڕیانی سیروان','place',1.2,2)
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
out=dict(places=places,drop=sorted(drop),add=add,shops={str(i):v for i,v in names.items()},parks=parks,paths=paths+keep,pitch=pitch,boards=boards,isles=ISLES,stands=[r1(a) for a in STANDS],rows=[[k,d,s,r1(a)] for k,d,s,a in ROWS],bumps=BUMPS)
json.dump(out,open(W+'/places.json','w'),ensure_ascii=False,separators=(',',':'));print(len(places),'places',len(drop),'houses replaced',len(add),'rows of shops',len(boards),'boards',os.path.getsize(W+'/places.json')//1024,'KB')
for i,v in names.items():print(i,[q and q['n'] for q in v])
