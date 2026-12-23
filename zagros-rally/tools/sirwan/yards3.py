# A yard for every house, and in front of it: houses that had no plot at all get one, and where the front of a house stood on the wall of its yard the house goes back
# as far as its plot allows and gives the rest from its own depth. Roof and yard cannot be told apart in the picture where the houses stand wall to wall.
#   yards3.py <map folder>       after lanes3.py. Happens once (map.json city.yards3); restore the map before a second run.
import sys,os,json,math,numpy as np,shapely
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)));from rects import quad,own,ar
W=sys.argv[1].rstrip('/')+'/';rd=lambda f:json.load(open(W+f));H=rd('houses.json');J=rd('places.json');M=rd('map.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4)
if M['city'].get('yards3'):sys.exit('yards3 is already in the map')
walk=lambda hw,one:2.3 if hw>3.9 or one else 1.25 if hw>2.7 else .5
o=0;OB=[]
for a,b,k,n,hw,one in M['edges']:
    r=R[o:o+n,:2].astype(float);o+=n
    if n>1:OB.append(shapely.LineString(r).buffer(hw+walk(hw,one),cap_style='flat'))
nr=len(OB)
def poly(p):
    if isinstance(p,dict):
        for v in p.values():poly(v)
    elif isinstance(p,list):
        if len(p)>2 and all(isinstance(q,list) and len(q)==2 and all(isinstance(c,(int,float)) for c in q) for q in p):
            q=shapely.Polygon(p).buffer(.25)
            if 1<q.area<40000:OB.append(q)
        else:
            for v in p:poly(v)
poly({k:v for k,v in J.items() if k not in('add','zip','outer')});poly(J['outer'].get('sheet'));poly(J['zip']['clear'])
OB+=[quad(*h[:3],own(h)).buffer(.2) for h in J['add'] if h];OB=[p for p in OB if p.is_valid];TO=shapely.STRtree(OB)
D=set(J['drop']);ok=lambda i,h:h and i not in D and not(len(h)>9 and h[9]);plot=lambda h:[-h[3]/2,h[3]/2,-h[4]/2,h[4]/2] if h[3]>0 else own(h)
B=[quad(*h[:3],plot(h)) if h and i not in D else shapely.Point(1e6,1e6) for i,h in enumerate(H)];TB=shapely.STRtree(B);B=list(B)
def free(i,s,e,d):          # may side e of the plot s go out by d?
    a=list(s);lo=e in(0,2)
    if lo:a[e+1]=s[e]-.03;a[e]=s[e]-d
    else:a[e-1]=s[e]+.03;a[e]=s[e]+d
    q=quad(*H[i][:3],a);return all(OB[j].intersection(q).area<.03 for j in TO.query(q,predicate='intersects')) and all(j==i or B[j].intersection(q).area<.03 for j in set(TB.query(q))|{j for j in new_ if B[j].intersects(q)})
new_=set();new=0;front=0;less=0;poor=[]
idx=[i for i,h in enumerate(H) if ok(i,h) and h[5]*h[6]>16 and min(h[5],h[6])>2.9]
order=sorted(idx,key=lambda i:(H[i][3]<=0,-H[i][5]*H[i][6]))
for i in order:
    h=H[i]
    while len(h)<11:h.append(0)
    none=h[3]<=0;s=plot(h);q=own(h)
    if none:
        new+=1
        for _ in range(16):
            for e,want in((3,5.),(2,3.),(0,2.6),(1,2.6)):
                if abs(s[e]-q[e])<want and free(i,s,e,.35):s[e]+=-.35 if e in(0,2) else .35
    fg=s[3]-q[3];goal=3.4 if h[6]>8 else 3.;need=goal-fg
    if need>.12:
        front+=1
        for _ in range(12):
            if need>.1 and s[3]-q[3]<goal and (none or _<6) and free(i,s,3,.3):s[3]+=.3;need-=.3
        if need>0:
            bk=min(max(0,q[2]-s[2]-.15),need);h[7]-=bk;need-=bk
        if need>.1:
            m=min(need,max(0,h[6]-5.2),h[6]*.36)
            if m>.1:h[6]-=m;h[7]-=m/2;need-=m;less+=1
        q=own(h)
        if s[3]-q[3]<2.2 and h[5]>8.4 and s[1]-q[1]<2.6 and q[0]-s[0]<2.6:      # a flat house: a yard beside it as well
            m=min(3.,h[5]*.33);h[5]-=m;h[10]+=(m/2 if i%2 else -m/2);q=own(h)
        if ar(s)-ar(q)<12:poor.append((i,round(h[0]),round(h[1])))
    c,k=math.cos(h[2]),math.sin(h[2]);u,v=(s[0]+s[1])/2,(s[2]+s[3])/2
    h[0],h[1]=round(h[0]+c*u-k*v,2),round(h[1]+k*u+c*v,2);h[3],h[4]=round(s[1]-s[0],2),round(s[3]-s[2],2);h[5],h[6]=round(h[5],2),round(h[6],2);h[7],h[10]=round(h[7]-v,2),round(h[10]-u,2)
    B[i]=quad(*h[:3],plot(h));new_.add(i) if none else None
# land inside a block that no plot took belongs to the houses beside it: their walls go out to it (gardens, orchards and sheds are laid out in js/homes.js)
from shapely.ops import polygonize,unary_union
o=0;LS=[]
for e in M['edges']:
    r=R[o:o+e[3],:2].astype(float);o+=e[3]
    if e[3]>1 and abs(r[0,0])<1100 and abs(r[0,1])<1300:LS.append(shapely.LineString(r))
F=[f for f in polygonize(unary_union(LS)) if 600<f.area<26000];TF=shapely.STRtree(F);inside={}
for i in idx:
    for j in TF.query(shapely.Point(H[i][:2]),predicate='within'):inside.setdefault(int(j),[]).append(i)
grown=0;gain=0;B0={i:B[i].area for i in idx};full=set()
for j,v in inside.items():
    if sum(B[i].area for i in v)<.18*F[j].area:continue       # an open green with a house or two
    S_={i:plot(H[i]) for i in v};q0={i:own(H[i]) for i in v};live=[(i,e) for i in v for e in(2,0,1)]
    for _ in range(22):
        nxt=[]
        for i,e in live:
            s=S_[i]
            if abs(s[e]-q0[i][e])>10 or ar(s)>560 or not free(i,s,e,.5):continue
            s[e]+=-.5 if e in(0,2) else .5;B[i]=quad(*H[i][:3],s);new_.add(i);nxt.append((i,e))
        live=nxt
        if not live:break
    for i in v:
        h=H[i];s=S_[i]
        if ar(s)-B0[i]<4:continue
        grown+=1;gain+=ar(s)-B0[i];c,k=math.cos(h[2]),math.sin(h[2]);u,w=(s[0]+s[1])/2,(s[2]+s[3])/2
        h[0],h[1]=round(h[0]+c*u-k*w,2),round(h[1]+k*u+c*w,2);h[3],h[4]=round(s[1]-s[0],2),round(s[3]-s[2],2);h[7],h[10]=round(h[7]-w,2),round(h[10]-u,2);B[i]=quad(*h[:3],plot(h))
print('plots grown into the land beside them',grown,round(gain),'m²')
M['city']['yards3']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('houses.json',H);wr('map.json',M)
L=[H[i] for i in idx];fr=[h[4]/2-h[7]-h[6]/2 for h in L];print('houses',len(L),'new plots',new,'front made',front,'shallower houses',less,'front under 2 m',sum(f<2 for f in fr),'under 3',sum(f<2.9 for f in fr),'little yard',len(poor),poor[:10],'left out as too small',sum(1 for i,h in enumerate(H) if ok(i,h) and h[3]<=0))
