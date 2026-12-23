# The bazaar on both sides of the main road. Between u -150 and 190 it follows public 360-degree pictures of the road (May 2023): every shop has its real place,
# width, shutter, canopy and storeys, and boards that can be read there carry their real name. The fronts, and everything outside that stretch, come from the
# satellite picture (April 2025). Everything is written down along the road: u runs with it to the south-east, v across it to the north-east, metres.
# Not from a picture: what stands inside the shops, and the trade where a shop is shut or its board cannot be read (such shops have no board).
import math
UX,UZ,VX,VZ=.4695,.8829,.8829,-.4695
def xz(u,v,n=2):return [round(-310+UX*u+VX*v,n),round(-260+UZ*u+VZ*v,n)]
DIR={'S':(VX,VZ),'N':(-VX,-VZ),'E':(UX,UZ),'W':(-UX,-UZ)}          # where a front looks: S = shops south-west of the road, N = north-east of it
ROW=[];CAN=[];PR=[];CARS=[];SP=[];ZONE=[];CLEAR=[];DROP=[];HOUSE=[];NAMES={};WL=[];TR=[]
WHITE,GREY,BLUE,RED,GREEN,PURPLE,ORANGE,BROWN,CREAM=[.60,.60,.58],[.42,.43,.44],[.06,.18,.44],[.45,.06,.05],[.08,.26,.15],[.24,.11,.34],[.55,.24,.05],[.30,.17,.10],[.58,.52,.40]
def area(a,b,c,d):CLEAR.append([xz(a,c,1),xz(b,c,1),xz(b,d,1),xz(a,d,1)])
def row(side,a,b,f,depth,units,k=None,d=None,c=None,rt=0,rb=.75,h=None,m=0,w=None,cp=None,up=None,bb=None,np=0,auto=0):
    """a row of shops from a to b along its street with the front at f; units: (trade, width[, open 0…1[, real name, kind]][, {s: shutter, w: wall, o: width of the opening, win: [place 0…1, sill, width, height], b: 1 = a board with the plain name of the trade}]) in the order of growing a.
    cp: canopies over parts of the row (from, to, kind 3 sheets / 4 arch, depth, colour[, edge]); up: upper storeys (from, to, back, height, kind[, colour[, depth[, how far above the roof]]]);
    bb: big boards (middle, bottom, width, height, words, kind/colours[, metres before the wall]); w: colour of the whole front; np: a slab without pillars"""
    s,cs=DIR[side];wd=b-a;m_=(a+b)/2;g=f-depth/2 if side in 'SE' else f+depth/2;u,v=(m_,g) if side in 'SN' else (g,m_);x,z=xz(u,v);rev=side in 'SW'
    U=[list(q) for q in units][::-1 if rev else 1]          # seen from the street a row runs from left to right
    k0=wd/sum(q[1] for q in U);assert abs(k0-1)<.04,('widths of the shops',side,a,b,round(sum(q[1] for q in U),2))
    t=math.atan2(-s,cs);B={'u':[]}
    for i,q in enumerate(U):
        x_=q.pop() if isinstance(q[-1],dict) else {};e=[q[1],q[0]];o=q[2] if len(q)>2 else None
        if len(q)>3:NAMES.setdefault(len(ROW),[None]*len(U))[i]=dict(n=q[3],k=q[4])
        plain=x_.pop('b',auto)
        if o is not None or not plain or x_:e.append(1 if o is None else o)
        if not plain or x_:e.append(-1 if plain else 999)
        if x_:e.append(x_)
        B['u'].append(e)
    P=lambda q:round(b-q if rev else q-a,2)
    def span(q):p=sorted((P(q[0]),P(q[1])));return p+list(q[2:])
    for key,val in dict(k=k,d=d,c=c,h=h,w=w,cp=cp and [span(q) for q in cp],up=up and [span(q) for q in up],bb=bb and [[P(q[0])]+list(q[1:]) for q in bb]).items():
        if val is not None:B[key]=val
    if m:B['m']=1
    if np:B['np']=1
    ROW.append([x,z,round(t,4),0,0,round(wd,2),round(depth,2),0,1,1,0,rt,rb,None,B])
    e=max([d or (0 if cp else 2.5)]+[q[3] for q in cp or []])+.6
    if side=='S':area(a-.4,b+.4,f-depth-.3,f+e)
    elif side=='N':area(a-.4,b+.4,f-e,f+depth+.3)
    elif side=='E':area(f-depth-.3,f+e,a-.4,b+.4)
    else:area(f-e,f+depth+.3,a-.4,b+.4)
def wall(a,b,v,h,k='block',col=None,gates=()):WL.append([xz(a,v),xz(b,v),h,k,col,[[round(g[0]-a,2),round(g[1]-a,2),*g[2:]] for g in gates]])
def tree(u,v,s=.8,k='oak'):TR.append([k,*xz(u,v),s])
def house(a,b,c,d,side,rt=0,rb=.75):
    s,cs=DIR[side];x,z=xz((a+b)/2,(c+d)/2);w,e=(b-a,d-c) if side in 'SN' else (d-c,b-a);HOUSE.append([x,z,round(math.atan2(-s,cs),4),0,0,round(w,1),round(e,1),0,1,0,0,rt,rb])
def can(side,k,a,b,f,g,h0,h1,col,posts=15,cl=1):
    """a roof by itself: k 0 plastic sheet, 1 metal on posts, 2 tent; from a to b, front edge f, back edge g, heights in front and behind"""
    p=[(b,f),(a,f),(a,g),(b,g)] if side=='S' else [(a,f),(b,f),(b,g),(a,g)];CAN.append([k,[xz(*q) for q in p],h0,h1,col,posts]);area(a,b,min(f,g),max(f,g))
def yaw(side,turn=0):s,c=DIR[side];return round(math.atan2(s,c)+turn,3)
def put(k,u,v,side='S',turn=0,sc=1,col=None,seed=None):
    e=[k,*xz(u,v),yaw(side,turn),sc,col or [1,1,1],seed if seed is not None else round((u*7.31+v*3.17)%1,3)];PR.append(e)
def car(u,v,a=0,kind=0):
    """a parked car; a = degrees from the way the road runs on that side (0 = along +u, 90 = nose to the north-east)"""
    r=math.radians(a);fx,fz=UX*math.cos(r)+VX*math.sin(r),UZ*math.cos(r)+VZ*math.sin(r);CARS.append([*xz(u,v),round(math.atan2(-fx,-fz),3),kind])
def man(u,v,side,kind,turn=0):SP.append([*xz(u,v),yaw(side,turn),kind])
def zone(*p):ZONE.append([xz(*q) for q in p])
T=(1,1,1)
TIN=[[.42,.05,.04],[.05,.16,.40],[.06,.28,.12],[.55,.32,.05],[.28,.08,.26],[.45,.44,.42],[.04,.045,.05],[.30,.18,.10]]
def tables(u,v,side,n=2,col=0):
    for i in range(n):
        x=u+i*2.1;put('teatab',x,v,side)
        for j,(a,b) in enumerate(((-.62,.05),(.62,-.05),(.05,.62))):put('stool',x+a,v+(b if side=='S' else -b),side,.4*j,1,TIN[(col+i)%8])
        if (i+col)%3!=2:man(x-.62,v+(.05 if side=='S' else -.05),side,2,-1.3 if side=='S' else 1.3)

# ── south-west side, the shops look to the north-east ────────────────────────────────────────────────────────────────
STEEL_,SAND,NAVY,DARK,WORN,YELLOW,PINK,MAUVE=[.42,.44,.46],[.56,.48,.36],[.05,.11,.24],[.13,.14,.16],[.62,.60,.54],[.62,.44,.06],[.60,.30,.29],[.24,.13,.16]
CONC,PANEL,PLUM,LILAC=[.36,.34,.30],[.70,.71,.71],[.33,.26,.27],[.40,.33,.33]
sh=lambda c,**k:dict(s=c,**k)
# yards with walls and gates
wall(-128.6,-108.4,.6,1.45,'block',None,[(-125.9,-122.4,[.58,.56,.46]),(-117.2,-114,[.22,.36,.47])])
DROP+=[(-105,-9.4)]
house(-111.8,-100.6,-12,-4.8,'S',1,.75)
row('S',-108.3,-102.5,.4,4,[('market',2.9,0,sh(DARK)),('market',2.9,0,sh(NAVY))],k=3,d=1.3,c=BROWN,rt=1,rb=.6,h=2.75,w=CONC)
row('S',-101.8,-90.7,.4,4.2,[('market',2.6,0,sh(BROWN)),('parts',2.1,1),('market',3.3,0,sh(SAND)),('market',3.1,0,sh(NAVY))],k=3,d=1.8,c=WHITE,rt=1,rb=.65,h=3.0,w=CONC,
 bb=[(-97.6,2.05,3.5,1.7,'فرۆشگای ئایلا|نیسان - تۆیۆتا','parts/white',1.95)])
row('S',-90.6,-82,.4,6,[('alum',3.2,0,sh(NAVY)),('oil',5.4,1,dict(o=4.6))],k=0,rt=1,rb=.65,h=3.2,w=CONC,bb=[(-85.2,3.1,6.1,1.75,'ڕۆنگۆڕ و پەنچەرچی|وەستا سەفین','oil/yellow',.3)])
row('S',-81.9,-76,.4,6,[('gas',2.6,1,sh(SAND)),('elec',3.3,1,sh(SAND))],k=0,rt=1,rb=.6,h=3.3,w=CONC,bb=[(-79,3.35,5.4,1.8,'فرۆشگای دیاری','elec/teal',.3)])
for a in (('doorsl',-89.4,1.5,'S',.1),('panes',-88,2.6,'S',-.2),('compr',-81,2,'S',.3),('barrow',-94.8,3.4,'S',.6),('drums',-77.2,2.2)):put(*a)
# the yard behind: building materials
can('S',0,-89,-82.2,-15.2,-18.8,2.7,3.0,ORANGE)
for a in (('rebar',-94,-8.5,'S',1.57),('pipes',-88,-9,'S',1.5),('timber',-82.6,-9.6,'S',1.62),('cement',-90.6,-12.4),('cement',-88.6,-12.6,'S',.2),('ceram',-85.8,-17,'S',0),('barrow',-84.6,-12.6,'S',.8),('drums',-79.4,-12.4),('panes',-96.4,-13.4,'E',0),('compr',-79.8,-16,'S',.3)):put(*a)
DROP+=[(-57.5,-11)]
house(-64.6,-53.6,-23.4,-11.4,'W',0,.75)
row('S',-65.6,-53.2,1.5,12.4,[('market',3.4,0,sh(STEEL_)),('estate',2.1,1),('market',2.4,0,sh(STEEL_)),('tea',2.6,1),('phone',1.9,0,'Sirwan Gem Center','phone/purple',sh(STEEL_))],k=2,d=1.5,np=1,rt=0,rb=.7,h=4.2,w=CONC,up=[(-60,-53.4,5,1.1,'plain',[.44,.42,.38])])
tables(-57.6,3.9,'S',1,1)
row('S',-53,-45.3,1.6,8,[('tea',7.7,1,dict(o=1.7,w=['planks',[.36,.13,.05]]))],k=3,d=.7,c=WHITE,rt=5,rb=.8,h=2.6,bb=[(-49.2,2.5,7.6,1.75,'کافتریای سیروان|بلیارد - نێرگەلە - دۆمینە - چا - قاوە','tea/white',.75),(-46.9,.35,2.0,1.15,'کافتریای ڕێوان','tea/blue',.16)])
DROP+=[(-36.4,-7.7)]
row('S',-44.9,-38.2,1.6,15,[('tea',6.7,1,dict(w=[.10,.03,.025],o=4.6))],k=3,d=1.6,c=WHITE,rt=0,rb=.7,h=4.7,w=CONC,up=[(-44.9,-38.2,0,3.3,'glass',CONC),(-44.9,-38.2,0,3.0,'wall',CONC,None,3.8)],bb=[(-41.3,5.2,4.9,2.3,'گازینۆ و هۆڵی|بلیاردی بۆکانی','fun/club',.2)])
row('S',-38.1,-30.2,1.6,15,[('market',3.4,0,sh(SAND)),('bread',4.5,1,'فڕنی سەموونی ئۆتۆماتیکی','bread/wood')],k=3,d=3.2,c=[.26,.09,.07],rt=0,rb=.72,h=4.4,w=[.60,.60,.58])
tables(-36.6,4.6,'S',1,1)
row('S',-25.9,-15.4,1.6,7,[('market',2.9,0,sh([.12,.27,.40])),('market',2.7,0,sh([.55,.52,.49])),('market',2.5,0,sh(SAND)),('market',2.4,0,sh(DARK))],np=1,k=2,d=.7,rt=0,rb=.75,h=4.0,w=[.30,.33,.35],cp=[(-25.9,-22.9,3,1.6,WHITE),(-20,-15.2,3,1.6,WHITE)],
 up=[(-19.9,-15.4,.2,2.7,'wall',[.40,.38,.34]),(-25.9,-19.9,.2,2.7,'open',[.40,.35,.30])])
row('S',-14.3,-10,3.7,3.6,[('market',2.1,0,dict(w=[.20,.38,.42],win=[.1,.05,.85,1.8],s=[.42,.40,.36])),('market',2.2,0,dict(w=[.16,.33,.42],win=[.2,.8,.9,.9]))],k=3,d=.8,c=GREY,rt=1,rb=.6,h=2.6)
row('S',-9.8,-3.2,3.6,3.6,[('phone',3.2,1),('phone',3.4,1)],k=3,d=1.3,c=GREY,rt=5,rb=.8,h=2.8,w=[.40,.40,.38],bb=[(-5.4,2.5,3.6,1.5,'کۆمپیوتەر و مۆبایلی|ڤینا','phone/purple',1.4)])
row('S',-3.1,4.4,.2,12,[('home',2.5,1,sh(STEEL_)),('market',5.0,1,dict(o=4.4))],rt=2,rb=.95,h=4.4,w=PANEL,cp=[(-3.1,-.6,4,2.6,CREAM,CREAM),(-.6,4.4,4,2.6,CREAM,CREAM)],up=[(-3.1,4.4,0,3.9,'glass',PANEL),(-3.1,-.6,3,2.4,'plain',PANEL,4,4.4)])
row('S',12.5,23.8,4.2,7.6,[('weld',5.0,1,dict(w=NAVY,o=3.6)),('market',2.9,0,sh(STEEL_)),('home',3.4,1,dict(w=[.16,.28,.40]))],k=3,d=1.8,c=GREY,rt=5,rb=.75,h=3.0,bb=[(15.8,2.75,4.3,1.8,'تۆڕنە و لەحیمچی|سەفینی حاجی عەلی','weld/white',1.2)])
for a in (('gas',12.9,5.9),('gascg',13.4,5.0),('pipes',18.8,6.8,'S',.1)):put(*a)
row('S',23.9,33.5,4.3,7.6,[('barber',3.3,1),('veg',2.6,1),('phone',3.7,1,dict(b=1))],k=3,d=1.9,c=GREY,rt=5,rb=.9,h=3.0,w=[.17,.19,.22],bb=[(26.6,2.8,4.4,1.6,'سەرتاشخانەی شەقام|BARBER SHOP','barber/teal',1.5)])
DROP+=[(40.7,.2)]
row('S',33.6,48.2,4.5,9.2,[('home',5.8,1,dict(o=4.6)),('bread',3.4,1,'نانەواخانەی محمد','bread'),('sweet',5.4,1,dict(o=4.6))],k=3,d=2.0,c=WHITE,rt=0,rb=.64,h=4.5,w=[.56,.54,.49],
 bb=[(45.2,3.0,5.9,1.75,'ساردەمەنی و شیرینی|سیروان','sweet/pepsi',2.0),(36.7,4.75,2.1,1.15,'پارێزەر','office/sky',.2)])
put('water',37.6,5.6);put('water',46.8,6.4);put('freez',44.6,6.3);put('water',34.9,5.6)
house(33.8,37.2,-13.2,-6.4,'E',1,.7);house(44.6,48,-13.2,-6.4,'W',1,.7)
DROP+=[(52.2,-3.6),(63.2,-4.2)]
row('S',48.4,58,3.4,13.4,[('market',1.5,0,dict(w=[.42,.40,.36],win=[.1,.05,.8,1.9],s=[.5,.49,.46])),('market',4.6,1,'مارکێتی حەمە عەزە','market/red'),('fabric',3.5,1)],k=3,d=2.4,c=WHITE,rt=0,rb=.85,h=4.4,w=CONC)
for a in (('rolls',55.4,6.4,'S',.1),('rolls',57.4,6.5,'S',-.1),('rolls',59.6,5.8,'S',.1),('gascg',53.2,6.4)):put(*a)
row('S',58.3,69.4,2.9,12,[('home',3.3,1),('market',2.3,0,sh(YELLOW)),('market',3.7,0,sh(NAVY)),('gas',1.8,.5)],k=3,d=2.4,c=WHITE,rt=0,rb=.77,h=4.4,w=CONC)
DROP+=[(73.2,-4.2)]
row('S',69.8,73.2,4.4,6.2,[('market',3.4,0,dict(s=[.40,.05,.04],w=[.30,.32,.33]))],k=0,rt=1,rb=.6,h=3.2)
can('S',0,71.6,76.2,7.2,3.4,2.9,3.2,BLUE,8|4)
row('S',75.8,93,4.9,6.8,[('home',5.4,1,dict(o=4.6)),('home',4.5,1),('women',4.2,1),('market',3.1,0,sh(NAVY))],k=3,d=2.4,c=WHITE,rt=5,rb=.8,h=3.0,w=[.22,.22,.21],up=[(82.6,85.8,3,1.3,'block',None,3)])
for a in (('potst',76.8,8.1),('plast',79.4,8.2),('potst',81.4,8.1),('rack',86.2,8.1),('rack',89.2,8.1),('osack',90.6,8.4)):put(*a)
man(78,6.9,'S',1);man(88,6.9,'S',1)
can('S',0,83,88.6,9.6,7.4,1.9,2.2,NAVY)
row('S',93.6,103.2,1.8,7,[('market',4.8,0,sh(STEEL_)),('market',4.8,0,sh(STEEL_))],k=2,d=1.4,np=1,rt=0,rb=.6,h=3.7,w=CONC,up=[(93.6,103.2,.1,2.7,'block')])
can('S',0,93.6,102.2,5.4,1.9,2.5,2.9,BLUE);can('S',0,93.6,98.2,8.6,5.6,1.95,2.25,[.44,.50,.56],1|2);can('S',0,98.4,102.4,8.6,5.6,1.9,2.2,[.58,.30,.26],1|2)
for a in (('vegst',95.4,6.8),('frust',98.2,6.8),('crates',100.6,6.6),('melon',101.4,7.9)):put(*a)
man(96.8,5.7,'S',1);man(100,5.6,'S',1);man(97.4,8.4,'N',8,.2)
DROP+=[(105.5,-1.3)]
row('S',103.5,109.3,4.4,6.4,[('sweet',5.8,1,'شیرینی سروشت','sweet/red',dict(o=4.2))],rt=0,rb=.7,h=4.6,w=['block'],cp=[(103.9,109,4,2.4,GREY,YELLOW)])
put('water',107.8,7.4);put('water',106.8,7.4);put('water',104.6,7.3)
row('S',109.4,123.9,5.0,4.8,[('market',5.4,1),('bread',4.0,1,'کولێرە بە کونجی سیروان','bread/red'),('veg',5.1,1)],k=3,d=2.0,c=WHITE,rt=5,rb=.7,h=2.9,w=[.16,.17,.19])
can('S',0,110.2,115,9.6,7,2.0,2.3,[.60,.52,.28]);can('S',0,118.8,124.2,9.6,7,1.95,2.3,[.52,.20,.18]);can('S',0,117.8,124,7.4,6.6,2.35,2.45,BLUE,0)
for a in (('vegst',112.6,8.2),('crates',114.2,8.1),('frust',120.2,8.3),('vegst',122.8,8.3)):put(*a)
man(113.4,7.2,'S',1);man(121.4,7.2,'S',1);man(120.4,9.3,'N',8,.2)
row('S',124.1,137.8,4.6,5,[('veg',3.8,0,sh([.05,.12,.10])),('estate',3.3,1),('veg',2.9,1),('tea',3.7,1)],k=3,d=2.3,c=WHITE,rt=5,rb=.9,h=2.9,w=[.13,.14,.16],bb=[(136,2.35,3.6,1.15,'چایخانەی شەعب|هێلکە - پەنیر - قەیماغ','tea/black',2.35)])
can('S',0,124.4,130,7.8,6.6,2.2,2.4,BLUE,0);can('S',0,131.8,134.8,9.6,7,2.0,2.4,PINK);put('vegst',133.2,8.2);put('melon',131.4,8.2);man(133.4,7.3,'S',1);man(131.6,9.4,'N',8,.2)
tables(136,8,'S',1,0)
# the upper storey of «Sea» is in js/cross.js
row('S',138.5,149.3,.5,12,[('kebab',2.9,1),('kebab',4.0,1),('tea',3.9,1)],k=2,d=1.4,np=1,rt=0,rb=.75,h=4.0,w=PANEL,bb=[(143.7,5.95,10.4,1.75,'Sea|سەنتەری ڕەشاقە و لەشجوانی','sport/whiteb',.75)])
put('frust',140,3.6);put('vegst',142.8,3.7);man(141.4,2.7,'S',1);tables(146.4,3,'S',1,3)
area(-29,-19,2.5,8.5)          # no other trees here
# across the side street, before the garage
row('S',166.1,187.5,5.6,5.2,[('tea',3.7,1),('kebab',3.6,1),('market',3.9,1,'مارکێتی سیروان','market/white'),('estate',2.6,1),('tyre',3.7,1),('farm',3.9,1)],rt=1,rb=.7,h=4.2,w=CONC,
 cp=[(166.1,173.4,3,1.7,WHITE),(173.4,177.3,3,2.2,CREAM),(177.3,179.9,4,1.7,WHITE,YELLOW),(179.9,187.5,3,2.0,WHITE)],bb=[(183.1,2.85,2.2,1.5,'فرۆشگای کشتوکاڵی','farm/white',2.1)])
for a in (('tyre',186.8,8.3),('tyre',184.6,8.3,'S',.3),('jerry',188.8,8.1),('gas',183.6,8.0),('water',177.4,8.3)):put(*a)
for u,v,s in ((-129.6,-1,.75),(-120.2,-1.2,.7),(-112.4,2.2,.7),(-109.6,-1.4,.75),(-103.6,2.3,.95),(-105,2.1,.8),(-65.2,4.2,1.0),(-57.6,5.2,.5),(-52.2,3.2,.42),(-22.4,4.4,.75),(31.9,8,.7),(55.4,7.7,.8),(58.8,7.6,.75),(68.8,7.2,1.0),(89.8,8.5,.75),(100.8,9.4,.8),(105.2,8.4,.6),(110,7.9,.55),(128.6,8.6,.75),(141.4,5,.75),(147,4.8,.85),(150.6,3.8,.95),(168.1,8.2,.5),(171.5,8.2,.5),(182.9,9,.42),(185.1,9,.42)):tree(u,v,s)
# stalls along the long wall
can('S',0,199.8,204.8,7.0,4.4,2.35,2.6,PURPLE);can('S',0,205.2,209.8,7.0,4.4,2.35,2.6,[.40,.10,.06]);can('S',1,226,232.2,7.2,4.4,2.5,2.75,WHITE);can('S',0,234,238.8,7.0,4.4,2.35,2.6,ORANGE)
for a in (('vegst',201.2,5.6),('frust',203.6,5.6),('melon',206.6,5.7),('crates',208.7,5.4),('jerry',227.4,5.1),('oils',229.2,5.1),('tyre',231,5.6),('vegst',235.4,5.6),('osack',237.6,5.6)):put(*a)
for a in ((202.2,4.7),(207.2,4.7),(229.8,4.6),(236.2,4.7)):man(*a,'S',1)
man(203,6.9,'N',8,.2);man(236,6.9,'N',8,-.3)
row('S',260.4,264.4,3.2,2.8,[('market',4,1)],k=3,d=1.4,c=WHITE,rt=5,rb=.9,h=2.85)
can('S',0,268,272.6,6,2.6,2.3,2.6,BLUE);put('melon',269.4,4);put('vegst',271.4,3.9);man(270.4,2.9,'S',1)
can('S',1,279.4,284.4,4.6,.6,2.5,2.75,WHITE);put('tyrew',281,1.7);put('tyre',283.2,1.9);put('compr',281.6,3.2);man(282.4,2.8,'S',1)
can('S',1,295.4,302.2,4.6,.6,2.5,2.75,WHITE);put('barrow',296.6,2.2);put('sacks',298.2,1.6);put('sacks',299.4,1.7);put('jerry',300.9,1.8);man(299.8,2.8,'S',1)

# ── north-east side, the shops look to the south-west ────────────────────────────────────────────────────────────────
OXIDE=[.46,.07,.04]
row('N',-150.4,-139.2,30.8,4,[('market',2.3,0,dict(w=OXIDE,s=[.40,.41,.42])),('market',1.9,0,dict(w=OXIDE,s=[.40,.41,.42])),('market',1.9,0,sh([.36,.37,.38])),('market',3.1,0,dict(w=['stone',[.29,.28,.26]],win=[.2,.05,.7,1.6],s=[.22,.30,.36])),('market',2.0,0,sh(PINK))],k=0,rt=1,rb=.55,h=2.7,w=CONC)
put('panes',-137.6,32,'N',.4);put('doorsl',-135.4,32.4,'N',-.1);put('pipes',-134.6,30.6,'N',.05);wall(-139,-131.8,36,1.6)
row('N',-131.6,-126.1,31.2,6.2,[('market',1.6,0,sh(MAUVE)),('market',2.2,0,sh([.36,.40,.43])),('market',1.7,0,sh([.60,.57,.48]))],k=0,rt=5,rb=.9,h=2.8,w=['block'])
for i,u in enumerate((-124.6,-122.6)):put('panes',u,32.2,'N',.1*i)
put('doorsl',-125.4,33.6,'N',.9)
can('N',0,-132,-124,42.2,47,2.7,3.0,BLUE);put('drums',-130,44.4,'N');put('tyre',-127.4,44.8,'N');put('tyre',-125.8,45.2,'N',.3)
row('N',-113,-102.3,33.6,8.6,[('market',3.2,0,sh(STEEL_)),('market',3.8,0,sh(STEEL_)),('market',3.7,0,sh(STEEL_))],k=0,rt=5,rb=.95,w=['block'])
wall(-112.8,-102,31.2,1.4,'block',None,[(-104.6,-102.2,[.50,.42,.38])])
can('N',0,-109.4,-104,46.4,51.8,2.6,2.9,PURPLE)
row('N',-102.1,-96.3,34,5,[('market',2.7,0,sh(WORN)),('market',3.1,0,sh(WORN))],k=0,rt=0,rb=.6,h=3.1,w=CONC)
DROP+=[(-85.2,40.7)]
row('N',-94.3,-76.2,35,11.2,[('tyre',4.4,1,dict(o=3.9)),('market',2.6,0,sh(WORN)),('farm',2.5,.5,sh(STEEL_)),('market',2.4,0,sh(STEEL_)),('market',2.3,0,sh(STEEL_)),('market',2.0,0,sh(DARK)),('market',1.9,0,sh(STEEL_))],k=2,d=.7,np=1,rt=5,rb=.95,h=4.2,w=[.42,.42,.40])
DROP+=[(-52.8,36.3),(-54.3,45.6),(-38.3,39.4)]
row('N',-65.7,-47.6,33.4,5.8,[('market',2.6,0,sh(DARK)),('market',2.6,0,sh(STEEL_)),('cool',4.0,1),('cool',3.5,1),('market',2.7,0,sh(DARK)),('market',2.7,0,sh(DARK))],k=2,d=1,np=1,rt=0,rb=.77,h=4.2,w=CONC)
put('wash',-59.8,31.6,'N');put('fridge2',-62.4,31.9,'N')
house(-66.6,-54,46.8,53.6,'W',2,.9)
can('N',0,-59,-52.2,39.8,46.4,2.8,3.1,BLUE);can('N',0,-51.8,-45.4,39.8,46.4,2.8,3.1,BLUE)
row('N',-46.7,-31,34.2,10.6,[('market',3.1,0,sh([.20,.21,.24])),('market',2.8,0,sh(DARK)),('market',3.2,0,sh(STEEL_)),('market',3.2,0,sh(STEEL_)),('market',3.4,0,sh(DARK))],k=2,d=1.2,np=1,rt=1,rb=.8,h=4.3,w=[.30,.28,.26],cp=[(-41,-34.6,3,1.9,GREY)])
row('N',-30.8,-26,32,5,[('oil',4.8,1,dict(o=4))],k=3,d=1.6,c=WHITE,rt=1,rb=.5,h=4.2,w=[.20,.19,.18])
put('doorsl',-26.4,29.6,'N',.7)
# the corner with the red sheets
row('N',-14.4,-5.4,34,5.2,[('veg',4.6,1),('tyre',4.4,1)],k=3,d=2.2,c=RED,rt=7,rb=.6,h=2.9,w=[.40,.38,.34])
wall(-5.2,-2.6,33.6,1.7,'plaster',[.42,.39,.34])
for a in (('crates',-12.2,30.4),('crates',-10.6,30.5),('vegst',-13.8,30.6)):put(*a,'N')
DROP+=[(4.9,40.7)]
row('N',-1.9,8.5,36.2,12.2,[('meat',3.3,0,sh([.20,.24,.30])),('kebab',3.4,1,'قیمە - گۆشت|جگەر - مریشک','kebab/white'),('kebab',3.7,1)],k=3,d=3.0,c=WHITE,rt=1,rb=.77,h=4.0,w=[.42,.43,.44],up=[(-1.9,3,0,1.6,'plain',[.27,.29,.32]),(5.6,8.5,0,1.6,'block')])
row('N',8.6,10.8,36.4,5,[('market',2.2,0,sh([.17,.12,.30]))],k=0,rt=1,rb=.5,h=2.9,w=[.20,.16,.30])
put('trafo',12.5,32.4,'N')
# a house nobody lives in, among weeds
row('N',11.2,25.2,38.4,5.4,[('market',3.4,0,dict(w=[.25,.45,.45],win=[.3,.05,.9,1.9],s=[.05,.05,.05])),('market',3.4,0,dict(w=[.28,.50,.50],win=[.35,.8,.9,1.0])),('market',3.6,0,dict(w=[.44,.33,.29],win=[.25,.8,1.2,1.1])),('market',3.6,0,dict(w=[.46,.34,.30],win=[.35,.8,1.2,1.0]))],k=0,rt=6,rb=.5,h=2.9,w=[.42,.36,.32],up=[(20.6,24.6,2,1.2,'block')])
for i in range(13):tree(11.6+i*1.06,36.2+(i*7%5)*.28,.42+(i*5%4)*.08,'bush')
tree(9.4,33.2,.45)
row('N',25.4,29.5,36.4,8,[('kebab',4.1,1,'کەبابخانەی سیروان','kebab/black')],k=3,d=2.4,c=GREY,rt=1,rb=.4,h=4.8,w=[.17,.14,.12])
tables(26.6,33.2,'N',1,2)
DROP+=[(36.1,39.3),(48.5,39.7),(57.3,41.1)]
row('N',29.6,54.2,37.2,10.8,[('kebab',3.5,1,dict(w=[.15,.13,.12])),('alum',3.0,.5),('market',3.5,1),('parts',4.1,1),('falafel',3.6,1),('build',2.8,1),('market',4.1,1)],rt=0,rb=.75,h=5.1,w=PLUM,
 cp=[(29.6,36,3,3.0,GREY),(36,39.5,3,2.0,WHITE),(39.5,43.6,4,2.6,GREY,OXIDE),(43.6,47.2,4,2.6,GREY,OXIDE),(47.2,50,3,1.7,WHITE)],bb=[(41.4,3.75,4.3,1.35,'پێشانگای مەریوان|پێداویستی سەیارە','parts/white',2.45),(48.5,3.1,2.8,1.8,'فرۆشگای میران|کەرەستەی بیناسازی','build/yellowb',1.75)])
for a in (('ceram',34.4,34.2),('timber',50.8,34.4),('oils',49.4,34.9)):put(*a,'N')
row('N',57.5,82.6,37.2,10.8,[('market',3.6,0,sh([.26,.08,.05])),('market',3.7,0,sh([.26,.08,.05])),('market',2.6,1),('wood',4.0,1),('build',5.0,1,dict(o=4.2)),('tea',6.2,1,dict(o=4.6))],rt=0,rb=.75,h=5.3,w=PLUM,
 cp=[(57.5,67.6,3,3.2,[.27,.29,.32]),(67.6,76.2,3,3.0,GREY),(77.4,82.6,4,2.6,CREAM,[.62,.20,.04])],bb=[(78.6,3.7,3.2,1.5,'چایخانە|هێلکە - پەنیر - قەیماغ','tea/white',.5)])
for a in (('timber',69.4,34.6),('pipes',72.6,34.2,'N',.05),('barrow',75,34.4,'N',.4)):put(*a[:3],'N',*a[4:])
tables(78.6,34.2,'N',2,1)
row('N',82.7,99.9,37.2,10.8,[('meat',4.6,1),('meat',2.2,1),('falafel',6.3,1,dict(o=4.6)),('bread',4.1,1)],rt=5,rb=.95,h=4.3,w=[.34,.33,.31],
 cp=[(82.7,87.3,4,2.6,CREAM,[.62,.20,.04]),(89.4,95.8,4,2.3,GREY,[.60,.60,.58]),(95.8,99.9,4,2.3,GREY,[.60,.60,.58])],bb=[(85,3.95,4.0,.95,'قەسابخانە','meat/sky',.1),(92.6,3.75,4.8,1.1,'خواردەمەنی بەتام','kebab/white',.1)])
put('gcount',91,34.4,'N');put('sacks',97.4,34.6,'N')
row('N',100.1,106.1,33.4,4.6,[('market',2.9,0,sh([.30,.10,.14])),('tailor',3.1,1)],k=3,d=1.4,c=GREY,rt=1,rb=.6,h=3.0,w=[.25,.25,.24])
# باخچەی هەمووان: fence, lawn and clipped trees; a stall under a blue sheet before it
wall(106.4,131.6,32.6,1.25,'rail',[.27,.47,.55],[(118,120.6,None,1)])
can('N',0,109.8,117.6,29.4,32.2,2.3,2.7,BLUE);put('vegst',111.8,30.8,'N');put('frust',115,30.8,'N');man(113.4,31.9,'N',1);man(112.6,29.2,'S',8,.2)
for i in range(6):
    tree(108.4+i*4.3,34.4,.42)
    if i!=2:tree(109.8+i*4.1,41+(i%2)*2,.48+(i%3)*.05)
for u,v,s in ((113,37,.85),(103.2,30.6,1.0),(-151.4,30,.9),(-144.4,36.5,.6),(-104.6,36,.0),(-97,31.6,.42),(-80.2,31.6,.85),(-63.8,30.6,1.05),(-57.4,30.8,.8),(-53.2,30.6,.9),(-49.8,30.2,1.05),(-43,31.4,.45),(-31.4,30.4,.75),(-24.4,33.4,.6),(-12.6,41,.7),(35.4,32.4,.95),(51.6,32.6,.7),(55.2,33.4,.7),(75,32.8,.8),(155,31.2,.4),(157.4,31.3,.45),(146.6,32.4,.75)):
    if s:tree(u,v,s)
row('N',148.4,166.4,33.5,6.1,[('barber',3.9,1),('market',2.9,0,sh(STEEL_)),('milk',2.4,1),('market',1.8,0,sh(STEEL_)),('market',5.2,1,dict(o=3)),('market',1.8,0,sh(STEEL_))],m=1,rt=2,rb=.95,h=4.9,w=[.66,.65,.62],
 cp=[(148.4,159.4,3,1.5,GREY),(159.6,164.7,4,2.6,[.45,.20,.08],[.62,.20,.04],2.42)],bb=[(153.9,3.0,10.4,1.9,'MAHMOOD RICE|برنجی مەحموود','market/whiteb',.15),(162.8,3.0,6.6,1.9,'هەفتە بازاڕی|سیروان','market/whiteo',.15)])
row('N',166.5,186.4,33.5,5.2,[('barber',2.5,1,'سەرتاشخانەی سیا','barber/white'),('bread',2.1,1),('tea',2.6,1),('kebab',3.2,1),('market',2.9,1),('women',3.4,1),('farm',3.2,1)],rt=1,rb=.65,h=4.1,w=[.40,.39,.36],
 cp=[(176.8,186.4,3,1.8,WHITE)],bb=[(184.7,2.85,2.8,1.1,'نۆرینگەی ڤێتێرنەری','farm/green',1.95)],up=[(166.6,168.8,2,1.4,'plain',CONC)])
row('N',244,249.2,36.2,8.6,[('market',5.2,1)],k=3,d=2.4,c=WHITE,rt=5,rb=.95)
can('N',0,288,293.4,40.2,46.8,2.6,2.9,BLUE)

# ── cars that stand there in the picture ─────────────────────────────────────────────────────────────────────────────
for u in (-88.6,-85.6,-82.6):car(u,31.2,90)
for i,u in enumerate((10.4,13.9,17.2,23.4,26.6,29.8,33,36.2,40.4,44.6,48)):car(u,28.9,122,1 if i in(1,6) else 0)
for i,u in enumerate((57,63.4,68.2,76.4,82,87.4)):car(u,28.6 if u<80 else 28.4,122,1 if i==2 else 0)
for u in (111.4,116.2,123):car(u,28.9,180)
car(-22.6,39.5,90);car(-24.4,45,90);car(-2.6,28.6,118);car(2,28.8,122);car(200,30.2,180);car(203.4,32.6,100);car(219,31.8,90)
for u in (-96.4,-82.6,-107.2):car(u,6.2 if u<-90 else 6.4,0)
for i,u in enumerate((16.4,22,27.4,34.6,40.2,49.4)):car(u,8.4,0,1 if i==3 else 0)
for u in (59.8,65.4,71.6):car(u,8.7,0)
for u in (103.2,108.6,114.4,120):car(u,9.2,0)
for i,u in enumerate((211,214.2,217.4,220.6,223.8)):car(u,6.9,-58)
for i in range(6):car(191.4-.18*i,-28.6+i*2.7,-90 if i%3 else 90)
car(163.6,-23.5,90);car(163.6,-12,90)
car(-150.6,6.2,0);car(-151.4,1.6,-60)

# ── where the kerb is gone: shops, stalls and cars reach right up to the road ────────────────────────────────────────
zone((-124,-1),(-115.6,-1),(-115.6,6),(-124,6));zone((-113.5,-12),(-76.2,-12),(-75.8,7),(-113.5,6))
zone((-66,-11),(-3.4,-14),(4.2,-14),(4.2,8.6),(-66,7));zone((11.6,-5),(74,-10),(74,10),(11.6,9));zone((74,-3),(152.6,-3),(152.6,10),(74,10))
zone((195.5,3),(244.6,3),(244.6,9),(195.5,9));zone((258.6,-1),(304,-1),(304,9),(258.6,9))
zone((-147.4,22),(-121.4,22),(-121.4,38),(-147.4,38));zone((-114.6,22),(-77.6,22),(-77.6,40),(-114.6,40));zone((-68.4,23),(-29.4,23),(-29.4,40),(-68.4,40))
zone((-18.8,24),(107,26),(107,44),(-18.8,42));zone((150,26),(186,27),(186,40),(150,40));zone((194.4,27),(226.6,27),(226.6,36),(194.4,36));zone((242,27),(251,27),(251,40),(242,40))
