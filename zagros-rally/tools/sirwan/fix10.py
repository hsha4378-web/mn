# The road to Basharat is one and the same road over its whole length, and the children's playground (385-402) keeps its things behind its fence; as told by the person who lives there.
#   fix10.py <map folder>       after fix9.py. Happens once (map.json city.fix10).
import sys,json,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix10'):sys.exit('fix10 is already in the map')
# ── one width from where the two carriageways meet to the edge of the map ──
adj={}
for i,e in enumerate(E):adj.setdefault(e[0],[]).append(i);adj.setdefault(e[1],[]).append(i)
n=1291;d=np.array([.9,-.43]);S=[]
while 1:
    b=None
    for i in adj[n]:
        if i in S or E[i][2]<3:continue
        p=R[O[i]:O[i+1],:2];p=p if E[i][0]==n else p[::-1];q=p[min(3,len(p)-1)]-p[0];s=q/np.hypot(*q)@d
        if b is None or s>b[0]:b=(s,i,p)
    if not b or b[0]<.5:break
    s,i,p=b;S.append(i);n=E[i][1] if E[i][0]==n else E[i][0];v=p[-1]-p[max(-4,-len(p))];d=v/np.hypot(*v)
for i in S:E[i][4]=4.6
# ── the playground: the carriageway before it runs straight, beside the other one, and no longer bends into the ground ──
i=next(i for i in adj[1193] if E[i][:2]==[1193,1137]);a,b=O[i],O[i+1];P=R[a:b];P[0,:2]=(-56,-242.5);P[-1,:2]=(-128,-205.7);t=np.linspace(0,1,b-a)[:,None];P[:,:2]=P[0,:2]*(1-t)+P[-1,:2]*t
for nd,j in((1193,0),(1137,-1)):
    x,z=float(P[j,0]),float(P[j,1]);N[nd][:2]=[round(x,2),round(z,2)]
    for k in adj[nd]:
        if k!=i:R[O[k] if E[k][0]==nd else O[k+1]-1,:2]=(x,z)
q=J['places'][11];assert q['k']=='fun';q['wall'][2]=[-62.9,-246.4]
q['rides']=[['swing',-74.5,-252.6],['slide',-79.3,-247.6],['carousel',-69.8,-249],['slide',-83.5,-242.6],['swing',-88,-247],['seesaw',-92.5,-240.5],['slide',-96,-245],['wheel',-101,-234.4],['seesaw',-109,-238]]
L=shapely.union_all([shapely.LineString(R[O[k]:O[k+1],:2]).buffer(E[k][4]+.9) for k in [i]+S]);shapely.prepare(L);free=lambda x,z:not L.contains(shapely.Point(x,z))
T=np.array(C['trees'],float).reshape(-1,3);k=[t for t in T if free(t[0],t[1])];tr=J['bazaar']['tr'];kt=[t for t in tr if free(t[1],t[2])];print('road parts',len(S),'trees off the road',len(T)-len(k),len(tr)-len(kt));C['trees']=[int(v) for t in k for v in t];J['bazaar']['tr']=kt
F=shapely.LineString(R[a:b,:2]);w=shapely.Polygon(q['wall']);print('fence to asphalt',round(F.distance(w)-E[i][4],2),'things to the fence',[round(w.exterior.distance(shapely.Point(r[1:3])),1) for r in q['rides']],all(w.contains(shapely.Point(r[1:3])) for r in q['rides']))
C['fix10']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);R.tofile(W+'roads.bin')
