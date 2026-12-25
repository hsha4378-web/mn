# The one gate of the hospital, where the owner of the game says it is (their place code 4857-4642: x 546, z 761), in the west wall; the satellite picture shows a track that ends there.
# The gate of fix35.py on the main road and its drive go away again, and the two staff houses, which had gates of their own, stand inside the wall of the hospital now.
#   fix36.py <map folder>       after fix35.py, before housenos.py. Happens once (map.json city.fix36).
import sys,json,math,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');J=rd('places.json');C=M['city']
if C.get('fix36'):sys.exit('fix36 is already in the map')
C['fix36']=1;E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E]);P=[R[O[i]:O[i+1]].copy() for i in range(len(E))];S=[C['sf'][O[i]:O[i+1]] for i in range(len(E))]
q=next(p for p in J['places'] if p['k']=='hospital');A,B=(550.6,768),(533.5,735);l=math.dist(A,B);d=((B[0]-A[0])/l,(B[1]-A[1])/l);s=(546-A[0])*d[0]+(761.6-A[1])*d[1];G=(round(A[0]+d[0]*s,2),round(A[1]+d[1]*s,2));out=(d[1],-d[0])
# the drive: the two last strips of the map are those of fix35
g=E[-2][0];path,main=E[-1][0],E[-1][1];assert math.dist(N[g][:2],(617,737.1))<3 and E[-2][1]==path,'the drive of fix35 is not where it was'
for L in(E,P,S):L.pop();L.pop()
t=min(range(len(N)),key=lambda i:math.dist(N[i][:2],(537,761)));assert math.dist(N[t][:2],(537,761))<2
N[g]=[round(G[0]+out[0]*.9,2),round(G[1]+out[1]*.9,2),N[t][2]];a,b=np.array(N[g]),np.array(N[t]);k=3;v=a+(b-a)*np.linspace(0,1,k)[:,None];E.append([g,t,2,k,3.1,0]);P.append(np.c_[v,np.zeros(k)].astype('f4'));S.append('0'*k)
# one wall round everything, its first side holds the gate
h=next(p for p in J['places'] if p['k']=='house' and math.dist(p['at'],(578,794))<3);J['places'].remove(h)
q['wall']=[list(A),list(B),[597.7,699.7],[634.7,775.3],[592.1,799.3],[572.9,808.9],[563.4,791]];q['gate']=[list(G)];q['road']=[round(N[t][0],2),round(N[t][1],2)]
F=[556,765];p=q['parts'];p[0].update(dp=[563.5,734.5],f=[553,736]);p[1].update(dp=[579.7,753.8],f=[572,775]);p[4]['p']=[[553.6,756.4],[557.6,756.4],[557.6,759.4],[553.6,759.4]];p[4]['f']=[555.6,766]
for c in h['parts']:c['f']=[566,c['p'][0][1]+3];p.append(c)
i=(-out[0],-out[1]);w=lambda u,o:[round(G[0]+d[0]*u+i[0]*o,2),round(G[1]+d[1]*u+i[1]*o,2)]
q['pave']=[dict(p=[w(-3.2,-.2),[552.5,767.2],[566,765.5],[575.5,761],[588,755],[586.2,751.8],[573.6,756.8],[570.6,752.6],[557.9,753.7],[557.9,760],w(2.6,2.6),w(2.6,-.2)],k='c'),q['pave'][1],
 dict(p=[[557.6,766.7],[563.2,765.9],[573.5,787.2],[580.4,801.2],[573.6,804.8]],k='c')]
q['cars']=[[582,758.2,1.1],[563.2,768.6,2.03,3]];q['lights']=[[602.5,724.5],[551,769.2-1.6],[594.5,722.5],[590.5,756.5]]
H=[x for x in q['hedge'] if x[1]!=1.3];n=(.8982,-.4395);x=lambda t_:[round(616.2+.4395*t_-n[0],2),round(737.5+.8982*t_-n[1],2)];q['hedge']=H+[['bush',1.3,.5,x(-26),x(20)]]
# no tree in the way
U=shapely.unary_union([shapely.Polygon(q['wall']).exterior.buffer(1.2),shapely.LineString([G,N[t][:2]]).buffer(4.5)]+[shapely.Polygon(c['p']).buffer(1) for c in q['pave']]+[shapely.Polygon(c['p']).buffer(1.5) for c in p])
L=C['trees'];C['trees']=[v for j in range(0,len(L),3) if not U.contains(shapely.Point(L[j],L[j+1])) for v in L[j:j+3]]
for c in q['pave']:
    c_=shapely.Polygon(c['p']);assert c_.is_valid,c
    for r in p:
        if c_.intersection(shapely.Polygon(r['p'])).area>1:print('  paving under a building',round(c_.intersection(shapely.Polygon(r['p'])).area,1))
C['sf']=''.join(S);assert len(C['sf'])==sum(map(len,P)) and not any(c[0]>=len(E) for c in C['cross']);np.vstack(P).astype('<f4').tofile(W+'roads.bin')
print('fix36: gate',G,'node',N[g],'edges',len(E),'trees away',(len(L)-len(C['trees']))//3)
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
