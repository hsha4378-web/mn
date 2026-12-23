# The streets south of zip01 as 60 pictures of 360 degrees show them (town_02): the villas with red hats, the orange and the salmon rows, the school, the municipality's yard, the fuel station, the fenced green, the rails of the main road.
#   zip02.py <map folder>       after zip01.py. Everything happens once (map.json city.zip2); restore the map before a second run.
# Only positions, sizes, kinds and colours read off by eye are kept here; the pictures themselves are neither in the repository nor in the app. x east, z south, metres.
import sys,json,math,random,numpy as np,shapely
from shapely.ops import polygonize,unary_union
from PIL import Image,ImageDraw
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges']
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);O=np.cumsum([0]+[e[3] for e in E]);rng=random.Random(2)
if C.get('zip2'):sys.exit('zip02 is already in the map')
sf=list(C['sf'])
for i in(1018,1019,1020,1021,1033,1034,1039,1041,2116,2117,2118,2123,2124,2125,2126,2127,2132,2133,2179):   # pale gravel, not brown soil
    for k in range(O[i],O[i+1]):sf[k]=':'
for i in(1005,891,892,933,930):
    for k in range(O[i],O[i+1]):sf[k]='0' if sf[k] in'1234' else sf[k]
C['sf']=''.join(sf)
# ── houses ──
GREY=['p',[.275,.285,.305],.45];GREY2=['p',[.34,.35,.365],.35];BLK=['b'];SILV=['s',[.50,.51,.52],.25];BEI=['c',[.60,.50,.36],.35];WH=['c',[.68,.68,.66],.2];BLUE=['c',[.52,.58,.63],.25];LBL=['b',[.56,.54,.50],.3]
RED=[.30,.045,.035];DKR=[.17,.02,.02];WHI=[.60,.60,.57];BLA=[.03,.03,.032];BRN=[.16,.085,.045];GRY=[.27,.28,.29];BGR=[.33,.40,.43];ORA=[.50,.13,.03];HAT=[.32,.045,.04];CON=[.33,.34,.35];SBL=[.36,.42,.50]
def V(i,g,y=None,**k):   # a beige villa: dark red cornice, stair tower with a red hat
    return dict(w=['c',[[.62,.50,.34],[.66,.56,.41],[.60,.46,.31]][i%3],.35],s=[BEI,BEI,GREY][i%3],y=y or ['c',[[.60,.49,.35],[.58,.46,.33]][i%2],.45],yh=1.85,g=g,t=[.56,.44,.30],hc=HAT,pp=['c',[.60,.49,.35],.35],tw=1,**k)
def OR(g,**k):return dict(w=['c',[.68,.57,.36],.2],s=['c',[.68,.57,.36],.25],y=BLK,yh=1.8,g=g,t=[.60,.25,.025],pp=['c',[.60,.25,.025],.2],tw=2,**k)
def SA(g,**k):return dict(w=['c',[.68,.58,.38],.2],s=['c',[.68,.58,.38],.25],y=BLK,yh=1.8,g=g,t=[.46,.12,.075],pp=['c',[.46,.12,.075],.2],tw=2,**k)
G=lambda g,w=GREY,s=BLK,y=BLK,yh=1.7,**k:dict(w=w,s=s,y=y,yh=yh,g=g,**k)
L={1090:V(1090,[.50,.26,.22],tr=1),1091:V(1091,WHI),1092:V(1092,WHI),1093:V(1093,WHI,BLK),1094:dict(w=['c',[.52,.24,.11],.2],s=BEI,y=['c',[.62,.58,.52],.35],yh=1.5,g=WHI,t=[.52,.24,.11],p=1,tw=1,hc=HAT),1095:V(1095,DKR,['c',[.62,.58,.52],.4]),1096:V(1096,WHI),1097:V(1097,BRN,tr=1),1098:V(1098,BRN),
 1113:V(1113,WHI,GREY,tr=1),1114:V(1114,[.40,.40,.34]),1115:V(1115,WHI),1116:V(1116,WHI),1117:V(1117,WHI,['p',[.60,.59,.56],.5]),5822:V(5822,WHI),1118:V(1118,BRN),1119:V(1119,WHI),1120:V(1120,BRN,GREY,tr=1),1121:V(1121,BLA,GREY,gk=2,bo=1),
 1123:V(1123,WHI,GREY),1124:V(1124,[.33,.15,.08],GREY),1125:V(1125,[.33,.15,.08],['c',[.64,.62,.58],.4]),1126:V(1126,BLA),1127:V(1127,GRY,GREY),1128:V(1128,WHI,BLK),1129:V(1129,WHI),1130:V(1130,WHI),5785:V(5785,WHI),1132:V(1132,WHI,['c',[.64,.60,.55],.3]),1133:V(1133,BGR,bo=1,tr=1),5615:V(5615,BRN),
 1227:G(GRY,s=GREY,y=GREY,gk=1,st=1),1228:dict(w=WH,s=WH,y=WH,yh=1.6,c=[.55,.36,.06],t=[.55,.36,.06],g=WHI,gk=2,fr=[.72,.72,.70],p=0),1229:G(WHI,y=GREY,tr=1),1230:dict(w=GREY,s=SILV,y=BLK,yh=1.7,g=DKR,t=[.62,.62,.60],p=1),1231:G(WHI,p=1,yh=1.4,tr=1),1232:G([.50,.26,.05],y=GREY,p=1,tr=1),1233:G(SBL,s=GREY,y=GREY,gk=2,p=1,st=1,fr=[.40,.48,.60],tr=1),
 1236:G(BLA,GREY2,GREY,GREY,gk=2,p=1),1237:G(BLA,GREY2,GREY,GREY,gk=2,p=1),1238:G(WHI,GREY,GREY,GREY,st=1,p=0),1239:G(WHI,GREY,SILV,GREY),1250:dict(w=BLUE,s=BLUE,y=BLUE,yh=1.7,c=[.62,.66,.68],t=[.60,.64,.68],g=WHI,gk=2,p=1,tr=1),1244:G(WHI,BLUE,SILV,BLUE),1251:G(WHI,GREY2,SILV,BLK),1246:G(ORA,BLK,BLK,BLK,yh=1.2),1252:dict(w=WH,s=SILV,y=WH,yh=1.6,t=[.66,.66,.64],g=WHI,p=1,fr=[.45,.26,.08]),
 1235:G(WHI,GREY,BLK,BLK,yh=1.5,p=0,fr=[.72,.72,.70]),1279:G(SBL,GREY,GREY,BLK,yh=1.5,gk=2,p=0,fr=[.28,.09,.03]),1281:G(WHI,GREY,GREY,GREY),1282:G(GRY,GREY,GREY,GREY,tr=1),5689:G(RED,GREY,GREY,GREY),1283:G([.40,.07,.04],BLK,BLK,BLK,yh=1.6,tr=1),1284:G(WHI,BLK,BLK,BLK,tr=1),1285:G(BGR,['c',[.60,.38,.26],.4],BEI,BLK,yh=1.4),1280:G(ORA,['p',[.33,.27,.19],.7],BLK,BLK,yh=1.4),
 1080:G(BRN,GREY,GREY,BLK,yh=1.8),1083:G(BRN,BLK,BLK,BLK),5812:G([.05,.16,.34],['p',[.30,.28,.24],.8],BLK,BLK,yh=1.5),1085:dict(w=['c',[.58,.57,.52],.5],s=['c',[.58,.57,.52],.6],y=['c',[.58,.57,.52],.5],yh=1.8,g=BGR,t=[.55,.54,.50]),1086:G(BRN,BLK,BLK,BLK,yh=1.8),1079:G([.40,.09,.05],['p',[.34,.31,.26],.6],BLK,BLK,yh=1.8),5622:G([.40,.09,.05],GREY,BLK,BLK),
 1016:G(BRN,['p',[.30,.33,.38],.3],['p',[.30,.33,.38],.35],GREY),1023:G(GRY,GREY,GREY,GREY2,fr=[.70,.70,.68]),641:dict(w=GREY2,s=SILV,y=GREY,yh=1.6,g=WHI,t=[.42,.17,.09],p=1),642:G(BRN,GREY,SILV,GREY),643:G(BRN,GREY,GREY,GREY),644:G(GRY,GREY,BLK,BLK,yh=1.3),645:dict(w=['c',[.56,.27,.30],.3],s=GREY,y=['c',[.60,.38,.38],.4],yh=1.5,g=BLA,t=[.56,.27,.30],st=1,tr=1),646:G(BLA,GREY,GREY,GREY,yh=1.3,st=1),647:dict(w=['y',None,.5],s=GREY,y=LBL,yh=1.6,g=BLA,gk=2,t=[.42,.41,.38],p=1,bo=1,tr=1),
 1146:G(BRN,['p',[.20,.22,.25],.3],GREY,LBL,yh=1.5,st=1,p=0,fr=[.72,.72,.70]),1147:G(WHI,['p',[.20,.22,.25],.3],GREY,LBL,yh=1.5,p=0,fr=[.72,.72,.70]),1148:dict(w=LBL,s=GREY,y=LBL,yh=1.7,g=BLA,gk=2,t=[.55,.54,.50],st=1),
 317:G(BLA,BLK,BLK,BLK),318:G(BRN,GREY,BLK,GREY),321:G([.10,.30,.42],GREY,SILV,['s',[.42,.44,.46],.3],yh=1.9,tr=1),322:G([.42,.58,.64],GREY,GREY,GREY,yh=1.8,bo=1,tr=1),768:G(GRY,GREY,GREY,LBL,yh=1.9,tr=1),770:G([.24,.10,.04],GREY,GREY,LBL,yh=1.8,gk=2,tr=1),2547:G(BRN),5595:G(GRY),5736:dict(w=['c',[.66,.58,.55],.3],s=['c',[.66,.58,.55],.35],y=BLK,yh=1.8,g=WHI),
 682:G(WHI,BLK,BLK,BLK,yh=1.1,p=1,fr=[.72,.72,.70]),681:G(WHI,['t',[.27,.26,.25],.3],BLK,BLK,yh=1.4,p=0,fr=BLA),680:G(WHI,GREY,BLK,BLK,yh=1.4,p=1),683:G(GRY,GREY,SILV,BLK),684:G(GRY,GREY,SILV,BLK),688:G(GRY,BLK,SILV,BLK),689:G(GRY,BLK,['y',None,.3],BLK,yh=1.,u=1,p=0,tr=0),690:G(BRN),
 331:OR([.42,.10,.05],tr=1),330:OR(GRY,tr=1),332:OR(WHI),329:OR(WHI),328:OR(WHI),327:OR(WHI),2460:OR(BRN),326:OR(BLA),5609:OR(BLA,gk=2,tr=1),334:SA(SBL),335:SA(SBL,tr=1),333:SA(SBL),336:SA(GRY),337:SA(WHI),338:SA(BRN),339:SA(BRN),340:SA(WHI),341:SA(GRY),5539:G(BRN,BLK,BLK,BLK,yh=1.8)}
two=(1124,1132,1023,1016,689,5736)      # a second storey is plain to see
drop=[5637,5877]                        # a cabin and a hovel, built below as what they are
VV=[i for i in range(1098,1134) if H[i]]
for i in VV:   # the villas whose colours zip01 knew already get their towers
    k=H[i][15] if len(H[i])>15 else None
    if i not in L and k and k.get('pp'):k.update(tw=1,t=[.56,.44,.30],hc=HAT,pp=['c',[.60,.49,.35],.35])
    elif i not in L:L[i]=V(i,[WHI,BRN,BLA,BGR][i%4]);
for i,g in((1101,[.48,.17,.12]),(1104,BLA),(1107,WHI),(1109,DKR),(1105,BLA)):H[i][15]['g']=g
H[1104][15]['gk']=2;H[1108][15]['y']=H[1106][15]['y']=['c',[.60,.49,.35],.5]
SEEN=[(-422,-764),(-449,-769),(-311,-768),(-371,-779),(-325,-796),(-415,-806),(-266,-785),(-239,-640),(-245,-665),(-246,-698),(-259,-725),(-253,-757),(-368,-638),(-300,-658),(-384,-680),(-357,-681),(-315,-686),(-289,-711),(-342,-712),(-410,-735),(-299,-737),(-359,-750),(-562,-615),(-533,-616),(-621,-615),(-663,-619),(-642,-639),(-715,-640),(-691,-672),(-756,-620)]
h=H[5539];h[0]=round(h[0]+math.sin(h[2])*.7,2);h[1]=round(h[1]-math.cos(h[2])*.7,2);h[4]-=1.4;h[7]=round(h[7]+.7,2)   # off the footpath
GUESS=[]
for i,h in enumerate(H):
    if not h or i in L or i in J['drop'] or i in drop or h[3]<=0 or len(h)>15 or len(h)>14 and isinstance(h[14],dict) or len(h)>9 and h[9]==1 or min(math.hypot(h[0]-x,h[1]-z) for x,z in SEEN)>42:continue
    q=random.Random(i);GUESS.append(i);L[i]=G(q.choice([BRN,GRY,WHI,BLA,RED,BGR,DKR]),q.choice([GREY,GREY,GREY2,BLK]),q.choice([BLK,GREY,SILV]),q.choice([BLK,BLK,GREY]),round(q.uniform(1.5,1.9),2))
for i,k in L.items():
    h=H[i]
    if not h:continue
    if k['w'][0] in'pbt':k.setdefault('t',CON)
    while len(h)<15:h.append([0,0,.5,None,0][len(h)-10])
    h[14]=h[14] or 0;h[8]=2 if i in two else h[8]
    if i in two:h[14]=0
    H[i]=h[:15]+[k]
    fg=h[4]/2-h[7]-h[6]/2;need=1.4 if i in(1279,1235,1231,1230,682,681) else 3.
    if h[3]>0 and fg<need:   # a yard before every house
        m=min(need-max(fg,0),h[6]*.28);h=H[i];h[6]=round(h[6]-m,2);h[7]=round(h[7]-m/2,2)
# ── public places ──
pl=J['places'];P=lambda *a:next(q for q in pl if q['at']==list(a))
q=P(-478,-719);q['col']=dict(w=['c',[.62,.46,.32],.3],y=['c',[.62,.44,.30],.5],t=[.58,.42,.29],k=[.42,.09,.045]);
for a in q['parts']:
    if a['s']=='s':a['r']=0
q=P(-430,-652);q['col']=dict(w=['c',[.62,.46,.34],.3],y=['c',[.62,.47,.36],.35],t=[.62,.47,.36],k=[.55,.24,.09],o=1);q['wh']=2.1
for a in q['parts']:a['r']=1 if a['s'] in'cl' else a['r']
q=P(-520,-548);q['name']=''
q=P(-622,-722);q.pop('wall');q.pop('gate');q.update(k='fuel',name='بەنزینخانەی سیروان',front=[-606,-716],wh=2.2,board=[[-577.5,-769]],bc=[.02,.022,.025],col=dict(w=['c',[.68,.67,.63],.3],t=[.62,.60,.55]))
q['parts']=[dict(p=[[-631,-737],[-622,-742],[-613,-726],[-622,-721]],h=5.2,s='f',r=0),dict(p=[[-652,-705],[-640,-711],[-630,-692],[-640,-686.5]],h=4.6,s='o',r=1),dict(p=[[-650,-702.5],[-644,-705.6],[-637,-692.4],[-643,-689.4]],h=7.4,s='o',r=1)]
q['pave']=[dict(p=[[-648,-748],[-631,-757],[-603,-711],[-630,-692],[-641,-711]],k='c')]
# ── things ──
B=J['bazaar'];Z=J['zip'];S=[];T=[];WL=[];CAN=[];CL=[];r1=lambda p:[round(float(v),1) for v in p]
put=lambda k,x,z,yaw=0,*a:S.append([k,round(float(x),2),round(float(z),2),round(float(yaw),3),*a]);tree=lambda k,x,z,s:T.append([k,round(float(x),1),round(float(z),1),round(float(s),2)])
def wire(p,h=1.3,style=0,k='wire',*a):
    for u,v in zip(p,p[1:]):
        l=math.hypot(v[0]-u[0],v[1]-u[1]);n=max(1,round(l/19));q=[(u[0]+(v[0]-u[0])*t/n,u[1]+(v[1]-u[1])*t/n) for t in range(n+1)]
        for e,f in zip(q,q[1:]):put(k,(e[0]+f[0])/2,(e[1]+f[1])/2,0,r1(e),r1(f),h,style,*a)
def hut(x,z,w,l,h,a,c=[.045,.13,.34]):CAN.append([0,[r1((x+u*math.cos(a)+v*math.sin(a),z-u*math.sin(a)+v*math.cos(a))) for u,v in((-w/2,-l/2),(w/2,-l/2),(w/2,l/2),(-w/2,l/2))],h,h+.25,c,15])
HW=[0,4.3,5.2,5.6,9];hw=lambda e:(e[4] if len(e)>4 and e[4] else HW[e[2]]);LS=[shapely.LineString(R[O[i]:O[i+1],:2]) if e[3]>1 else shapely.Point(R[O[i],:2]) for i,e in enumerate(E)];LN=[a.buffer(hw(e)+.15,cap_style=2) for a,e in zip(LS,E)];TR=shapely.STRtree(LN);on=lambda g:len(TR.query(g,predicate='intersects'))>0
# the median of the main road: yellow and white kerb, rails, clipped trees
wl=[i for i in(976,989,994,998,1006,1026,1027,990) if E[i][2]==4];lane=[(i,LS[i]) for i in wl];pts=[]
A=unary_union([a for i,a in lane]);
for i,a in lane:
    for s in np.arange(0,a.length,2.):
        p=a.interpolate(s);u=a.interpolate(min(s+1,a.length));v=a.interpolate(max(s-1,0));l=math.hypot(u.x-v.x,u.y-v.y) or 1;n=(-(u.y-v.y)/l,(u.x-v.x)/l)
        for g in(-1,1):
            ray=shapely.LineString([(p.x+n[0]*g*4,p.y+n[1]*g*4),(p.x+n[0]*g*16,p.y+n[1]*g*16)]);o=[b.intersection(ray) for j,b in lane if j!=i];o=[b for b in o if b.geom_type=='Point']
            if o:
                b=min(o,key=p.distance);d=p.distance(b);pts.append(((p.x+b.x)/2,(p.y+b.y)/2,d))
pts=sorted({(round(x),round(y)):(x,y,d) for x,y,d in pts if -800<y<-598 and 9<d<14}.values(),key=lambda p:p[1]);ME=[]
for x,z,d in pts:
    if not ME or z-ME[-1][1]>3.4:ME.append((x,z,d))
print('median',len(ME),ME[:1],ME[-1:])
cross=[LN[i] for i,e in enumerate(E) if e[2]<4 and i not in wl]
run=[]
for a,b in zip(ME,ME[1:]):
    dx,dz=b[0]-a[0],b[1]-a[1];l=math.hypot(dx,dz)
    if l>12:continue
    seg=shapely.LineString([a[:2],b[:2]])
    if any(g.intersects(seg.buffer(3)) for g in cross):continue
    n=(-dz/l,dx/l);w=min(a[2],b[2])/2-3.7-.3
    if w<.5:continue
    for g in(-1,1):
        f=lambda q,o:(q[0]+n[0]*g*o,q[1]+n[1]*g*o)
        put('kb',(a[0]+b[0])/2,(a[1]+b[1])/2,0,r1(f(a,w)),r1(f(b,w)),1.1);put('rail',(a[0]+b[0])/2,(a[1]+b[1])/2,0,r1(f(a,w-.35)),r1(f(b,w-.35)),1.)
    if rng.random()<.62:tree('olive',a[0],a[1],rng.uniform(.5,.66))
    elif rng.random()<.3:tree('cyp' if rng.random()<.3 else 'shrub',a[0],a[1],rng.uniform(.45,.7))
# young trees in iron guards along the pavements beside it
for i,a in lane:
    for s in np.arange(5,a.length,11.):
        p=a.interpolate(s);u=a.interpolate(min(s+1,a.length));v=a.interpolate(max(s-1,0));l=math.hypot(u.x-v.x,u.y-v.y) or 1
        for g in(-1,1):
            x,z=p.x-(u.y-v.y)/l*g*5.2,p.y+(u.x-v.x)/l*g*5.2
            if -800<z<-600 and not any(math.hypot(x-m[0],z-m[1])<6 for m in ME) and not on(shapely.Point(x,z).buffer(.6)):put('cage',x,z);tree('shrub',x,z,rng.uniform(.2,.4))
F=list(polygonize(unary_union([a for a in LS if a.geom_type=='LineString'])));face=lambda x,z:next((f for f in F if f.contains(shapely.Point(x,z))),None)
def ring(f,d):
    g=f.buffer(-d,join_style=2);g=max(g.geoms,key=lambda a:a.area) if g.geom_type!='Polygon' else g;return [r1(p) for p in g.simplify(.5).exterior.coords]
# open plots, bare of trees
for x,z in((-544,-756),(-511,-693),(-554,-689),(-637,-644),(-683,-600),(-589,-746),(-742,-673),(-715,-628)):
    f=face(x,z)
    if f is not None:CL.append(ring(f,3.5)[:-1])
CL+=[[[-437,-625],[-382,-652],[-372,-632],[-400,-590],[-440,-610]],[[-527,-790],[-503,-803],[-486,-775],[-512,-750],[-540,-768]],[[-720,-727],[-690,-697],[-668,-693],[-662,-708],[-690,-735]]]
# the fenced green
f=face(-236,-716);print('green',f and round(f.area))
if f is not None and f.area<4000:
    g=ring(f,6);CL.append(g[:-1]);wire(g,1.3,0,'pick');c=shapely.Polygon(g).representative_point();q=max(g[:-1],key=lambda p:p[0]);put('cabin',q[0]+(c.x-q[0])*.18,q[1]+(c.y-q[1])*.18,.5,2.6,2.6,2.3,[.40,.40,.38],[.34,.35,.36])
# the hovel and the cabin on the gravel, the byre with blue sheets on the road to the orchards
put('cabin',-776,-622,.35,6.5,5,1.9,[.24,.17,.12],[.27,.20,.14]);wire([(-779,-625),(-772,-627.5),(-769.5,-620)],1.3,1);put('cabin',-743,-643.6,.45,3.6,5,2.4,[.60,.61,.61],[.62,.62,.60])
for k in range(3):hut(-737.4+k*2.1,-778.6-k*3.7,5.4,4.3,2.0,-.52,[[.045,.13,.34],[.10,.22,.42],[.05,.15,.36]][k])
WL+=[[[-733.6,-778.6],[-727.5,-789.4],1.5,'block',None],[[-733.6,-778.6],[-738.6,-775.6],1.5,'block',None]]
wire([(-700,-777),(-672,-820)],1.3)
# the municipality's yard: barrel roofs, white shed, water tower stay as the satellite shows them; plants behind the wall
W4=[[-478,-655],[-404,-697],[-381,-652],[-455,-612]]
for a,b in zip(W4,W4[1:]+W4[:1]):
    l=math.hypot(b[0]-a[0],b[1]-a[1]);n=(-(b[1]-a[1])/l,(b[0]-a[0])/l);cx=sum(p[0] for p in W4)/4;cz=sum(p[1] for p in W4)/4;g=1 if (cx-a[0])*n[0]+(cz-a[1])*n[1]>0 else -1
    for s in np.arange(3,l-2,3.6):
        if rng.random()<.6:tree('shrub' if rng.random()<.6 else 'olive',a[0]+(b[0]-a[0])*s/l+n[0]*g*1.8,a[1]+(b[1]-a[1])*s/l+n[1]*g*1.8,rng.uniform(.45,.7))
SC=P(-478,-719)['wall'];sc=shapely.Polygon(SC);parts=unary_union([shapely.Polygon(a['p']) for a in P(-478,-719)['parts']]).buffer(1.6)
for p in[sc.buffer(-3).exterior.interpolate(s) for s in np.arange(0,sc.buffer(-3).exterior.length,5.5)]:
    if not parts.contains(p) and rng.random()<.8:tree('pine' if rng.random()<.6 else 'oak' if rng.random()<.6 else 'cyp',p.x,p.y,rng.uniform(.42,.62))
# kerb blocks and wall of the fuel station, stalls and tents by the road, the shelter
wire([(-629,-755.5),(-604,-712)],1.1,.75,'kb');wire([(-600,-711.5),(-622,-698.5)],1.1,.75,'kb');WL.append([[-647,-746],[-641.5,-713],1.9,'plaster',[.64,.63,.60]])
for x,z,c in((-524,-646,[.45,.10,.10]),(-541,-690,[.36,.38,.42]),(-551,-707,[.50,.50,.50]),(-497,-676,[.10,.28,.50])):
    dx=0
    while on(shapely.Point(x,z).buffer(2.6)) and dx<14:dx+=.5;x+=.44*(-1 if x<-510 else 1);z+=.24*(1 if x<-510 else -1)
    hut(x,z,3.4,3,2.3,.5,c)

# nothing of all this stands in a street, in a house or in a wall
bx=[]
for i,h in enumerate(H):
    if h and i not in J['drop'] and i not in drop and -900<h[0]<-190 and -850<h[1]<-560:
        c,s=math.cos(h[2]),math.sin(h[2]);bx.append(shapely.Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((-h[3]/2,-h[4]/2),(h[3]/2,-h[4]/2),(h[3]/2,h[4]/2),(-h[3]/2,h[4]/2))]))
TB=shapely.STRtree(bx);inh=lambda g:len(TB.query(g,predicate='intersects'))>0
S=[q for q in S if q[0]=='kb' or not on(shapely.LineString(q[4:6]) if q[0] in('wire','rail','pick') else shapely.Point(q[1:3])) and not inh(shapely.Point(q[1:3]))];T=[q for q in T if not on(shapely.Point(q[1:3])) and not inh(shapely.Point(q[1:3]))]
CAN=[q for q in CAN if not on(shapely.Polygon(q[1])) or print('roof in the street',q[1][0])];WL=[q for q in WL if not on(shapely.LineString(q[:2])) or print('wall in the street',q[:2])]
Z['sc']+=S;Z['clear']+=CL;Z['conc']=sorted(set(Z['conc'])|{i for i,e in enumerate(E) if e[2]==2 and e[3]>1 and -590<LS[i].centroid.x<-215 and -830<LS[i].centroid.y<-600})
B['tr']+=T;B['wl']+=WL;B['can']+=CAN;J['drop']=sorted(set(J['drop'])|set(drop))
G_=Image.open(W+'green.jpg');qt=G_.quantization;d=ImageDraw.Draw(G_)
for c in CL:
    if len(c)>2:d.polygon([((x+1000)/2,(z+1300)/2) for x,z in c],fill=215)
G_.save(W+'green.jpg',qtables=qt);C['zip2']=1;wr('map.json',M);wr('houses.json',H);wr('places.json',J)
print('things',len(S),'trees',len(T),'clear',len(CL),'by the pictures',len(L)-len(GUESS),'guessed',len(GUESS),['%d-%d'%((H[i][0]+4096)//10,(H[i][1]+4096)//10) for i in GUESS])
