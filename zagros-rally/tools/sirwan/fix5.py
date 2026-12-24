# The main road of Sirwan with three lanes on each side, from one end of the map to the Halabja Gate. The median stays where it is: each carriageway grows outwards.
#   fix5.py <map folder>       after fix4.py. Happens once (map.json city.fix5); restore the map before a second run.
import sys,json,math,numpy as np,shapely
from shapely.strtree import STRtree
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');HO=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges'];N=M['nodes'];O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix5'):sys.exit('fix5 is already in the map')
FULL=6.3   # from the old middle to the new outer kerb: with the 3.7 m on the inside that makes 10 m
D=set(J['drop']);B=[]
def rect(h):
    c,q=math.cos(h[2]),math.sin(h[2]);w=lambda u,v:(h[0]+c*u-q*v,h[1]+q*u+c*v)
    if h[3]>0:a,b,u,v=h[3]/2,h[4]/2,0,0
    else:a,b,u,v=h[5]/2,h[6]/2,h[10] or 0,h[7]
    return shapely.Polygon([w(u-a,v-b),w(u+a,v-b),w(u+a,v+b),w(u-a,v+b)])
B+=[rect(h) for i,h in enumerate(HO) if h and i not in D]+[rect(h) for h in J['add'] if h]
for p in J['places']:
    for q in ([p['wall']] if p.get('wall') else [])+[a['p'] for a in p['parts'] if a['s'] not in 'cf']:
        if len(q)>2:B.append(shapely.Polygon(q).buffer(0))
CR=J['junc'][0];cu=lambda u,v:(CR['x']+u*.8829+v*.4695,CR['z']-u*.4695+v*.8829);B.append(shapely.LineString([cu(12.6,-5),cu(12.6,-26.5)]).buffer(.12))   # the blue fence of the park (js/cross.js)
T_=STRtree(B);BZ=J['bazaar'];wk=[]
for k in 'ns':
    w=BZ['walk'][k];wk.append(shapely.LineString([(-310+.4695*(w['u']+2*i)+.8829*v,-260+.8829*(w['u']+2*i)-.4695*v) for i,v in enumerate(w['v'])]))
nor=lambda p:(lambda t:np.c_[-t[:,1],t[:,0]]/np.maximum(np.hypot(t[:,0],t[:,1]),1e-6)[:,None])(np.gradient(p,axis=0))
main=[i for i,e in enumerate(E) if e[2]==4 and e[5] and 3.6<e[4]<3.8 and e[3]>1];out={};dn={};inn={};ML=[(i,shapely.LineString(R[O[i]:O[i+1],:2])) for i in main]
for i in main:
    p=R[O[i]:O[i+1],:2].astype(float);n=nor(p);lo=FULL;wl=[];gap=99
    for a,v in zip(p,n):
        back_=shapely.LineString([a,a-v*20]);P0=shapely.Point(a);gap=min([gap]+[g for g in (back_.intersection(l).distance(P0) for j,l in ML if j!=i and back_.intersects(l)) if g>8]);ray=shapely.LineString([a,a+v*9])
        for k in T_.query(ray):
            x=ray.intersection(B[k])
            if not x.is_empty:lo=min(lo,x.distance(P0)-1.1)
        for l in wk:
            x=ray.intersection(l)
            if not x.is_empty:wl.append(x.distance(P0)-.1)
    if wl:lo=min(lo,float(np.percentile(wl,25)))
    out[i]=max(3.7,round(lo,2));inn[i]=round(max(0,min(9.6-3.7-out[i],1.7,(gap-7.4-2.6)/2)),2) if gap<30 else 0   # where the shops stand too near the median gives the rest
    for q,v in((E[i][0],n[0]),(E[i][1],n[-1])):dn.setdefault(q,[]).append(v*(out[i]-3.7-inn[i])/2)
ln=sum(np.hypot(*np.diff(R[O[i]:O[i+1],:2],axis=0).T).sum() for i in main);ok=sum(np.hypot(*np.diff(R[O[i]:O[i+1],:2],axis=0).T).sum() for i in main if out[i]>6.2)
print('main road km',round(ln/1000,1),'full width',round(ok/1000,1));print({i:(out[i],inn[i],round(3.7+out[i]+inn[i],1)) for i in main if out[i]<=6.2})
dn={k:np.mean(v,axis=0) for k,v in dn.items()};old={i:R[O[i]:O[i+1],:2].copy() for i in main};q=R.copy()
for i,e in enumerate(E):
    s=slice(O[i],O[i+1]);p=R[s,:2].astype(float);l=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];z=np.zeros(2);a,b=dn.get(e[0],z),dn.get(e[1],z);f=np.clip(1-l/14,0,1)[:,None];g=np.clip(1-(l[-1]-l)/14,0,1)[:,None]
    if i in out:
        m=nor(p)*(out[i]-3.7-inn[i])/2;k=np.maximum(f,g);q[s,:2]=p+m*(1-k)+(a*f+b*g)*1/np.maximum(f+g,1);e[4]=round((3.7+inn[i]+out[i])/2,2)
    elif a.any() or b.any():q[s,:2]=p+a*f+b*g
for k,v in dn.items():N[k][0]=round(float(N[k][0]+v[0]),2);N[k][1]=round(float(N[k][1]+v[1]),2)
# what stands in the new lane steps back behind the kerb; parked cars stand along it
strip=[(shapely.LineString(old[i]),nor(old[i].astype(float)),i) for i in main if out[i]>3.75 or inn[i]>.05]
AREA=shapely.unary_union([l.buffer(7.2) for l,_,_ in strip]);shapely.prepare(AREA)
def back(x,z,r,car=False):
    pt=shapely.Point(x,z)
    for l,n,i in strip:
        d=l.distance(pt)
        if d>out[i]+r+.1 or l.project(pt)<.01 or l.project(pt)>l.length-.01:continue
        k=int(np.argmin(np.hypot(*(old[i]-[x,z]).T)));v=n[k];o=float(((x,z)-old[i][k])@v)
        if abs(o)<2.6:return None
        if o<0:w=0 if car else min(0,-3.7-inn[i]-r-o)
        elif car:w=out[i]-1.05-o if o<out[i]+.9 else 0
        else:w=max(0,out[i]+r-o)
        return (x+v[0]*w,z+v[1]*w) if abs(w)>.02 else None
    return None
cnt={}
def go(name,L,ix,iz,r,car=False):
    for t in L:
        if not(isinstance(t[ix],(int,float)) and isinstance(t[iz],(int,float))):continue
        if not shapely.contains_xy(AREA,t[ix],t[iz]):continue
        b=back(t[ix],t[iz],r,car)
        if b:t[ix],t[iz]=round(b[0],2),round(b[1],2);cnt[name]=cnt.get(name,0)+1
if len(sys.argv)>2:sys.exit()
# Hêmin's three-wheeler stands on the main road at the far corner of that park, where the player marked it
x,z=cu(10.45,-34.5);BZ['cars']=[t for t in BZ['cars'] if math.dist(t[:2],(x,z))>4]
for t in J['own']:
    if t[0]=='fish':t[1:5]=[round(x,2),round(z,2),-2.653,-1]
go('cars',BZ['cars'],0,1,0,True);go('trees',BZ['tr'],1,2,.6);go('things',BZ['pr'],1,2,.35)
def loose(T,u,nm):
    X=np.asarray(T,float).reshape(-1,3);k=0
    for j in np.nonzero(shapely.contains_xy(AREA,X[:,0]/u,X[:,1]/u))[0]:
        b=back(X[j,0]/u,X[j,1]/u,.7)
        if b:X[j,0],X[j,1]=round(b[0]*u),round(b[1]*u);k+=1
    cnt[nm]=k;return X.astype(int).ravel()
C['trees']=loose(C['trees'],1,'town trees').tolist();loose(np.fromfile(W+'trees.bin','<i2'),4,'far trees').astype('<i2').tofile(W+'trees.bin')
# the medians anew: painted kerb and rails follow the new edge, and where a median ends (crossings, U-turns) both sides meet in a round head
DU=[i for i,e in enumerate(E) if e[2]>=3 and e[5] and e[3]>1];nl={i:shapely.LineString(q[O[i]:O[i+1],:2]) for i in range(len(E)) if E[i][3]>1};DT=STRtree([nl[i] for i in DU]);quads=[]
for i in DU:
    p=q[O[i]:O[i+1],:2].astype(float);l=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];g=np.linspace(0,l[-1],max(2,int(l[-1]/3)+1));p=np.c_[np.interp(g,l,p[:,0]),np.interp(g,l,p[:,1])];n=nor(p);h=[]
    for a,v in zip(p,n):
        r=shapely.LineString([a,a-v*22]);P0=shapely.Point(a);d=[x.distance(P0) for j in DT.query(r) if DU[j]!=i for x in [r.intersection(nl[DU[j]])] if not x.is_empty];d=[x for x in d if x>6];h.append(min(d)/2+.05 if d else 0)
    for k in range(len(p)-1):
        if h[k] and h[k+1]:quads.append(shapely.Polygon([p[k],p[k+1],p[k+1]-n[k+1]*h[k+1],p[k]-n[k]*h[k]]).buffer(.02))
road=shapely.unary_union([l.buffer(E[i][4],cap_style='flat') for i,l in nl.items()]+[shapely.Polygon(a).buffer(0) for j in J['junc'] for a in j['asph']])
jq=J['junc'][0];ax,az=np.array(jq['a'])/math.hypot(*jq['a']);nose=lambda u0,u1,v,g,e:shapely.Polygon([(jq['x']+u*az+w*ax,jq['z']-u*ax+w*az) for u,w in [(u0,e)]+[((u0+u1)/2-math.cos(t)*(u1-u0)/2,v+g*math.sin(t)*(u1-u0)/2*.8) for t in np.linspace(0,math.pi,11)]+[(u1,e)]])
heads=[nose(-2.1,1.9,-6.6,1,-10),nose(-2.6,2.8,38.2,-1,41)]   # as in js/cross.js
med=[x for x in shapely.get_parts(shapely.unary_union([shapely.unary_union(quads).difference(road)]+heads).buffer(1.3,join_style='mitre').buffer(-1.3,join_style='mitre')   # slits where two pieces of road meet are no openings
    ) if x.area>6]
MA=STRtree(med);old_={'kb':[], 'rail':[]};keep=[];gone=0;ROAD_=road.buffer(-.2);shapely.prepare(ROAD_)
for t in J['zip']['sc']:
    if t[0] in old_ and len(t[4])==2:
        c=shapely.Point((t[4][0]+t[5][0])/2,(t[4][1]+t[5][1])/2)
        if len(MA.query(c.buffer(2),predicate='intersects')):old_[t[0]].append(t);continue
        if shapely.contains(ROAD_,c):gone+=1;continue
    keep.append(t)
new={'kb':0,'rail':0};ends=0
for m in med:
    c=m.minimum_rotated_rectangle.exterior.coords;w=min(math.dist(c[0],c[1]),math.dist(c[1],c[2]));
    for k,ins,st in(('kb',.02,4.),('rail',.38,4.)):
        near=[t for t in old_[k] if shapely.LineString(t[4:6]).distance(m)<14]
        if not near:continue
        T2=STRtree([shapely.LineString(t[4:6]) for t in near]);b=m.buffer(-ins);
        for r in(2.4,2.,1.6,1.2,.8,.5):
            b2=b.buffer(-r).buffer(r,quad_segs=5)
            if not b2.is_empty and b2.area>.9*b.area:break
        else:continue
        for g in shapely.get_parts(b2):
            z=np.array(g.simplify(.03).exterior.coords);L=[]
            for a,d in zip(z[:-1],z[1:]):
                e=math.dist(a,d);n=max(1,round(e/st))
                for j in range(n):L.append((a+(d-a)*j/n,a+(d-a)*(j+1)/n,e))
            # round part: short pieces; it may be further from the old rail
            for a,d,e in L:
                c=shapely.Point((a+d)/2);far=T2.geometries[T2.nearest(c)].distance(c)
                if far<(9 if e<1.6 else 3.2):J_=[round(float(v),2) for v in(*a,*d)];keep.append([k,round((J_[0]+J_[2])/2,2),round((J_[1]+J_[3])/2,2),0.,J_[:2],J_[2:]]+near[0][6:]);new[k]+=1
print('medians',len(med),'old',{k:len(v) for k,v in old_.items()},'new',new,'taken off the road',gone);J['zip']['sc']=keep
c=lambda x,z:((x+231)*.8829-(z+151)*.4695,(x+231)*.4695+(z+151)*.8829)
n=len(BZ['tr']);BZ['tr']=[t for t in BZ['tr'] if not(abs(c(t[1],t[2])[0])<4 and 13<c(t[1],t[2])[1]<37.2)];print('trees taken off the way round the island',n-len(BZ['tr']))
q.astype('<f4').tofile(W+'roads.bin');C['fix5']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);print('moved',cnt)
