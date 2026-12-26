# The owner of the game, code 3678-3751: the block by the main road there has houses; the picture shows mostly yards and trees, so how they look is a guess.
# Three houses face the upper street and two the lower one, between the stalls by the main road and the houses 1041 and 1043. The blue sheet among them goes.
#   fix39.py <map folder>       after fix38.py, before housenos.py. Happens once (map.json city.fix39).
import sys,json,math,copy,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');J=rd('places.json');H=rd('houses.json');C=M['city']
if C.get('fix39'):sys.exit('fix39 is already in the map')
C['fix39']=1;A=J['add'];D=set(J['drop']);T=-.4558;c0,s0=math.cos(T),math.sin(T);xz=lambda p,q:(p*c0-q*s0,p*s0+q*c0)
def rect(h):
    c,s=math.cos(h[2]),math.sin(h[2]);a,b,u0,v0=(h[5]/2,h[6]/2,0,h[7]) if not h[3] else (h[3]/2,h[4]/2,0,0)
    return shapely.Polygon([(h[0]+c*u-s*v,h[1]+s*u+c*v) for u,v in((u0-a,v0-b),(u0+a,v0-b),(u0+a,v0+b),(u0-a,v0+b))])
new=[]
def lots(L,q0,q1,dep,north,like):
    for k,(a,b) in enumerate(zip(L,L[1:])):
        x,z=xz((a+b)/2,(q0+q1)/2);h=H[like[k%len(like)]];o=copy.deepcopy(h[15]);o['yh']=round(1.5+(len(new)*7%5)*.08,2);pd=q1-q0
        new.append([round(x,2),round(z,2),round(T+math.pi if north else T,4),round(b-a,2),round(pd,2),round(b-a-.1,2),dep,round(pd/2-1.2-dep/2,2),1,0,0,h[11] if h[11]<3 else 0,h[12],None,0,o])
lots([-133.4,-123.6,-113.8,-104],-529.3,-510.8,13.5,1,[1048,1043,1044]);lots([-130.4,-118.2,-106.1],-510.7,-491.2,15,0,[1043,1044])
def mid(p):return math.dist((sum(v[0] for v in p)/len(p),sum(v[1] for v in p)/len(p)),(-330.5,-394))
n0=len(J['bazaar']['can']);J['bazaar']['can']=[q for q in J['bazaar']['can'] if mid(q[1])>2];assert n0-len(J['bazaar']['can'])==1
live=[(i,rect(h)) for i,h in enumerate(H) if h and i not in D]+[(-1-i,rect(h)) for i,h in enumerate(A) if h]
E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
RD=shapely.STRtree([shapely.LineString(R[O[i]:O[i+1],:2]).buffer(e[4]+.3) for i,e in enumerate(E) if e[3]>1])
P=[rect(h) for h in new]
for k,p in enumerate(P):
    for i,q in live:
        if q.intersection(p).area>1:print('  new',k,'on',i,round(q.intersection(p).area,1))
    for j in RD.query(p):
        if RD.geometries[j].intersection(p).area>.2:print('  new',k,'in a street')
    for j in range(k):
        if P[j].intersection(p).area>1:print('  new',k,'on new',j)
U=shapely.unary_union([p.buffer(.8) for p in P]);inn=lambda x,z:U.contains(shapely.Point(x,z));B=J['bazaar'];L=C['trees'];t0=len(B['tr'])+len(L)//3
B['tr']=[t for t in B['tr'] if not inn(t[1],t[2])];C['trees']=[v for i in range(0,len(L),3) if not inn(L[i],L[i+1]) for v in L[i:i+3]]
G=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);bad=np.array([U.distance(shapely.Point(x/4,z/4))<.01 for x,z,_ in G]);G[~bad].tofile(W+'trees.bin')
A+=new;print('fix39: houses',len(new),'trees away',t0-len(B['tr'])-len(C['trees'])//3+int(bad.sum()))
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
