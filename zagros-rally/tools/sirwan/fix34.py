# The owner of the game found houses missing opposite the mosque Salahaddin and asked for all of Sirwan to be looked over again. Every roof of the satellite picture that no house
# covers was looked at by eye: the real houses among them are SEEN. On the paved alley opposite the mosque the picture (April 2025) still shows grass where the owner
# knows houses: there the free plots get a house in line with their row (ROWS); how those look is a guess. Three houses were drawn much smaller than their roofs (WIDER).
#   fix34.py <map folder>       after fix33.py, before housenos.py. Happens once (map.json city.fix34).
import sys,json,math,copy,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');J=rd('places.json');H=rd('houses.json');C=M['city']
if C.get('fix34'):sys.exit('fix34 is already in the map')
C['fix34']=1;A=J['add'];D=set(J['drop']);T=-.4846;c0,s0=math.cos(T),math.sin(T);xz=lambda p,q:(p*c0-q*s0,p*s0+q*c0)
def rect(h,house=False):
    c,s=math.cos(h[2]),math.sin(h[2]);a,b,u0,v0=(h[5]/2,h[6]/2,h[10],h[7]) if house or not h[3] else (h[3]/2,h[4]/2,0,0)
    return shapely.Polygon([(h[0]+c*u-s*v,h[1]+s*u+c*v) for u,v in((u0-a,v0-b),(u0+a,v0-b),(u0+a,v0+b),(u0-a,v0+b))])
E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
RD=shapely.STRtree([shapely.LineString(R[O[i]:O[i+1],:2]).buffer(e[4]+.3) for i,e in enumerate(E) if e[3]>1])
LOOK=[2087,2088,2094,2206,2207,2219,2222,2224,2204];new=[]
def put(x,z,yaw,pw,pd,w,d,dz,dx=0):
    k=len(new);s=H[LOOK[(k*5+k//9)%9]];o=copy.deepcopy(s[15]);o['yh']=round(1.5+(k*7%5)*.08,2)
    new.append([round(x,2),round(z,2),round(yaw,4),round(pw,2),round(pd,2),round(w,2),round(d,2),round(dz,2),1,0,round(dx,2),s[11] if s[11]<3 else 0,s[12],None,0,o])
# a plot loses ground at its back (its house and its front stay)
def back(i,by):h=H[i];c,s=math.cos(h[2]),math.sin(h[2]);h[4]=round(h[4]-by,2);h[0]=round(h[0]-s*by/2,2);h[1]=round(h[1]+c*by/2,2);h[7]=round(h[7]-by/2,2);assert h[7]-h[6]/2>=-h[4]/2-.35,(i,h[4],h[6],h[7])
qb=lambda i:max(-x*s0+z*c0 for x,z in rect(H[i]).exterior.coords);qt=lambda i:min(-x*s0+z*c0 for x,z in rect(H[i]).exterior.coords)
def lots(L,q0,q1,f0,dep,north):
    """plots side by side from p to p; q0..q1; the house begins f0 behind the front"""
    for a,b in zip(L,L[1:]):
        x,z=xz((a+b)/2,(q0+q1)/2);pd=q1-q0;put(x,z,T+math.pi if north else T,b-a,pd,b-a-.1,dep,pd/2-f0-dep/2)
# ROWS. Between the alley of the mosque and the paved one: the back gardens end in the middle of the block
for i,q in((5811,336.4),(2209,336.4),(5600,336.0)):back(i,q-qt(i))
for i in(2204,2205,2206,2207):back(i,qb(i)-337.2)
lots([226.6,238.2,249.6,261,272.8],318.8,335.8,4.5,11.4,1);lots([273.5,285,296.5,308,319],337.4,351.7,2.7,11,0)
# south of the paved alley
for i in(2221,2222):back(i,378.4-qt(i))
H[2220][3]=round(H[2220][3],2);lots([226.8,239.6,252.4,265],362.5,378.2,3.8,11.2,1);lots([226.8,240.7],378.6,394.2,3.4,11.4,0)
# the next alley
for i in(2193,2194):back(i,420.4-qt(i))
lots([243.6,254.6,265.6,276.7],403.5,420.0,5.2,11,1)
# SEEN: x, z, a neighbour that gives the direction, quarters round, width, depth of the house, room before and behind it
lots([226.6,240.5],253.6,267.2,3.4,8,0);back(5809,qb(5809)-253.2)
for x,z,n,k,w,d,f,b in((1099.2,-1073.7,3796,-1,9.2,10.2,.4,.5),(992.1,-845.3,51,0,7.6,7.8,.9,.4),(-142.3,-610.6,1414,0,7,12.6,.6,.3),(-327.9,-370.8,None,1.0821,11,12,2.6,7),(229.7,-203.8,1750,0,8.4,9,4,1),
  (15.2,65.7,366,0,7.6,7,2.2,.3),(-625.9,102.7,843,0,9.8,10.2,1.5,.4),(-562.6,206.6,508,0,6.2,10,2.8,.3),(-527.3,347.7,122,0,11.6,8,2.5,.3),(117.2,381.2,1823,0,10,8.6,3,.4),(386.2,442.7,2240,0,10,10,5,.6)):
    y=k if n is None else H[n][2]+k*math.pi/2;pd=f+d+b;m=(f-b)/2;put(x-math.sin(y)*m,z+math.cos(y)*m,y,w+.4,pd,w,d,-m)
# WIDER: the outline of the roof in the picture
for i,x,z,w,d in((1317,-108.3,147.7,13.4,10.4),(454,-42.8,-300.8,13,11.6)):
    h=H[i];c,s=math.cos(h[2]),math.sin(h[2]);X,Z=x-h[0],z-h[1];w,d=(w,d) if h[3]>=h[4] or i==454 else (d,w)
    a,b=c*X+s*Z,-s*X+c*Z;w=min(w,h[3]);d=min(d,h[4]);a=max(-h[3]/2+w/2,min(h[3]/2-w/2,a));b=max(-h[4]/2+d/2,min(h[4]/2-d/2,b));h[5],h[6],h[10],h[7]=[round(v,2) for v in(w,d,a,b)]
# nothing may stand on something else
live=[(i,rect(h)) for i,h in enumerate(H) if h and i not in D]+[(-1-i,rect(h)) for i,h in enumerate(A) if h]+[('place',shapely.Polygon(a['p']).buffer(0)) for q in J['places'] for a in q.get('parts',[]) if len(a['p'])>2]
tr=shapely.STRtree([p for _,p in live]);P=[rect(h) for h in new]
for k,p in enumerate(P):
    for j in tr.query(p):
        a=live[j][1].intersection(p).area
        if a>1:print('  new',k,[round(v) for v in new[k][:2]],'on',live[j][0],round(a,1))
    for j in RD.query(p):
        a=RD.geometries[j].intersection(p).area
        if a>.2:print('  new',k,[round(v) for v in new[k][:2]],'in a street',round(a,1))
    for j in range(k):
        if P[j].intersection(p).area>1:print('  new',k,'on new',j)
U=shapely.unary_union([rect(h,True).buffer(1.2) for h in new]+[rect(H[i],True).buffer(1) for i in(1317,454)]+[p.exterior.buffer(.8) for p in P]);inn=lambda x,z:U.contains(shapely.Point(x,z));B=J['bazaar']
n0=len(B['tr']),len(C['trees'])//3;B['tr']=[t for t in B['tr'] if not inn(t[1],t[2])];L=C['trees'];C['trees']=[v for i in range(0,len(L),3) if not inn(L[i],L[i+1]) for v in L[i:i+3]]
G=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);bad=np.array([U.distance(shapely.Point(x/4,z/4))<.01 for x,z,_ in G]);G[~bad].tofile(W+'trees.bin')
A+=new;print('fix34: houses',len(new),'trees away',n0[0]-len(B['tr']),n0[1]-len(C['trees'])//3,int(bad.sum()),'numbers of the list',len(A)-len(new),'to',len(A)-1)
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
