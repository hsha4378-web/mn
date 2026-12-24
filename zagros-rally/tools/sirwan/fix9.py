# Where the main road leaves the town for Basharat, once more from the 360-degree pictures 0384, 0443, 0444, 0380, 0334 and the picture from above.
#   fix9.py <map folder>       after fix8.py. Happens once (map.json city.fix9); restore the map before a second run.
import sys,json,math,random,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix9'):sys.exit('fix9 is already in the map')
P=[R[O[i]:O[i+1]].copy() for i in range(len(E))];S=[C['sf'][O[i]:O[i+1]] for i in range(len(E))]
near=[i for i,p in enumerate(P) if (abs(p[:,0]-60)<140).any() and (abs(p[:,1]+310)<130).any()];A=np.vstack([P[i][:,:3] for i in near])
def y(x,z):d=np.hypot(A[:,0]-x,A[:,1]-z);j=np.argsort(d)[:4];w=1/(d[j]+.5)**2;return float((A[j,2]*w).sum()/w.sum())
mv=lambda n,x,z:N.__setitem__(n,[x,z,round(y(x,z),2)])
def line(i,mid,hw=None,st=4.5):      # edge i anew: from its first node over mid to its last
    a,b=N[E[i][0]],N[E[i][1]];q=np.array([a[:2],*mid,b[:2]],float)
    for _ in range(3):      # rounded, the ends stay
        if len(q)>2:q=np.vstack([q[:1],*[[.75*q[k]+.25*q[k+1],.25*q[k]+.75*q[k+1]] for k in range(len(q)-1)],q[-1:]])
    s=np.r_[0,np.cumsum(np.hypot(*np.diff(q,axis=0).T))];g=np.linspace(0,s[-1],max(3,round(s[-1]/st)+1));p=np.c_[np.interp(g,s,q[:,0]),np.interp(g,s,q[:,1])];h=np.array([y(*v) for v in p]);h[0],h[-1]=a[2],b[2]
    P[i]=np.c_[p,h,np.zeros(len(p))].astype('f4');S[i]=S[i][0]*len(p)
    if hw:E[i][4]=hw
# the two carriageways run together into one road that goes straight on, only a little narrower
mv(1286,31.5,-277.8);mv(1280,28.6,-283.6);mv(1291,38,-286);mv(1303,45.5,-289.4);mv(1314,55.5,-293.6);mv(1334,83,-305.6);mv(1346,92,-309.8);mv(1389,138.5,-332.4);mv(1393,142,-335)
line(708,[*[P[708][k,:2] for k in range(1,5)],(12,-268),(22,-273)]);line(2137,[(19.5,-279.4),(10,-274.7),(1,-271.2),*[P[2137][k,:2] for k in range(3,13)]]);line(713,[(35.6,-280.6)]);line(712,[],2.9)
E[710][0]=1291;line(710,[(37.5,-277),(39,-266),*[P[710][k,:2] for k in range(5,9)]])
line(714,[],4.6);line(715,[],4.6);line(676,[(65,-297.9),(74,-302)],4.6);line(665,[],4.6);line(675,[(87,-300)])
line(667,[(130,-328.4),(120,-323.6),(110,-319),(100,-314)],4.3);line(674,[],4.2);line(673,[P[673][1,:2]]);line(668,[P[668][k,:2] for k in range(2,8)]);line(666,[P[666][1,:2]])
line(678,[(41.5,-293.5),*[P[678][k,:2] for k in range(2,14)]]);line(677,[(52.5,-301),(49.6,-314),(46.3,-328),(44,-341),*[P[677][k,:2] for k in range(10,26,2)]],2.3)
# lanes that ran through houses and yards
dead={711,2136,2842,2937,2938,2939,3015,3018,3019,3309,3493};to={};k=0
for i in range(len(E)):
    if i not in dead:to[i]=k;k+=1
C['cross']=[[to[c[0]],*c[1:]] for c in C['cross'] if c[0] in to];J['zip']['conc']=[to[i] for i in J['zip']['conc'] if i in to]
L=[shapely.LineString(P[i][:,:2]).buffer(E[i][4]) for i in range(len(E)) if i not in dead and i in near]
E[:]=[e for i,e in enumerate(E) if i not in dead];P=[p for i,p in enumerate(P) if i not in dead];S=[s for i,s in enumerate(S) if i not in dead]
for e,p in zip(E,P):e[3]=len(p)
# ── fences, walls ── [from, to, height, kind, colour, gates]
J['zip']['sc']=[q for q in J['zip']['sc'] if not(q[0]=='mesh' and 45<q[1]<62 and -340<q[2]<-290)]
wl=J['bazaar']['wl'];YEL=[.62,.56,.36];RED=[.36,.05,.04];BRN=[.16,.09,.05]
def wall(p,h,g={},kind='block',col=None):
    for i,(a,b) in enumerate(zip(p,p[1:])):wl.append([list(a),list(b),h,kind,col,g.get(i,[])])
wall([(13.6,-319.4),(33,-304.4),(45.6,-310.6),(37.2,-340.6),(29.5,-341.5)],1.35,{0:[[12.2,16.2,YEL],[17.2,19.8,RED]]})      # the house between the two lanes
wall([(56.6,-314.6),(52.6,-331),(48.6,-347),(47.4,-353)],1.05)      # rubble wall along the lane
wall([(72.6,-318.6),(86,-326.4),(99.6,-333.8),(126,-345.6)],1.45,{0:[[.5,3.9,BRN]],2:[[17,18.4,RED]]})      # and the wall along the road, with the gate beside the barn
wall([(16.4,-282.6),(3,-275.4)],1.9,{0:[[3,6,RED]]})
# ── houses ──
G=lambda **k:dict({'w':['p',[.275,.285,.305],.45],'s':['b'],'y':['b'],'yh':1.5,'g':[.16,.085,.045],'t':[.33,.34,.35],'tr':1},**k)
drop=J['drop'];kill=[5545,465,466,461];cen=lambda i:H[i] and 98<H[i][0]<152 and -424<H[i][1]<-366
new={468:[21.2,-329.6,-.52,0,0,21,12,0,1,0,0,0,.81,0,3.8,G(gs=1)],239:[62,-347,-.36,0,0,13.2,10.5,0,1,0,0,0,.74,None,0,G(w=['c',[.6,.52,.4],.35])],
 2561:[112.6,-356.4,-.42,0,0,6.6,5,0,1,0,0,0,.77,None,0,G()],462:[7,-292.6,-.52,0,0,11,8.6,0,1,0,0,0,.68,None,0,G()],
 256:[109.4,-380.3,-.2,13.8,36,12.8,20,-7.9,1,0,0,0,.81,None,0,G(yh=1.7,g=RED)],255:[125.3,-381.4,-.2,13.8,43.5,12.4,16.5,-13.4,1,0,0,0,.7,None,0,G(w=['c',[.6,.52,.4],.35],yh=1.6)],245:[140.4,-385.8,-.2,13.8,52,12.4,25,-13.2,1,0,0,0,.76,None,0,G(yh=1.8,g=YEL)]}
kill+=[i for i in range(len(H)) if i not in drop and i not in new and cen(i)]
for i in kill:
    if i not in drop:drop.append(i)
for i,h in new.items():H[i]=h
# the row at the corner: bare render, iron doors; on the other side the shops go round the corner into the lane
H[5559]=[23.2,-289.4,-.52,0,0,14.4,6.4,0,1,1,0,0,.72,None,{'u':[[4.6,'home',0,999],[5,'weld',0,999],[4.8,'home',0,999]],'k':0,'w':[.44,.38,.29],'h':3.7,'c':[.44,.38,.29],'d':1.6,'m':1}]
h=H[2464];c,s=math.cos(h[2]),-math.sin(h[2]);cut=4.4;h[0]=round(h[0]+c*cut/2,2);h[1]=round(h[1]-s*cut/2,2);h[5]-=cut;h[3]-=cut;ORA=[.36,.15,.055];h[14]['c']=ORA;H[448][14]['c']=ORA
e=[h[0]+s*h[7]-c*(h[5]/2+cut/2),h[1]+c*h[7]+s*(h[5]/2+cut/2)];J['add'].append([round(e[0],2),round(e[1],2),round(h[2]+math.pi/2-2*math.pi,4),0,0,h[6],cut,0,1,1,0,0,.6,None,{'u':[[1,'build',1,-1],[1,'weld',1,-1]],'k':3,'w':[.62,.62,.6],'h':4.3,'c':ORA,'d':1.6}])
# ── the green place: open towards both streets, a wall only round the building ──
q=J['places'][25];assert q['at']==[74,-247];q.update(wall=[[53,-248.6],[85.4,-265],[95,-245],[63.5,-229.8]],wh=1.35)
# ── the barn at the corner of the lane ──
J['own'].append(['hut',65.2,-315.2,.524,13.8,4.6,2.7,-1])
# ── green ──
rnd=random.Random(9);tr=J['bazaar']['tr'];TT=[shapely.box(*(lambda b:(b[0]-1.5,b[1]-1.5,b[2]+1.5,b[3]+1.5))(shapely.LineString(p).bounds)) for p in [[(9,-343),(34,-318)],[(53,-355),(71,-339)]]]
free=lambda x,z,m=1.6:not any(l.buffer(m).contains(shapely.Point(x,z)) for l in L)
T=np.array(C['trees'],float).reshape(-1,3);keep=[t for t in T if free(t[0],t[1],.8) and not(98<t[0]<152 and -412<t[1]<-356) and not(any(b.contains(shapely.Point(t[0],t[1])) for b in TT))];gone=len(T)-len(keep);C['trees']=[int(v) for t in keep for v in t]
J['bazaar']['tr']=tr=[t for t in tr if free(t[1],t[2],.8)]
def grove(p,n,ks,a=.6,b=1.05):
    g=shapely.Polygon(p);x0,z0,x1,z1=g.bounds;L_=[]
    for _ in range(n*40):
        x,z=rnd.uniform(x0,x1),rnd.uniform(z0,z1)
        if len(L_)<n and g.contains(shapely.Point(x,z)) and free(x,z) and all(math.hypot(x-u,z-v)>3.2 for u,v in L_):L_.append((x,z));tr.append([rnd.choice(ks),round(x,2),round(z,2),round(rnd.uniform(a,b),2)])
grove([(-24,-368),(14,-398),(36,-362),(33,-345),(9,-334),(0,-332)],34,['olive','fruit','oak','shrub'])      # the thicket behind the house
grove([(53,-334),(57,-319),(67,-324),(66,-339),(55,-339)],12,['fruit','shrub','olive','bush'],.6,.95)      # before the house behind the barn
grove([(75,-338),(77,-324),(97,-336),(90,-346)],7,['fruit','olive'],.6,.9)
tr+=[['cyp',55.6,-327.5,1.15],['pine',57.8,-324,1.1],['fruit',24.7,-285.7,.6],['fruit',29.3,-288.2,.6]]
for x,z in((47,-280.4),(54,-283.5),(61,-286.6),(68,-289.8),(75,-292.6)):J['zip']['sc'].append(['cage',x,z,0.0]);tr.append(['fruit',x,z,.42])
R=np.vstack(P);C['sf']=''.join(S);assert len(C['sf'])==len(R)==sum(e[3] for e in E);C['fix9']=1
print('houses away',len(kill),kill,'trees away',gone,'edges',len(E));wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);wr('houses.json',H);R.astype('<f4').tofile(W+'roads.bin')
