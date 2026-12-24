# The garden at the bazaar crossing (باخچەی پیران) behind one fence that leaves the pavement free, and a bus stop on the main road; as told by the person who lives there.
#   fix6.py <map folder>       after fix5.py. Happens once (map.json city.fix6); restore the map before a second run.
import sys,json,math,numpy as np
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in M['edges']])
if C.get('fix6'):sys.exit('fix6 is already in the map')
CR=J['junc'][0];cu=lambda u,v:[round(CR['x']+u*.8829+v*.4695,2),round(CR['z']-u*.4695+v*.8829,2)];uv=lambda x,z:((x-CR['x'])*.8829-(z-CR['z'])*.4695,(x-CR['x'])*.4695+(z-CR['z'])*.8829)
BZ=J['bazaar'];U0,U1,V0,V1=14.7,34.5,-25.8,-6.5
n=len(BZ['wl']);BZ['wl']=[w for w in BZ['wl'] if not(w[3]=='rail' and abs(uv(*w[0])[0]-14)<.3)];print('second fence taken away',n-len(BZ['wl']))
J['parks'].append(['باخچەی پیران',[cu(U0,V1),cu(U1,V1),cu(U1,V0),cu(U0,V0)],{'huts':[],'rings':[[*cu(24.6,-16.2),3.1]],'gate':cu(26.3,V1),'line':None,'dry':None,'f':3}])
J['paths']+=[[cu(26.3,-6.7),cu(26.3,-12.4)],[cu(18.2,-10.2),cu(31.6,-10.2)],[cu(31.6,-10.2),cu(31.6,-22.4)],[cu(31.6,-22.4),cu(18.2,-22.4)],[cu(18.2,-22.4),cu(18.2,-10.2)]]
yaw=math.atan2(CR['a'][0],CR['a'][1]);J['own'].append(['garden',*cu(24.6,-16.2),round(yaw,4)])
for q,(a,b) in zip(J['rows'][4:6],(((15.4,-8),(15.4,-25)),((19,-7.2),(33.5,-7.2)))):q[3]=[cu(*a),cu(*b)]
BZ['tr']=[t for t in BZ['tr'] if not(U0-.5<uv(t[1],t[2])[0]<U1 and V0<uv(t[1],t[2])[1]<V1+4)]
for k,u,v,s in(('oak',20.6,-13,.95),('oak',29.3,-13.2,.9),('oak',20.4,-19.6,1.),('oak',29.2,-19.8,.85),('pine',16.5,-24.2,.55),('pine',33.2,-24.4,.6),('olive',33.3,-8.6,.7),('olive',16.6,-9.2,.65),('fruit',24.8,-24.3,.8),('fruit',33.3,-16.5,.8),('shrub',22.6,-8.4,.7),('shrub',29.8,-8.4,.7),('shrub',21.5,-24.4,.7),('shrub',28.5,-24.4,.7)):BZ['tr'].append([k,*cu(u,v),s])
X=np.array(C['trees'],float).reshape(-1,3);g=np.array([uv(a,b) for a,b in X[:,:2]]);bad=(g[:,0]>U0-2.5)&(g[:,0]<U1)&(g[:,1]>V0)&(g[:,1]<V1+4);C['trees']=X[~bad].astype(int).ravel().tolist();print('old trees there',int(bad.sum()))
# the bus stop at 342 x 359: on the strip between the main road and the street beside it
b=None
for i,e in enumerate(M['edges']):
    if e[2]==4 and e[5]:
        r=R[O[i]:O[i+1],:2].astype(float)
        for p,q in zip(r[:-1],r[1:]):
            t=min(1,max(0,((np.array([-506,-676])-p)@(q-p))/max((q-p)@(q-p),1e-6)));m=p+(q-p)*t;d=np.hypot(*(m-[-506,-676]))
            if b is None or d<b[0]:b=(d,m,(q-p)/np.hypot(*(q-p)),e[4])
d,m,t,hw=b;n=np.array([-t[1],t[0]]);p=m+n*(hw+2.35);J['own'].append(['stop',round(float(p[0]),2),round(float(p[1]),2),round(math.atan2(-n[0],-n[1]),4)]);print('bus stop',J['own'][-1])
X=np.array(C['trees'],float).reshape(-1,3);k=np.hypot(X[:,0]-p[0],X[:,1]-p[1])>4;C['trees']=X[k].astype(int).ravel().tolist()
# what still stood in the lane that fix5 added (young trees in their cages, posts) goes behind the kerb
import collections,shapely
L=[];nrm=[]
for i,e in enumerate(M['edges']):
    if e[2]==4 and e[5] and e[3]>1:L.append((shapely.LineString(R[O[i]:O[i+1],:2]),e[4]))
T=shapely.STRtree([l for l,_ in L]);cnt=collections.Counter()
def off(t,ix,iz,name,r):
    pt=shapely.Point(t[ix],t[iz])
    for _ in range(3):
        b=None
        for k in T.query(pt.buffer(8)):
            l,hw=L[k];d=l.distance(pt)
            if d<hw+r-.05 and (b is None or d<b[0]):b=(d,l,hw)
        if not b:break
        d,l,hw=b;q=l.interpolate(l.project(pt));v=np.array([pt.x-q.x,pt.y-q.y])/max(d,1e-6);pt=shapely.Point(q.x+v[0]*(hw+r),q.y+v[1]*(hw+r))
    if (pt.x,pt.y)!=(t[ix],t[iz]):cnt[name]+=1;t[ix],t[iz]=round(pt.x,2),round(pt.y,2)
for t in J['zip']['sc']:
    if t[0] in('cage','dead','mast','bill','cabin','trafo','wt') or t[0]=='pick' and not isinstance(t[4],list):off(t,1,2,t[0],.65)
print('off the road',dict(cnt));print({t[0]:t for t in J['zip']['sc'] if t[0] in('cage','dead','mast','chev')})
C['fix6']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J)
