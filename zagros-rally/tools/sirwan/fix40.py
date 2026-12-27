#!/usr/bin/env python3
"""The alley at code 3530-3708 (told by a resident): houses only on the side towards Halabja; the other side is one unbroken row of
cattle sheds and coops from end to end. The houses there go, C['pens'] = [x, z, yaw, length, depth] is where js/pens.js builds the row
(x, z: middle of its front on the alley; the front looks along (sin yaw, cos yaw))."""
import json,math,sys,numpy as np,shapely
W=sys.argv[1].rstrip('/')+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));H=json.load(open(W+'houses.json'));C=M['city']
if C.get('fix40'):sys.exit('fix40 is already in the map')
C['fix40']=1
A,B=(-351.1,-579.7),(-424.3,-549.8);l=math.dist(A,B);d=((B[0]-A[0])/l,(B[1]-A[1])/l);n=(d[1]*-1,d[0]);assert n[1]<0
S0,S1,OFF,DEP=-3.5,74.5,5.1,12.5
P=lambda s,o:(A[0]+d[0]*s+n[0]*o,A[1]+d[1]*s+n[1]*o)
c=P((S0+S1)/2,OFF);C['pens']=[[round(c[0],2),round(c[1],2),round(math.atan2(-n[0],-n[1]),4),S1-S0,DEP]]
U=shapely.Polygon([P(S0,OFF),P(S1,OFF),P(S1,OFF+DEP),P(S0,OFF+DEP)])
R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);o=0
for i,e in enumerate(M['edges']):
    r=R[o:o+e[3],:2];o+=e[3]
    if e[3]>1:
        a=shapely.LineString(r).buffer(e[4]+.5).intersection(U).area
        if a>.1:print('  in street',i,round(a,1))
def rect(h):
    q,s=math.cos(h[2]),math.sin(h[2]);a,b,v0=(h[3]/2,h[4]/2,0) if h[3] else (h[5]/2,h[6]/2,h[7])
    return shapely.Polygon([(h[0]+q*u-s*v,h[1]+s*u+q*v) for u,v in((-a,v0-b),(a,v0-b),(a,v0+b),(-a,v0+b))])
away=[1153,1154,1155,1156,1157,5860]
for i,h in enumerate(H):
    if h and i not in J['drop'] and i not in away and rect(h).intersection(U).area>.5:print('  still on',i)
for h in J['add']:
    if h and rect(h).intersection(U).area>.5:print('  still on an added house')
J['drop']=sorted(set(J['drop'])|set(away))
G=shapely.unary_union([U.buffer(1)]+[rect(H[i]) for i in away]);n0=len(J['outer']['sheet']);J['outer']['sheet']=[q for q in J['outer']['sheet'] if not G.contains(shapely.Point(q[1][0]))]
Z=U.buffer(1.2);inn=lambda x,z:Z.contains(shapely.Point(x,z));b=J['bazaar'];L=C['trees'];t0=len(b['tr'])+len(L)//3
b['tr']=[t for t in b['tr'] if not inn(t[1],t[2])];C['trees']=[v for i in range(0,len(L),3) if not inn(L[i],L[i+1]) for v in L[i:i+3]]
T=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);bad=np.array([inn(x/4,z/4) for x,z,_ in T]);T[~bad].tofile(W+'trees.bin')
print('fix40: row',C['pens'],'sheets away',n0-len(J['outer']['sheet']),'trees away',t0-len(b['tr'])-len(C['trees'])//3+int(bad.sum()))
for f,v in(('map.json',M),('places.json',J)):json.dump(v,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
