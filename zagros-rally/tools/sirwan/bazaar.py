# The bazaar on both sides of the main road, read off the satellite picture piece by piece: rows of shops, canopies, tents, stalls, parked cars.
# Everything is written down along the road: u runs with it to the south-east, v across it to the north-east, metres.
# What the picture cannot show (which trade is where, words on the boards, goods) is made up; shops with a known name keep their real place.
import math
UX,UZ,VX,VZ=.4695,.8829,.8829,-.4695
def xz(u,v,n=2):return [round(-310+UX*u+VX*v,n),round(-260+UZ*u+VZ*v,n)]
DIR={'S':(VX,VZ),'N':(-VX,-VZ),'E':(UX,UZ),'W':(-UX,-UZ)}          # where a front looks: S = shops south-west of the road, N = north-east of it
ROW=[];CAN=[];PR=[];CARS=[];SP=[];ZONE=[];CLEAR=[];DROP=[];HOUSE=[];NAMES={}
WHITE,GREY,BLUE,RED,GREEN,PURPLE,ORANGE,BROWN,CREAM=[.60,.60,.58],[.42,.43,.44],[.06,.18,.44],[.45,.06,.05],[.08,.26,.15],[.24,.11,.34],[.55,.24,.05],[.30,.17,.10],[.58,.52,.40]
def area(a,b,c,d):CLEAR.append([xz(a,c,1),xz(b,c,1),xz(b,d,1),xz(a,d,1)])
def row(side,a,b,f,depth,units,k=None,d=None,c=None,rt=0,rb=.75,h=None,m=0):
    """a row of shops from a to b along its street with the front at f; units: (trade, width[, open 0…1[, real name, kind]]) in the order of growing a"""
    s,cs=DIR[side];w=b-a;m_=(a+b)/2;g=f-depth/2 if side in 'SE' else f+depth/2;u,v=(m_,g) if side in 'SN' else (g,m_);x,z=xz(u,v)
    U=[list(q) for q in units][::-1 if side in 'SW' else 1]          # seen from the street a row runs from left to right
    t=math.atan2(-s,cs);B={'u':[]}
    for i,q in enumerate(U):
        e=[q[1],q[0]]
        if len(q)>2 and q[2] is not None:e.append(q[2])
        if len(q)>3:NAMES.setdefault(len(ROW),[None]*len(U))[i]=dict(n=q[3],k=q[4])
        B['u'].append(e)
    for key,val in dict(k=k,d=d,c=c,h=h).items():
        if val is not None:B[key]=val
    if m:B['m']=1
    ROW.append([x,z,round(t,4),0,0,round(w,2),round(depth,2),0,1,1,0,rt,rb,None,B])
    e=(d or 2.5)+.6
    if side=='S':area(a-.4,b+.4,f-depth-.3,f+e)
    elif side=='N':area(a-.4,b+.4,f-e,f+depth+.3)
    elif side=='E':area(f-depth-.3,f+e,a-.4,b+.4)
    else:area(f-e,f+depth+.3,a-.4,b+.4)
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
row('S',-122.6,-118.2,2.0,3.2,[('market',4.4,1)],k=3,d=1.3,c=WHITE,rt=5,rb=.9,h=2.9)
can('S',0,-131,-125,1.2,-3.2,2.5,2.9,PURPLE);put('plast',-129.4,-.8);put('potst',-126.8,-1.4);put('water',-128.6,-2.4);man(-127.8,-2.6,'S',1)
DROP+=[(-105,-9.4)]
row('S',-112,-100.4,-4.6,7.4,[('farm',4),('weld',3.8),('parts',3.8)],k=3,d=2.8,c=RED,rt=1,rb=.7)
put('barrow',-110.6,-1);put('pipes',-103.4,-.6,'S',.05);put('drums',-100.6,-1.6)
row('S',-100.2,-85,.4,3.7,[('veg',4.1,1),('chick',3.5,1),('fish',3.4,1),('veg',4.2,1)],k=3,d=3.3,c=WHITE,rt=5,rb=.85,h=2.95)
can('S',0,-81.6,-76,4.3,.6,2.35,2.8,PURPLE);put('rack',-80.4,2.0);put('mannd',-78.8,2.6,'S',.3,1,TIN[0]);put('mannd',-77.9,2.4,'S',-.2,1,TIN[4]);put('shoest',-77.4,3.7);put('rack',-80.3,3.7);man(-79,1.2,'S',1);man(-78.6,4.9,'N',8,.3)
# the yard behind the stalls: building materials
can('S',0,-89,-82.2,-15.2,-18.8,2.7,3.0,ORANGE)
for a in (('rebar',-94,-6.5,'S',1.57),('pipes',-88,-6,'S',1.5),('timber',-82.6,-7.6,'S',1.62),('cement',-90.6,-12.4),('cement',-88.6,-12.6,'S',.2),('ceram',-85.8,-17,'S',0),('barrow',-84.6,-11.6,'S',.8),('drums',-79.4,-12.4),('panes',-96.4,-13.4,'E',0),('compr',-79.8,-16,'S',.3)):put(*a)
DROP+=[(-57.5,-11)]
house(-64.6,-53.6,-23.4,-11.4,'W',0,.75)
row('S',-65,-53.2,1.5,12.4,[('phone',3.6,1),('men',4.2,1),('sweet',4,1)],k=1,d=1.7,rt=0,rb=.75)
can('S',1,-61.2,-54.4,4.6,1.7,2.65,2.95,BROWN,1|2)
DROP+=[(-36.4,-7.7)]
row('S',-45.2,-30.2,1.6,15.4,[('kebab',4.3,1),('juice',3.2,1),('barber',3.3,1),('bread',4.2,1)],k=3,d=3.3,c=WHITE,rt=0,rb=.7)
tables(-43.6,4.5,'S',2,1)
row('S',-14.4,-10.6,3.7,3,[('tea',3.8,1)],k=3,d=1.6,c=WHITE,rt=2,rb=.9,h=2.85)
row('S',-9.7,-6.1,3.5,2.8,[('market',3.6,1)],k=3,d=1.5,c=GREY,rt=5,rb=.8,h=2.85)
tables(-20.4,3.7,'S',2,3)
row('S',-4.6,4.5,.2,12,[('market',4.5,1),('meat',4.6,1)],k=3,d=4.4,c=WHITE,rt=2,rb=.9)
row('S',12.4,19.1,4.2,7.4,[('veg',3.5,1),('bread',3.2,1)],k=3,d=2.4,c=GREY,rt=5,rb=.75)
row('S',19.4,26.2,4.4,8,[('meat',3.3,1),('veg',3.5,1)],k=3,d=2.3,c=BLUE,rt=4,rb=.8)
row('S',26.5,33.1,4.2,7.6,[('chick',3.2,1),('nuts',3.4,1)],k=3,d=2.4,c=GREY,rt=5,rb=.9)
# round a small court: the passage between two rows leads into it
DROP+=[(40.7,.2)]
row('S',33.5,39.3,4.5,9.2,[('kebab',5.8,1)],k=1,d=1.7,rt=0,rb=.64)
row('S',42.2,48,4.5,9.2,[('home',5.8,1)],k=1,d=1.7,rt=0,rb=.64)
can('S',1,39.3,42.2,5.2,-5.0,3.0,3.1,GREY,0)
row('E',-13.2,-6.4,36.9,3.2,[('tailor',3.4,1),('barber',3.4,1)],k=3,d=1.1,c=GREY,rt=5,rb=.7,h=3.0)
row('W',-13.2,-6.4,44.8,3.2,[('rug',3.4,1),('bike',3.4,1)],k=3,d=1.1,c=GREY,rt=5,rb=.7,h=3.0)
can('S',0,38.6,43.2,-6.2,-12.6,2.7,2.7,WHITE);tables(39.6,-8.4,'S',2,0);tables(39.7,-11.2,'S',2,2)
DROP+=[(52.2,-3.6),(63.2,-4.2)]
row('S',48.4,58,3.4,13.4,[('market',5.2,1),('phone',4.4,1)],k=2,d=2.4,rt=0,rb=.85)
row('S',58.3,69.4,2.6,12,[('gold',3.4,1),('women',4,1),('pharm',3.7,1)],k=1,d=1.6,rt=0,rb=.77)
DROP+=[(73.2,-4.2)]
row('S',71.4,76.2,4.8,6.4,[('farm',4.8,1)],k=3,d=2.4,c=GREEN,rt=5,rb=.7,h=3.1)
row('S',76.6,86.4,5.0,7,[('oil',3.2,1),('gas',3.1,.5),('farm',3.5,1,'نوسینگەی کێلەسپی بۆ پێداویستی کشتوکاڵی','farm')],k=3,d=2.4,c=GREY,rt=5,rb=.8)
can('S',1,86.8,92.2,7.4,3.2,2.5,2.8,RED);put('doner',87.8,4.2);put('fridge2',88.9,3.8);tables(89.4,5.9,'S',1,0);man(87.4,3.4,'S',1);put('gcount',90.6,4.3);man(90.5,3.5,'S',1)
row('S',90.2,93,1.8,6.4,[('weld',2.8,.5)],k=0,rt=1,rb=.5,h=2.9)
can('S',2,93.6,101,7.0,1.2,2.3,2.3,BLUE);can('S',0,93.6,100.4,8.6,7.0,2.05,2.25,ORANGE,1|2)
for a in (('rack',94.9,2.6),('rack',97,2.5),('mannd',98.8,2.8,'S',.3,1,TIN[4]),('mannd',99.8,2.7,'S',-.2,1,TIN[2]),('shoest',95.2,5.4),('plast',98.2,5.5),('rolls',99.6,4.3,'S',.1)):put(*a)
man(96,1.7,'S',1);man(97.4,6.9,'N',8,.2);man(98.6,3.9,'N',8,-.5)
# a builder's merchant on the open ground behind
DROP+=[(105.5,-1.3)]
for a in (('rebar',100,-9,'S',.1),('pipes',99.6,-5.4,'S',.05),('timber',96,-12.4,'S',0),('cement',104.4,-9.4),('cement',106.2,-9.2,'S',.15),('cement',105.2,-11,'S',.05),('doorsl',103.6,-2.6,'S',.4),('barrow',101.6,-3,'S',1),('drums',107,-5.4),('ceram',107.3,-1.2,'S',-.3)):put(*a)
row('S',112.2,122.8,5.0,4.6,[('women',3.6,1),('toy',3.4,1),('shoe',3.6,1)],k=3,d=2.3,c=[.34,.38,.44],rt=5,rb=.7,h=3.05)
can('S',1,124,136.8,6.6,3.0,2.9,3.25,WHITE);put('freez',126,4.0);put('wash',129.2,3.9);put('fridge',131.8,3.8);put('fridge2',132.7,3.8);put('plast',135,4);man(128,4.9,'N',8,.2)
can('S',1,137.6,147.4,5.6,.2,2.75,3.05,RED,1|2);tables(138.8,2.0,'S',4,0);tables(139.6,4.3,'S',3,3)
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
row('N',-146.2,-141.2,30.4,3.8,[('market',5,1)],k=3,d=1.6,c=RED,rt=7,rb=.5,h=2.95)
row('N',-139,-134.2,30.4,4.6,[('tyre',4.8,1)],k=3,d=1.8,c=GREY,rt=6,rb=.4,h=3.0)
row('N',-133.6,-125.4,31.2,6.2,[('oil',4.1,1),('parts',4.1,1)],k=3,d=2.6,c=WHITE,rt=5,rb=.95)
can('N',0,-132,-124,42.2,47,2.7,3.0,BLUE);put('drums',-130,44.4,'N');put('tyre',-127.4,44.8,'N');put('tyre',-125.8,45.2,'N',.3)
row('N',-113,-101,31.4,10.6,[('build',4.2,1),('wood',4,1),('elec',3.8,1)],k=3,d=2.7,c=WHITE,rt=5,rb=.95)
can('N',0,-109.4,-104,46.4,51.8,2.6,2.9,PURPLE)
DROP+=[(-85.2,40.7)]
row('N',-94.6,-81,35.2,11.2,[('cool',4.8,1),('alum',4.2,1),('home',4.6,1)],k=3,d=3.2,c=WHITE,rt=5,rb=.95)
for a in (('rebar',-64.6,38.2,'N',1.5),('pipes',-63.2,35,'N',.05),('cement',-66.4,34.6,'N'),('barrow',-62.4,32.6,'N',.5)):put(*a)
DROP+=[(-52.8,36.3),(-54.3,45.6),(-38.3,39.4)]
row('N',-61,-47.8,33.4,5.8,[('falafel',3.6,1),('barber',3,1),('pen',3.2,1),('phone',3.4,1)],k=1,d=1.6,rt=0,rb=.77)
house(-66.6,-54,46.8,53.6,'W',2,.9)
can('N',0,-59,-52.2,39.8,46.4,2.8,3.1,BLUE);can('N',0,-51.8,-45.4,39.8,46.4,2.8,3.1,BLUE)
for a in (('cage',-57.4,41.4),('cage',-55,41.4),('eggs',-53.2,41.2),('sacks',-57,44.6),('osack',-50,41.4),('rolls',-47.4,41.3),('plast',-50.4,44.4),('potst',-47.2,44.8)):put(*a[:3],'N')
for a in ((-56.2,42.4),(-49,42.5)):man(*a,'N',1)
man(-56.6,40.2,'S',8,.2);man(-48.6,40.2,'S',8,-.3)
row('N',-45.4,-31,34.2,10.6,[('men',3.9,1),('kids',3.5,1),('shoe',3.5,1),('kurdi',3.5,1)],k=2,d=2.3,rt=1,rb=.8)
# the corner where fruit and vegetables are sold
can('N',2,-15.4,-9.8,29.4,33.4,2.3,2.3,RED)
for a in (('frust',-15.3,31.6),('vegst',-10.1,31.6),('melon',-14.2,28.6),('crates',-12.2,28.4),('crates',-10.6,28.5),('melon',-8.4,29.4)):put(*a,'N')
man(-12.6,32.7,'N',1);man(-13.2,29.9,'S',8,.2);man(-9.4,28.2,'S',8,-.4)
row('N',-14.4,-7.6,34,5.2,[('veg',3.5,1),('veg',3.3,1)],k=3,d=1.6,c=GREY,rt=5,rb=.7,h=3.0)
row('N',-7.2,-4.4,32.8,4.4,[('milk',2.8,1)],k=3,d=1.4,c=WHITE,rt=2,rb=.95,h=2.95)
DROP+=[(4.9,40.7)]
row('N',-1.6,9,36.2,12.2,[('meat',3.5,1),('bread',3.5,1),('market',3.6,1)],k=3,d=3.2,c=GREY,rt=1,rb=.77)
row('N',11,17.8,38.2,5.6,[('nuts',3.4,1),('tea',3.4,1)],k=3,d=2.2,c=RED,rt=7,rb=.6)
row('N',18.2,25.6,39.4,4.6,[('falafel',3.8,1),('sweet',3.6,1)],k=1,d=1.6,rt=0,rb=.78)
can('N',0,20,25.6,31.2,36.8,2.6,2.9,PURPLE);put('frust',21.6,34,'N');put('vegst',24.2,34,'N');put('crates',22.8,31.9,'N');man(22.9,35.2,'N',1);man(22,32.6,'S',8,.2)
tables(12.6,34.8,'N',2,2)
# the long hall with its deep roof over the walk
DROP+=[(36.1,39.3),(48.5,39.7),(57.3,41.1)]
row('N',29.4,43.4,37.2,10.8,[('women',3.6,1),('kurdi',3.4,1),('fabric',3.6,1),('gold',3.4,1)],k=3,d=5.4,c=CREAM,rt=0,rb=.75);row('N',43.4,54,37.2,10.8,[('men',3.6,1),('home',3.6,1),('toy',3.4,1)],k=3,d=5.4,c=CREAM,rt=0,rb=.75)
for a in (('rack',31,33.2),('rolls',37.6,33.2),('mannd',40.4,33.1),('manns',45.6,33.1),('plast',50.4,33.2)):put(*a,'N')
man(33.4,34.1,'N',1);man(41.6,34,'N',1);man(48.4,34.1,'N',1);man(38,32.1,'S',8,.1);man(51,32,'S',8,-.3);man(44.4,32.1,'S',8,.3)
row('N',54.4,61.4,37.4,8.6,[('money',3.4,1),('tailor',3.6,1)],k=2,d=2.2,rt=0,rb=.61)
can('N',1,62.4,68.6,31.6,35.4,2.6,2.9,WHITE);put('vegst',64,33.6,'N');put('crates',66,33.4,'N');put('crates',67.3,33.5,'N');man(65.2,34.9,'N',1);man(64.4,32.2,'S',8,.2)
can('N',0,70,75.4,31.8,35.6,2.35,2.6,BLUE);put('plast',71.6,33.8,'N');put('potst',74,34,'N');man(72.8,34.9,'N',1)
can('N',1,77.4,85.6,32.4,36.2,2.6,2.9,GREY);tables(78.8,34.2,'N',3,1)
row('N',92.8,103.2,30.8,4.6,[('tea',3.6,1),('market',3.4,1),('bike',3.4,1)],k=3,d=1.8,c=WHITE,rt=5,rb=.85,h=3.05)
row('N',147.4,152,33.6,6.6,[('pharm',4.6,1)],k=1,d=1.5,rt=2,rb=.95)
row('N',152.3,160.2,33.4,5.8,[('barber',3.9,1),('tailor',4,1)],k=3,d=2.2,c=[.30,.09,.05],rt=7,rb=.55)
can('N',0,178,183.6,31.6,35,2.4,2.6,GREEN);put('melon',179.6,33.4,'N');put('frust',181.9,33.4,'N');man(180.8,34.5,'N',1)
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
