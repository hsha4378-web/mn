# What the person who lives in Sirwan told about it, place by place: names, the row of thirty shops, houses, barns, coops, gardens, the stream, streets.
#   fix4.py <map folder>       after yards3.py. Happens once (map.json city.fix4); restore the map before a second run.
# x east, z south, metres. The things that no other list knows go to places.json own (js/spots.js).
import sys,json,math,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');HO=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges'];N=M['nodes'];O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix4'):sys.exit('fix4 is already in the map')
P=[R[O[i]:O[i+1]].copy() for i in range(len(E))];S=[C['sf'][O[i]:O[i+1]] for i in range(len(E))];Q=np.fromfile(W+'h.bin','<i2').reshape(M['H'],M['W']).cumsum(1,dtype='<i2').astype(float)
def base(x,z):
    fx=min(max((x-M['x0'])/M['C']-.5,1),M['W']-2.01);fz=min(max((z-M['z0'])/M['C']-.5,1),M['H']-2.01);i=round(fx);j=round(fz);t=fx-i;u=fz-j;a=np.array([.5*(.5-t)**2,.75-t*t,.5*(.5+t)**2]);b=np.array([.5*(.5-u)**2,.75-u*u,.5*(.5+u)**2]);return float(b@Q[j-1:j+2,i-1:i+2]@a)*.05
assert Q is not None
def curve(p,st=7.):
    p=np.array(p,float);q=np.vstack([2*p[0]-p[1],p,2*p[-1]-p[-2]]);o=[]
    for i in range(1,len(q)-2):
        a,b,c,d=q[i-1:i+3];t0=0;t1=np.hypot(*(b-a))**.5;t2=t1+np.hypot(*(c-b))**.5;t3=t2+np.hypot(*(d-c))**.5
        for t in np.linspace(t1,t2,16,endpoint=False):
            A1=(t1-t)/t1*a+t/t1*b;A2=(t2-t)/(t2-t1)*b+(t-t1)/(t2-t1)*c;A3=(t3-t)/(t3-t2)*c+(t-t2)/(t3-t2)*d;B1=(t2-t)/t2*A1+t/t2*A2;B2=(t3-t)/(t3-t1)*A2+(t-t1)/(t3-t1)*A3;o.append((t2-t)/(t2-t1)*B1+(t-t1)/(t2-t1)*B2)
    o=np.array(o+[p[-1]]);s=np.r_[0,np.cumsum(np.hypot(*np.diff(o,axis=0).T))];n=max(2,round(s[-1]/st));g=np.linspace(0,s[-1],n+1);return np.c_[np.interp(g,s,o[:,0]),np.interp(g,s,o[:,1])]
conc=set(J['zip']['conc'])
def split(i,s):     # edge i divided at the distance s; gives the new node
    p=P[i];at=np.r_[0,np.cumsum(np.hypot(*np.diff(p[:,:2],axis=0).T))];q=np.array([np.interp(s,at,p[:,k]) for k in range(4)],'f4');q[3]=0;j=int(np.searchsorted(at,s));lo=j-1 if s-at[j-1]<2.5 and j>1 else j;hi=j+1 if at[j]-s<2.5 and j<len(p)-1 else j
    n=len(N);N.append([round(float(q[0]),2),round(float(q[1]),2),round(float(q[2]),2)]);a,b,k,_,hw,one=E[i];S_=S[i];E.append([n,b,k,0,hw,one]);P.append(np.vstack([q,p[hi:]]));S.append(S_[max(hi-1,0)]+S_[hi:]);P[i]=np.vstack([p[:max(lo,1)],q]);S[i]=S_[:max(lo,1)]+S_[min(lo,len(S_)-1)];E[i][1]=n
    for c in C['cross']:
        if c[0]==i and c[1]>s:c[0]=len(E)-1;c[1]=round(c[1]-s,1)
    if i in conc:conc.add(len(E)-1)
    return n
def tie(x,z,far):
    b=None
    for i,p in enumerate(P):
        if len(p)<2 or p[:,0].min()>x+far or p[:,0].max()<x-far or p[:,1].min()>z+far or p[:,1].max()<z-far:continue
        l=shapely.LineString(p[:,:2]);d=l.distance(shapely.Point(x,z))
        if d<far and (b is None or d<b[0]):b=(d,i,l.project(shapely.Point(x,z)),l.length)
    if not b:return None
    d,i,s,le=b
    if s<9:return E[i][0]
    if le-s<9:return E[i][1]
    return split(i,s)
def node(x,z):N.append([round(float(x),2),round(float(z),2),round(base(x,z),2)]);return len(N)-1
def lay(a,b,p,hw,c):
    q=curve(p);q[0]=N[a][:2];q[-1]=N[b][:2];y=np.array([base(*v) for v in q]);y=np.convolve(np.r_[y[0],y[0],y,y[-1],y[-1]],np.ones(5)/5,'valid');s=np.r_[0,np.cumsum(np.hypot(*np.diff(q,axis=0).T))];w=lambda d:np.clip(1-d/22,0,1);y=y+(N[a][2]-y[0])*w(s)+(N[b][2]-y[-1])*w(s[-1]-s);y[0]=N[a][2];y[-1]=N[b][2]
    E.append([a,b,1,len(q),hw,0]);P.append(np.c_[q,y,np.zeros(len(q))].astype('f4'));S.append(c*len(q))

PL=J['places'];OWN=J['own']=[];A=J['add'];clear=J['zip']['clear'];sc=J['zip']['sc'];r2=lambda v:round(float(v),2)
GREY=['p',[.275,.285,.305],.45];BL=['b'];WHT=[.6,.6,.57]
def box(x,z,yaw,w,d,m=0):      # corners of a rectangle whose front looks towards (sin yaw, cos yaw)
    c,s=math.cos(yaw),math.sin(yaw);w=w/2+m;d=d/2+m;return [[r2(x+c*u+s*v),r2(z-s*u+c*v)] for u,v in((-w,-d),(w,-d),(w,d),(-w,d))]
# ── names ──
PL[21]['name']='بنکەی پۆلیسی سیروان|بەڕێوەبەرایەتی ناحیەی سیروان'
PL[25]['name']=''
PL[1].update(k='gov',name='سەرۆکایەتی شارەوانی سیروان');PL[1].pop('dome',None)
PL[41].update(name='',trees=[]);PL[41].pop('front',None)
# the hall of mourning behind the car wash, with its small yard
p=PL[10];hall=p['parts'][:2];p['parts']=p['parts'][2:];p.update(name='غەسلی جاف',k='garage')
PL.append(dict(k='place',name='هۆڵی شەهید حاجی عەلی',at=[-172,-232],wh=1.7,parts=hall,wall=[[-190.6,-230.6],[-175.7,-206],[-143.4,-214],[-158.6,-244.2],[-163.6,-247.9],[-170.2,-243.2],[-171,-242.6]],gate=[[-151,-229.1]],court=[],pave=[dict(p=[[-151.6,-230.5],[-150.2,-227.7],[-175,-215.5],[-181,-225.5],[-178.5,-229],[-173.4,-219.5]],k='c')],road=[-146,-231],col=p['col']))
OWN.append(['wash',-219,-216,1.1])
# houses, not a fuel station
q=PL[20];q.update(k='yard',parts=[],pave=[],name='',at=[-520,-548]);[q.pop(k,None) for k in('board','col','roundtop')]
def ad(x,z,t,pw,pd,w,d,dz,dx=0,fl=1,mh=0,lk={},rt=0):A.append([r2(x),r2(z),t,pw,pd,w,d,dz,fl,0,dx,rt,.75,None,mh,lk])
ad(-533.4,-554,1.0,21,20,17,14,-2.6,lk={'w':['p',[.34,.35,.365],.35],'s':GREY,'y':BL,'yh':1.8,'g':[.17,.02,.02],'t':[.33,.34,.35],'p':1})
ad(-522.6,-533.6,1.0,12.6,14.5,11.4,10,-1.9,lk={'w':BL,'s':BL,'y':BL,'yh':1.7,'g':WHT,'t':[.33,.34,.35]})
ad(-508.6,-540.6,-.59,12.4,19.5,11.2,12.6,-3,lk={'w':['c',[.66,.62,.52],.25],'s':GREY,'y':GREY,'yh':1.8,'g':[.3,.35,.38],'t':[.55,.54,.5],'p':1,'tr':1})
# ── the row of shops on the south side of the side street, from the main road on: thirty of them, each 3.43 m wide ──
drop=[5535,5765];J['drop']+=drop;A[3]=A[90]=None;J['shops'].pop('-4')
T=2.653;YAW=math.atan2(-.4695,-.8829);uv=lambda u,v:(-310+.4695*u+.8829*v,-260+.8829*u-.4695*v);v0,sw=33.6,3.43      # from the very corner of the crossroads
SH={1:['cig','دیلان|جگەرەفرۆش','market/black',1],2:['chick','مسعود|مریشک فرۆش','market/red',1],3:['elec','یاسین|فرۆشگای ئەلیکترۆنی','phone/blue',1],6:['tailor','خەیاتی هۆگر','women/teal',1],8:['phone','hta phone|وەرشەی مۆبایل','phone/black',1],9:['phone','سارا|ئینتەرنێت و ئێکسسواراتی مۆبایل','phone/purple',1],10:['estate','نووسینگەی خانووبەرە','office/white',1],
 20:['fixap','وەرشەی ئامێرە کارەباییەکان|غەسالە و موبەڕیدە','garage/sky',1],21:['bike','چاککردنەوەی ماتۆڕ','garage/red',1]}
col=[[.66,.62,.52],[.60,.58,.53],[.52,.50,.46],[.64,.60,.50]]
def row(a,b,d,k,n,h=4.3):
    us=[];nm=[];i=a
    while i<=b:
        t=SH.get(i);wd=2*sw if i==6 else sw
        if t:us.append([wd,t[0],t[3],999]);nm.append(dict(n=t[1],k=t[2]))
        else:us.append([wd,'ration',1 if i%3 else 0,999]);nm.append(dict(n='دابەشکردنی بەشەخۆراک',k=['farm/green','market/white','market/sky','market/yellow'][i%4]) if i%2 else None)
        if not t and not i%2:us[-1][3]=-1
        i+=2 if i==6 else 1
    v=v0+sw*(a-1+b)/2;x,z=uv(150+d/2,v);A.append([r2(x),r2(z),T,0,0,round(sw*(b-a+1),2),d,0,1,1,0,n%3,.8,None,dict(u=us[::-1],k=k,d=1.9 if k==3 else 1.3,h=h,w=col[n%4],m=1)]);J['shops'][str(-len(A))]=nm[::-1]
row(1,3,5.7,1,0);row(6,7,5.7,1,1);row(8,10,8,1,2)
for n,a in enumerate((11,16,21,26)):row(a,a+4,8,3,n,4.1)
x,z=uv(150,v0+sw*3.5);OWN.append(['week',r2(x),r2(z),YAW,r2(7*sw),10.6,5.8,sw])
x,z=uv(150,v0+sw*4.5);OWN.append(['cam',r2(x),r2(z),YAW,sw,5.75,4.6])
clear.append([[r2(a) for a in uv(*q)] for q in((146.4,32),(146.4,137.5),(168.5,137.5),(168.5,32))])
# ── the user's street ──
g=lambda i,**k:HO[i][15].update(k)
HO[1020]=[r2(-189.58-.892*5.65),r2(-704.55+.451*5.65),2.67,8.0,27.9,7.7,12.9,2.7,1,0,.1,0,.73,None,3.75,{'w':['c',[.70,.60,.36],.3],'s':GREY,'y':BL,'yh':1.45,'g':[.60,.64,.66],'gk':2,'gs':1,'fr':[.72,.72,.70],'t':[.62,.54,.34],'p':0,'pp':['c',[.70,.60,.36],.3],'gd':2}]
g(1021,w=GREY,s=['c',[.42,.34,.22],.6],y=GREY,yh=1.7,g=[.46,.62,.54],gk=0,p=1,t=[.30,.30,.30],fr=[.7,.7,.68],gd=1);HO[1021][14]=4.5
HO[1022][8]=2;HO[1022][14]=7.4;g(1022,w=['p',[.24,.25,.27],.35],y=GREY,yh=1.6,g=[.05,.045,.03],gk=0,fr=[.24,.10,.05],p=0,gd=1)
h=HO[1023];h[0],h[1],h[3],h[8],h[10],h[14]=-220.36,-688.63,10.5,1,-.05,4.4;g(1023,p=1,gd=1,pp=GREY)
f=math.atan2(-.451,-.892)      # their fronts look to the park
bed=lambda x,z,yaw,w,d,k,tr=[]:OWN.append(['bed',r2(x),r2(z),yaw,w,d,k,tr])
at=lambda a,b,x=-189.58,z=-704.55:(x-.892*a-.451*b,z+.451*a-.892*b)
OWN.append(['steps',*[r2(v) for v in at(9.0,11.1)],r2(f),3.7,3.42,.95])
# the strip at the corner beside the house and the plot at the other end of the row
for b,k in((-8.6,0),(1.2,2),(10.2,0)):bed(*at(-3.95,b),f,7.2,8.2,k,[['fruit',-2.6,3.4,.8],['fruit',2.6,-3.4,.75]] if k else [['fruit',2.8,3.4,.85]])
for a,b,w,d,k,tr in((36.4,-9,9.5,8,0,[['fruit',-3.5,3,.9]]),(47.5,-9,8,8,2,[['fruit',3,-3,.8]]),(36.4,9.5,9.5,8.5,2,[['fruit',3.4,3.2,.9],['oak',-3.4,-3,.4]]),(47.5,9.5,8,8.5,0,[['fruit',2.8,3,.9]]),(36.6,.2,9,7,0,[])):bed(*at(a,b),f,w,d,k,tr)
sc.append(['cabin',*[r2(v) for v in at(47.5,.6)],r2(f),4.4,3.6,2.4,[.45,.46,.47],[.4,.41,.42]])
clear.append([[r2(v) for v in at(a,b)] for a,b in((-8.2,-14),(1.5,-14),(1.5,14.4),(-8.2,14.4))]);clear.append([[r2(v) for v in at(a,b)] for a,b in((31,-14),(53,-14),(53,15),(31,15))])
# the row slopes along the street, not from the street to the back
x,z=at(18,.6);OWN.append(['pad',r2(x),r2(z),r2(f),37,30,[32.33,-.02]])
# the house behind: all the open ground there is its yard
HO[1402][:15]=[-165.09,-674.85,-2.23,23.2,41.4,16.4,13.1,7.6,1,0,-3.6,0,.75,None,4.2];g(1402,w=BL,s=BL,yh=1.6,g=WHT,gk=2,t=[.33,.34,.35])
# ── the father's row: every house reaches to the street ──
J['drop']+=[2481,2482,5710,5715];n_=(.914,-.407)
def fr(i,x,z,t_,pw,pd,hw_,hd_,dz,dx=0,mh=0,**k):HO[i][:15]=[r2(x),r2(z),t_,pw,pd,hw_,hd_,dz,1,0,dx,HO[i][11],HO[i][12],None,mh];g(i,**k)
OR=['c',[.60,.17,.05],.3]
fr(1243,-232.95,-806.19,-1.99,10.45,26.8,10.4,17.5,-4.6,mh=4.4,w=GREY,s=BL,y=GREY,yh=1.7,g=[.20,.28,.34],gk=1,p=1,fr=[.72,.72,.70])
fr(1244,-234.24,-794.11,-1.99,10.4,39.1,10.3,18.5,.2,mh=4.5,w=GREY,s=GREY,y=GREY,yh=1.75,g=[.13,.02,.02],gk=2,p=1,t=[.33,.34,.35],fr=[.72,.72,.70])
HO[1245][14]=4.3;g(1245,w=['c',[.68,.60,.44],.35],s=GREY,y=['c',[.62,.56,.42],.4],yh=1.6,g=[.50,.13,.03],gk=1,p=1,t=[.62,.34,.06],pp=OR,c=[.62,.56,.42])
HO[1246][14]=4.4;g(1246,w=GREY,s=BL,y=GREY,yh=1.6,g=WHT,gk=0,p=1)
fr(1247,-216.59,-770.84,-1.99,8.1,27.8,8,16,-2.2,mh=4.2,w=['p',[.36,.34,.31],.45],s=BL,y=BL,yh=1.5,g=[.42,.17,.05],gk=1,p=1)
fr(1248,-212.97,-760.99,-1.99,12.5,27.2,12.3,18.4,-4.3,mh=4.3,w=BL,s=BL,y=BL,yh=1.45,g=[.68,.68,.66],gk=2,gs=1,p=1,fr=[.74,.74,.72],t=[.36,.36,.36])
g(1242,y=['y'],yh=1.7,g=[.62,.56,.44],gk=2,w=GREY)
# coops opposite, blue sheets on them
J['outer']['sheet']=[q for q in J['outer']['sheet'] if not(-214<q[1][0][0]<-195 and -830<q[1][0][1]<-797)]
cy=round(math.atan2(-.914,.407),3)
for x,z,w,d,tp,pn in((-189.4,-779.5,5.6,4.2,0,3),(-195.0,-790.4,4.6,3.6,1,2.6),(-199.3,-800.0,5.6,4.2,1,2.2),(-209.0,-823.2,4.6,4.4,1,2.6),(-206.0,-814.2,4.2,3.2,0,3)):
    OWN.append(['coop',x,z,cy,w,d,tp,pn]);clear.append(box(x,z,cy,w,d+2*pn,.6))
# the two barns: one yard round them, alfalfa, pomegranates and figs behind
OWN.append(['barn',-204.4,-867.8,-.75,[[-218.8,-857.6],[-219.6,-862.4],[-211.2,-870.6],[-204,-873.4],[-194.4,-866.4],[-195.6,-859.4],[-204.6,-853.4],[-212,-853.6]],[1,4.4],[[-198.5,-861.4],[-199.4,-866.8],[-202.4,-858.1]]])
bed(-200.2,-877.6,-.72,9.5,7.5,1,[]);bed(-207.4,-877.4,-.72,3.2,7,2,[['fruit',0,2.4,1],['fruit',0,-.4,.95],['bush',0,-2.8,1.1]]);bed(-199.6,-883.8,-.72,8.5,3,0,[['fruit',-3,0,1],['fruit',0,0,1.05],['oak',3,0,.42]])
clear.append([[-219,-852],[-221,-863],[-212,-881],[-203,-888],[-191,-874],[-196,-858],[-206,-852]])
# ── the fish seller at the edge of the road, the generator at the corner ──
def nearest(x,z,ok=lambda e:e[2]>=1):
    b=None
    for i,p in enumerate(P):
        if len(p)<2 or not ok(E[i]) or p[:,0].min()>x+60 or p[:,0].max()<x-60 or p[:,1].min()>z+60 or p[:,1].max()<z-60:continue
        l=shapely.LineString(p[:,:2]);d=l.distance(shapely.Point(x,z))
        if b is None or d<b[0]:b=(d,i,l.project(shapely.Point(x,z)),l)
    return b
d,i,s,l=nearest(-267.4,-196.8,lambda e:e[2]==4);a=l.interpolate(s);b=l.interpolate(min(s+1,l.length));e=l.interpolate(max(s-1,0));tx,tz=b.x-e.x,b.y-e.y;L=math.hypot(tx,tz);tx/=L;tz/=L;nx,nz=-267.4-a.x,-196.8-a.y;L=math.hypot(nx,nz);nx/=L;nz/=L
yw=math.atan2(tx,tz);OWN.append(['fish',r2(a.x+nx*3.0),r2(a.y+nz*3.0),r2(yw),1 if math.cos(yw)*nx-math.sin(yw)*nz>0 else -1]);print('fish seller',OWN[-1],round(d,1))   # between the awnings; the seller stands on the pavement
OWN.append(['gen',-443.9,-602.9,r2(math.atan2(-.496,-.868)),8.6,7]);clear.append(box(-443.9,-602.9,OWN[-1][3],8.6,7,1))
clear.append([[r2(546+13*math.cos(a)),r2(728+13*math.sin(a))] for a in np.linspace(0,6.283,13)[:-1]]);PL[27]['trees']=[]
# ── a street a little wider; the walls beside it stand back ──
E[930][4]=3.2
h=HO[1121];h[4]=9.85;c,s=math.cos(h[2]),-math.sin(h[2]);h[0]=r2(h[0]-s*.75);h[1]=r2(h[1]-c*.75);h[7]=-.95
h=HO[1133];h[3]=9.7;c,s=math.cos(h[2]),-math.sin(h[2]);h[0]=r2(h[0]-c*.75);h[1]=r2(h[1]+s*.75);h[5]=9.1;h[10]=-.22
# ── a gap in the middle of the main road where one can turn round, opposite the generator ──
one=lambda e:e[2]==4 and e[5]==1
d,i,s,l=nearest(-463,-592,one);a=split(i,s);q=N[a];d,i,s,l=nearest(-478,-582,lambda e:one(e) and e is not E[i] and a not in e[:2]);s=l.project(shapely.Point(q[:2]));b=split(i,s);print('turn',N[a],N[b])
lay(a,b,[N[a][:2],[(N[a][0]+N[b][0])/2,(N[a][1]+N[b][1])/2],N[b][:2]],3.4,'0');E[-1][2]=2
al=lambda x,z:(x+470)*-.469+(z+588.3)*-.883;inm=lambda q,m:math.hypot(q[1]+470,q[2]+588.3)<9 and abs(al(q[1],q[2]))<m
J['zip']['sc'][:]=[q for q in sc if not(q[0] in('kb','rail') and inm(q,4.5))];J['bazaar']['tr']=[q for q in J['bazaar']['tr'] if not inm(q,6)]
# ── the road beside the greenhouses goes straight on to the orchard ──
J['drop']+=[3651];n0=len(E);a=tie(-388.5,-1413.9,3);b=tie(-433,-1350,6);lay(a,b,[N[a][:2],[-396.5,-1408.5],[-402,-1400],[-408.5,-1386],[-414,-1369],[-419.5,-1357.5],[-426,-1352],N[b][:2]],2.1,'9')
# the orchard of pomegranates: an entrance, a seat in the shade, flowers and a kitchen garden at the house
OR_=rd('orch.json')
OWN.append(['arch',-377.6,-1452,1.45,5.2,'باخی هەناری ئێمە']);OWN.append(['rest',-307,-1428,-.7]);bed(-303.5,-1420.5,-.73,8,5,2,[['bush',-3.4,2,.9],['bush',3.4,2,.9]]);bed(-281.5,-1425,-.15,5,9,0,[])
clear.append(box(-307,-1428,-.7,4.6,3.8,1.2));clear.append(box(-303.5,-1420.5,-.73,8,5,.5))
for q in OR_:      # full rows, no gaps, a little larger trees
    p=np.array(q[6][0],float).reshape(-1,2)/2;c=p.mean(0)
    if q[0]==0 and -346<c[0]<-300 and -1470<c[1]<-1400:q[4]=1.3;q[3]=3.9;ORC=shapely.Polygon(p)
# ── the stream, from the orchards in the east down past the father's house to the river ──
ST=[(172,-629),(150,-636),(128,-646),(118,-656),(108,-676),(92,-696),(66,-711),(40,-717),(12,-720),(-14,-724),(-40,-733),(-56,-746),(-74,-757),(-100,-758),(-126,-760),(-146,-764),(-163,-773),(-176,-786),(-183,-798),(-185,-810),(-181,-822),(-173,-832),(-172,-846),(-180,-860),(-187,-873),(-196,-887),(-205,-902),(-206,-920),(-208,-938),(-218,-956),(-232,-976),(-241,-996),(-248,-1018),(-262,-1034),(-284,-1048),(-303,-1062),(-315,-1080),(-330,-1105),(-342,-1132),(-350,-1165),(-355,-1200),(-358,-1240),(-360,-1275),(-368,-1300),(-385,-1318),(-402,-1336),(-410,-1356),(-403,-1382),(-395,-1402),(-386,-1420),(-385,-1440),(-388,-1462),(-384,-1486),(-379,-1510),(-374,-1535)]
rv=np.fromfile(W+'rivers.bin','<f4').reshape(-1,3);k=np.argmin(np.hypot(rv[:,0]+373,rv[:,1]+1551));ST.append((float(rv[k,0]),float(rv[k,1])));end=float(rv[k,2])
q=curve(ST,6.);y=np.array([base(*p) for p in q]);y=np.convolve(np.r_[y[0],y[0],y,y[-1],y[-1]],np.ones(5)/5,'valid')
w=np.minimum.accumulate(y)-.62;w[-8:]=np.minimum(w[-8:],np.linspace(w[-8],end,8));w=np.minimum.accumulate(w);print('stream',len(q),round(float(np.hypot(*np.diff(q,axis=0).T).sum())),'m, falls',round(float(w[0]),1),'→',round(float(w[-1]),1),'river',round(end,1),'deepest below the ground',round(float((y-w).max()),1))
np.vstack([rv,np.c_[q,w]]).astype('<f4').tofile(W+'rivers.bin');M['rivers'].append([1.4,len(q)])
# Jan Jan mosque (marked by the resident; sign, white walls, sheet roof and the small minaret are in the street pictures): the wedge between three lanes. u along its west wall, v from it
mj=lambda u,v:[r2(-278.5+.457*u+.889*v),r2(-399.2+.889*u-.457*v)];ve=lambda u:10.07+u*.456
J['drop']+=[966,969,2478];h=HO[970];h[0]-=1.16;h[1]+=.59;h[3]-=2.6;h[5]-=2.6
WT=['c',[.80,.80,.78],.12];PL.append(dict(k='mosque',name='مزگەوتی جان جان',at=mj(20,8),wh=2.2,wall=[mj(0,0),mj(-.6,9.8),mj(34.7,25.9),mj(34,0)],gate=[mj(8.4,ve(8.4))],minaret=mj(31.5,13)+[11.5],mg=1,
  parts=[dict(p=[mj(12.2,.35),mj(12.2,10.9),mj(26,17.2),mj(26,.35)],h=4.5,s='m',r=0),dict(p=[mj(.35,.35),mj(.1,9.7),mj(4.5,ve(4.5)-.35),mj(4.5,.35)],h=2.8,s='l',r=0),dict(p=[mj(12.4,ve(12.4)-4.2),mj(12.4,ve(12.4)-.3),mj(30,ve(30)-.3),mj(30,ve(30)-4.2)],h=3.2,s='l',r=0),dict(p=[mj(4.8,.4),mj(4.8,ve(4.8)-.4),mj(11.6,ve(11.6)-.4),mj(11.6,.4)],h=3.9,s='c',r=0)],
  pave=[dict(p=[mj(.2,.2),mj(.2,9.8),mj(34.2,25.2),mj(33.8,.2)],k='c')],court=[],road=mj(6,16),col=dict(w=WT,y=WT,t=[.62,.62,.60])))
line=shapely.LineString(q);D=set(J['drop'])
for k,h in enumerate(HO):
    if h and k not in D:
        co,si=math.cos(h[2]),math.sin(h[2]);a,b=(h[3],h[4]) if h[3]>0 else (h[5],h[6]);g_=shapely.Polygon([(h[0]+co*u-si*v,h[1]+si*u+co*v) for u,v in((-a/2,-b/2),(a/2,-b/2),(a/2,b/2),(-a/2,b/2))])
        if g_.distance(line)<2:print('house',k,'in the stream',h[:2])
for e,p,s in zip(E,P,S):e[3]=len(p);assert len(p)==len(s)
C['sf']=''.join(S);C['fix4']=1;J['zip']['conc']=sorted(conc);np.vstack(P).astype('<f4').tofile(W+'roads.bin');wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);wr('houses.json',HO);wr('orch.json',OR_)
print('own',len(OWN),'edges',len(E))
