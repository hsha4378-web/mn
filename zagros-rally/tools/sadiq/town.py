#!/usr/bin/env python3
"""The houses of Said Sadiq and of the villages round it, by the rule of tools/khurmal/town.py (one line, one depth, door to the street). A plot is built on where the satellite picture
shows a pale roof (join.py roofs). In the bazaar the shops have storeys above them, the more the nearer to its middle (CORE in big.py); their number is a guess.

  python3 tools/sadiq/town.py <work>       after join.py put; then node tools/sadiq/levels.mjs
"""
import sys,os,json,math,pickle,collections,numpy as np
HERE=os.path.dirname(os.path.abspath(__file__));sys.path[:0]=[HERE,HERE+'/../halabja'];WK=sys.argv[1];W=HERE+'/../../app/src/main/assets/www/map/sadiq/'
import facades as FC
from centre import rnd,look,rd
from align import align,plot,Grid,PAVE
from clear import clear
import importlib.util as iu;_s=iu.spec_from_file_location("sbig",HERE+"/big.py");_b=iu.module_from_spec(_s);_s.loader.exec_module(_b);PLACES,FREE,PARKS,SHOPS,CORE=_b.PLACES,_b.FREE,_b.PARKS,_b.SHOPS,_b.CORE
from shapely.geometry import Polygon,Point,LineString,box
from shapely.strtree import STRtree
from shapely import union_all
M=json.load(open(W+'map.json'));R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);net=FC.Net(M['edges'],R);SH=(-2,-5)
inland=lambda x,z:(z<-8206 or x<-4110) and -12270<x<4080 and -16368<z<-4110
OUTL=[g for g in(Polygon(p).buffer(0) for p in json.load(open(WK+'/outl.json'))) if g.geom_type=='Polygon' and inland(g.centroid.x,g.centroid.y)]
OT=STRtree(OUTL);RF=np.load(WK+'/roofs.npy',mmap_mode='r');_u=np.linspace(.06,.94,8);_a,_b2=(v.ravel() for v in np.meshgrid(_u,_u))
def roof(p):                                                   # how much of a four-cornered plot is roof
    c=np.array(p.exterior.coords)[:4];a,b=_a[:,None],_b2[:,None];q=(c[0]*(1-a)+c[1]*a)*(1-b)+(c[3]*(1-a)+c[2]*a)*b;i=((q[:,1]+16384)/.8).astype(int).clip(0,20479);j=((q[:,0]+12288)/.8).astype(int).clip(0,20479);return float(RF[i,j].mean())
def settle():                                                  # a public place that touches a street moves aside, whole, by as little as it takes
    rb=[LineString([net.R[a],net.R[a+1]]).buffer(net.hw[a]+.7,cap_style=2) for i in range(len(M['edges'])) for a in range(net.K[i],net.K[i+1]-1)];T=STRtree(rb)
    from shapely.affinity import translate
    for q_ in PLACES:
        if not q_['parts'] and not q_.get('wall'):continue
        g=[Polygon(a['p']) for a in q_['parts']]+([Polygon(q_['wall']).exterior] if q_.get('wall') else [])
        cost=lambda dx,dz:sum(rb[j].intersection(translate(o,dx,dz)).length for o in g for j in T.query(translate(o,dx,dz)))
        if cost(0,0)==0:continue
        c=min(((cost(r*math.cos(t),r*math.sin(t))*4+r,r*math.cos(t),r*math.sin(t)) for r in np.arange(.5,11,.75) for t in np.arange(0,6.28,.4)));dx,dz=c[1:]
        mv=lambda p:type(p)([p[0]+dx,p[1]+dz,*p[2:]])
        for a in q_['parts']:a['p']=[mv(p) for p in a['p']]
        for k in('wall','gate','flag','lights'):
            if q_.get(k):q_[k]=[mv(p) for p in q_[k]]
        for k in('dome','board','lmast'):
            if q_.get(k):q_[k]=[mv(p) for p in q_[k]]
        for k in('minaret','front','at'):
            if q_.get(k):q_[k]=mv(q_[k])
        for k in('pave','court'):
            for e in q_.get(k,[]):e['p']=[mv(p) for p in e['p']]
        for a in q_['parts']+([{'p':q_['wall'],'w':1}] if q_.get('wall') else []):   # what still touches gets a little smaller
            c0=Polygon(a['p']).centroid;P0=a['p']
            for f in np.arange(1,.6,-.03):
                p=[(c0.x+(x-c0.x)*f,c0.y+(z-c0.y)*f) for x,z in P0];o=Polygon(p);o=o.exterior if a.get('w') else o
                if not any(rb[j].intersects(o) for j in T.query(o)):break
            if a.get('w'):
                q_['wall']=p
                if f<1 and q_.get('gate'):q_['gate']=[(c0.x+(x-c0.x)*f,c0.y+(z-c0.y)*f) for x,z in q_['gate']]
            else:a['p']=p
        print('  moved',q_['k'],q_['name'],round(dx,1),round(dz,1),'left',round(c[0]-math.hypot(dx,dz),1))
settle()
solid=[Polygon(a['p']).buffer(1) for q_ in PLACES for a in q_['parts']]+[Polygon(q_['wall']).buffer(.8) for q_ in PLACES if q_.get('wall')]+[Polygon(p) for p in FREE]+[Polygon(e['p']).buffer(1) for q_ in PLACES for k in('pave','court') for e in q_.get(k,[])]+[Polygon(p['p']) for p in PARKS]
ST=STRtree(solid);E=M['edges'];K=net.K
seg=[(a,LineString([net.R[a],net.R[a+1]])) for i in range(len(E)) for a in range(K[i],K[i+1]-1)];RB=[l.buffer(net.hw[a]+.55,cap_style=2) for a,l in seg];RT=STRtree(RB);CL=STRtree([l for _,l in seg])
# the water keeps its banks
V=np.fromfile(W+'rivers.bin','<f4').reshape(-1,3);o=0;WA=[]
for hw,n,*cn in M['rivers']:
    if n>1:WA.append(union_all([LineString(V[o+i:o+i+2,:2]).buffer(max(cn[1][i:i+2])+2.2) for i in range(n-1)]) if cn else LineString(V[o:o+n,:2]).buffer(hw+3.5))
    o+=n
WA+=[Polygon(g[0],g[1:]).buffer(0) for g in json.load(open(HERE+'/empty.json')) if Polygon(g[0]).distance(Point(-5820,-10960))<1]
# the bank of soil under the highway: its pale slopes look like roofs in the picture, but nothing stands there
BANK=union_all([LineString([q[:2] for q in l]).buffer(44) for l in json.load(open(HERE+'/bank.json'))['lines'][:1]]+[LineString([q[:2] for q in l if q[2]>1.5]).buffer(20) for l in json.load(open(HERE+'/bank.json'))['lines'][1:]]);WA.append(BANK)
WT=STRtree(WA);G=Grid()
free=lambda p,road=True:not G.hit(p) and not any(solid[j].intersects(p) for j in ST.query(p)) and not any(WA[j].intersects(p) for j in WT.query(p)) and not(road and any(RB[j].intersection(p).area>.4 for j in RT.query(p)))
def behind(p,n,most=44):                                       # how far it is to the next street behind a front point
    r=LineString([p,p-n*most]);b=most
    for j in RT.query(r):
        if RB[j].intersects(r):b=min(b,RB[j].distance(Point(*p)) if not RB[j].contains(Point(*p)) else b)
    return b
def pieces(i):                                                 # a street as straight pieces: no corner of the row stands more than .7 m off the line
    P=net.R[K[i]:K[i+1]]
    s=LineString(P).simplify(.8);c=np.array(s.coords);return [(c[k],c[k+1]) for k in range(len(c)-1) if math.dist(c[k],c[k+1])>7]
def shop(x,z,k):
    for q_ in SHOPS:
        if k>=q_[-1] and (math.dist((x,z),q_[1:3])<q_[3] if q_[0]=='c' else q_[1]<x<q_[3] and q_[2]<z<q_[4]):return True
    return False
LK=[(q_[4:9]+['-']*5)[:5] for q_ in rd('homes',8) if q_[4] not in'x-' and q_[7]!='-' and '2' not in q_[8]]
TRADE=['market']*4+['veg','fruit' if 0 else 'market','bread','kebab','falafel','tea','sweet','nuts','men','kids','women','shoe','home','phone','phone','pharm','elec','barber','tailor','money','gold','chick','juice','build','oil','tyre','farm','meat']
H=[]
def house(c,t,w,D,main=False,yard=True):
    b=min(D-4,11.5) if D>=11 else D-2.4;r=rnd(int(c[0]),int(c[1]),'v');f=list(LK[int(r*len(LK))]);two=rnd(int(c[0]),int(c[1]),'w')<(.35 if main else .14);f[4]=''.join(e for e in f[4] if e not in'2ut') or '-'
    H.append([round(float(c[0]),2),round(float(c[1]),2),round(t%(2*math.pi),4),round(w,2),round(D,2),round(w-.6,2),round(b,2),round(b/2+.4-D/2,2),2 if two else 1,0,0,int(rnd(int(c[0]),'g')*8),.5,None,0,0,look(f)])
UPW=[[.50,.47,.40],[.44,.42,.38],[.54,.46,.34],[.58,.56,.50],[.52,.42,.30],[.60,.52,.42]]
def shops_(c,t,w):
    d_=math.dist(c,CORE[:2])/CORE[2];f=rnd(int(c[0]),int(c[1]),'F');up=0 if d_>1.9 else int(f<.45) if d_>1 else int(f*1.99) if d_>.6 else 1+int(f*2.3) if d_>.3 else 1+int(f*3.5)   # storeys above the shops
    n=max(1,round(w/4.1));W9=UPW[int(rnd(int(c[0]),'u')*6)];U9=[[0,round(w-.1,2),.12,3.15,'wall',W9,9.4,round(3.15*q,2)] for q in range(up)];u=[[round((w-.1)/n,2),TRADE[int(rnd(int(c[0]),int(c[1]),i,'t')*len(TRADE))],0 if rnd(int(c[0]),i,'o')<.12 else 1] for i in range(n)];k=[[.62,.56,.46],[.60,.52,.40],[.66,.63,.56],[.56,.50,.42]][int(rnd(int(c[0]),'k')*4)]
    H.append([round(float(c[0]),2),round(float(c[1]),2),round(t%(2*math.pi),4),round(w,2),10.1,round(w-.1,2),10,0,1,1,0,int(rnd(int(c[0]),'g')*8),.5,None,dict(u=u,w=k,**({'up':U9} if up else {})),[None]*n])
P=[]                                                           # both sides of every straight piece, the busiest and longest first
for i,e in enumerate(E):
    for a,b in pieces(i):
        d=(b-a)/math.dist(a,b);nr=np.array([-d[1],d[0]])
        # a carriageway of a divided road has houses on its right only
        for sd in((1,) if e[5] else (1,-1)):P.append((e[2]<3,-math.dist(a,b),i,a,b,d,nr*sd,e))
P.sort(key=lambda p:p[:4][:3]);cnt=collections.Counter()
for _,_,i,a,b,d,out,e in P:
    L=math.dist(a,b);hw=e[4];sp=shop(*((a+b)/2),e[2]) or shop(*a,e[2]) and shop(*b,e[2]);n=-out;gap=PAVE if e[2]<3 else 2.4      # n: from the house to the street
    F0=a+out*(hw+gap);
    if not inland(*((a+b)/2+out*12)):continue
    # is there anything built along here at all?
    if roof(Polygon([F0,F0+d*L,F0+d*L+out*16,F0+out*16]))<.05:continue
    s=np.arange(.5,L,1.);T=np.array([behind(F0+d*t+out*.3,n) for t in s[::4]]);T=np.repeat(T,4)[:len(s)]
    full=np.median(T);D0=10.1 if sp else (full-.5 if full<19 else min(20,(full-.6)/2)) if full<43 else 17
    if D0<8:continue
    done=False
    for D in((D0,) if sp else (D0,min(D0,14),min(D0,11))):
        ok=[free(Polygon([p,p+d,p+d+out*D,p+out*D])) for p in(F0+d*(t-.5) for t in s)];k=0
        while k<len(s):
            if not ok[k]:k+=1;continue
            m=k
            while m<len(s) and ok[m]:m+=1
            l=m-k;st=k;k=m;w0=12.3 if sp else 11.6
            if l<(4 if sp else 7.6):continue
            nn=max(1,round(l/w0));w=l/nn
            for j in range(nn):
                w_=min(w,15);c=F0+d*(st+(j+.5)*w)+out*D/2;t=math.atan2(-n[0],n[1]);pl=Polygon([c+d*x*(w_/2-.05)+out*y*(D/2-.05) for x,y in((-1,-1),(1,-1),(1,1),(-1,1))])
                if roof(pl)<(.14 if sp else .2 if D0<=20 and full<43 else .26) or not free(pl):continue
                G.add(('p',len(H)),pl);cnt['shops' if sp else 'rows']+=1
                if sp:shops_(c,t,w_)
                else:house(c,t,w_,D,e[2]>2)
# roofs that no row has reached: farms and houses off the streets, each with its longer side towards the nearest one
have=STRtree([plot(h) for h in H]);HP=have.geometries;left=[]
for g in OUTL:
    if any(HP[j].intersects(g) for j in have.query(g)):
        g=g.difference(union_all([HP[j].buffer(1.5) for j in have.query(g)]));g=max(getattr(g,'geoms',[g]),key=lambda q_:q_.area)
    if g.is_empty or g.area<55 or Point(g.centroid).distance(CL.geometries[CL.nearest(g.centroid)])>160:continue
    r=g.minimum_rotated_rectangle;c=np.array(r.exterior.coords)[:4];u,v=c[1]-c[0],c[2]-c[1]
    if g.area/r.area<.45:continue
    if np.hypot(*u)<np.hypot(*v):u,v=v,u
    lu,lv=np.hypot(*u),np.hypot(*v);u=u/lu;v=v/lv;m=np.array(r.centroid.coords[0]);sl=CL.geometries[CL.nearest(Point(m))];f=np.array(sl.interpolate(sl.project(Point(m))).coords[0])-m
    if v@f<0:v=-v
    if abs(v@f)<abs(u@f)*.6 and lv>7.6:u,v,lu,lv=v,u*(1 if u@f>0 else -1),lv,lu
    n=max(1,round(lu/12.5))
    if lv<4.5 or lu<6:continue
    for j in range(n):
        w=max(8,min(lu/n,14));b=min(max(lv,7),12);D=b+5;c=m+u*((j-(n-1)/2)*lu/n)+v*2.5;t=math.atan2(-v[0],v[1]);h=[c[0],c[1],t,w-.1,D];pl=plot(h)
        if not free(pl):continue
        G.add(('p',len(H)),pl);left.append(len(H));house(c,t,w-.1,D)
print('plots',dict(cnt),'off the rows',len(left));H=[h for h in H]
late={tuple(H[i][:2]) for i in left};print('towards their street',align(H,net,solid,late));print('off the streets, in each other',clear(H,net))
H=[h for h in H if h]
# ── check of what the player asked for: every door free, every row straight
hp=[plot(h,.3) for h in H];ht=STRtree(hp);bad=collections.Counter()
for i,h in enumerate(H):
    n=np.array([-math.sin(h[2]),math.cos(h[2])]);p=np.array(h[:2])+n*(h[4]/2);r=LineString([p+n*.4,p+n*1.5])
    if any(j!=i and hp[j].intersects(r) for j in ht.query(r)):bad['door against a neighbour']+=1
    if any(j!=i and hp[j].intersection(hp[i]).area>.5 for j in ht.query(hp[i])):bad['in each other']+=1
    d=np.hypot(net.R[:,0]-p[0],net.R[:,1]-p[1]);j=int(d.argmin());bad['door within 4 m of asphalt' if d[j]-net.hw[j]<4 else 'further off']+=1
print(dict(bad),'houses',len(H))
# ── the tone of every roof, as tools/sirwan/tones.py reads it
A=np.load(WK+'/big.npy',mmap_mode='r');tn=collections.Counter()
for h in H:
    c,s=math.cos(h[2]),-math.sin(h[2]);x=h[0]+s*h[7]-SH[0]*0;z=h[1]+c*h[7];a,b=np.meshgrid(np.linspace(-.34,.34,9)*h[5],np.linspace(-.34,.34,9)*h[6]);i=((x+c*a+s*b+12288)/.4).astype(int);j=((z-s*a+c*b+16384)/.4).astype(int)
    if not(-12270<x<-4110 and -16368<z<-8206):h[11]=0 if rnd(int(x),'q')<.6 else 6;continue
    v=np.asarray(A[j.min():j.max()+1,i.min():i.max()+1])[j-j.min(),i-i.min()].reshape(-1,3).astype(float);L=v.mean(1);m=np.median(v[L>=np.percentile(L,45)],0);l=m.mean();rg=m[0]/max(m[1],1);bl=m[2]/max(m[0],1)
    h[11]=4 if bl>1.05 else 5 if bl>.97 and l<222 else 2 if l>214 else 3 if rg>1.16 else 6 if l<150 else 1 if rg>1.11 else 0;h[12]=round(min(1,max(.2,(l-70)/140)),2);tn[h[11]]+=1
print('roofs',sorted(tn.items()))
# ── parks, cars, a few stalls, names
TS=STRtree([Point(x/4-8192,z/4-12288) for x,z,_ in np.fromfile(W+'trees.bin','<i2').reshape(-1,3)]);TREE=[];CAR=[];PR=[];SP=[];held=union_all(solid[:0]+[Polygon(a['p']).buffer(1.5) for q_ in PLACES for a in q_['parts']])
for q_ in PARKS:
    g=Polygon(q_['p']).buffer(-1.5).difference(held);x0,z0,x1,z1=g.bounds;gp=q_['gap']
    for i in range(int((x1-x0)/gp)+1):
        for j in range(int((z1-z0)/gp)+1):
            x=x0+(i+.5+(rnd(i,j,'x')-.5)*.7)*gp;z=z0+(j+.5+(rnd(i,j,'z')-.5)*.7)*gp
            if g.contains(Point(x,z)) and rnd(i,j,q_['tree'])<.85 and not len(TS.query(Point(x,z),'dwithin',5)) and (np.hypot(net.R[:,0]-x,net.R[:,1]-z)-net.hw).min()>1:TREE.append([q_['tree'],round(x,1),round(z,1),round(.75+rnd(i,j,'s')*.5,2)])
KIN={}
for a in json.load(open(W+'../halabja/centre.json'))['pr']:KIN.setdefault(a[0],a)
sh=[h for h in H if h[9]]
for i,h in enumerate(sh):                                      # carts and seats before some shops, no more: the player does not want it crowded
    if rnd(i,'c')<.5 or math.dist(h[:2],(-6600,-11090))>260:continue
    k=['hcart','frust','hcart2','vegst','crates'][int(rnd(i,'k')*5)];n=np.array([-math.sin(h[2]),math.cos(h[2])]);p=np.array(h[:2])+n*(h[4]/2+1.1)
    if k in KIN:a=list(KIN[k]);a[1:4]=[round(float(p[0]),2),round(float(p[1]),2),round(math.atan2(n[0],n[1]),3)];PR.append(a)
    if rnd(i,'m')<.6:e_=p+np.array([n[1],-n[0]])*1.7;SP.append([round(float(e_[0]),2),round(float(e_[1]),2),round(math.atan2(n[0],n[1]),2),1])
pl=[]
for q_ in PLACES:
    q_=dict(q_);pts=[p for a in q_['parts'] for p in a['p']];q_.setdefault('at',[round(sum(p[i] for p in pts)/len(pts),1) for i in(0,1)] if pts else None);q_.setdefault('wh',2.2)
    for k in('pave','court'):q_.setdefault(k,[])
    d=np.hypot(net.R[:,0]-q_['at'][0],net.R[:,1]-q_['at'][1]);q_['road']=[round(float(v),1) for v in net.R[int(d.argmin())]];pl.append(q_)
    for a in q_['parts']+([dict(p=q_['wall'])] if q_.get('wall') else []):
        L=LineString([*a['p'],a['p'][0]])
        for j in RT.query(L):
            if RB[j].intersects(L):print('  on a street',q_['k'],q_['name'],[round(v) for v in RB[j].intersection(L).centroid.coords[0]],round(RB[j].intersection(L).length,1));break
from PIL import Image,ImageDraw
F=np.fromfile(WK+'/sq/out/ground.bin','u1').reshape(2048,2048);g,p=(F>>4).copy(),(F&15).copy()
def mask(L):
    im=Image.new('L',(2048,2048));d=ImageDraw.Draw(im)
    for a in L:d.polygon([((x+12288)/4,(z+16384)/4) for x,z in a],fill=1)
    return np.array(im,bool)
ub=mask(M['urban']);p[ub]=np.maximum(p[ub],np.where(g[ub]<8,13,4));pk=mask([a['p'] for a in PARKS]);g[pk]=np.maximum(g[pk],13);p[pk]=0;(g*16+p).astype('u1').tofile(W+'ground.bin')
json.dump(H,open(W+'houses.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(dict(places=pl,pr=PR,sp=SP,cars=CAR,tr=TREE,wl=[],names=[],men=[[-6600,-11080,260]]),open(W+'centre.json','w'),ensure_ascii=False,separators=(',',':'))
m=json.load(open(W+'map.json'));m['hb']=60000;json.dump(m,open(W+'map.json','w'),ensure_ascii=False,separators=(',',':'));print('trees',len(TREE),'stalls',len(PR),'men',len(SP),{k:os.path.getsize(W+k)//1024 for k in('houses.json','centre.json')},'KB')
