#!/usr/bin/env python3
"""The same alley, told by a resident: the row of sheds (fix40.py) runs from the main road only as far as code 3521-3720. From there on the
ground is empty, with one big old mulberry that throws its shade over it and over the alley.
C['pens'] becomes shorter; C['bigtree'] = [[x, z, turn, height, radius of the crown]] is what js/bigtree.js puts up."""
import json,math,sys,numpy as np
W=sys.argv[1].rstrip('/')+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));C=M['city']
if C.get('fix41'):sys.exit('fix41 is already in the map')
assert C.get('fix40'),'fix40 first'
C['fix41']=1
A,B=(-351.1,-579.7),(-424.3,-549.8);l=math.dist(A,B);d=((B[0]-A[0])/l,(B[1]-A[1])/l);n=(-d[1],d[0])
OFF,DEP,S1=5.1,12.5,74.5;P=lambda s,o:(A[0]+d[0]*s+n[0]*o,A[1]+d[1]*s+n[1]*o)
at=(3720-4096+.5,3521-4096+.5);S0=round((at[0]-A[0])*d[0]+(at[1]-A[1])*d[1],1)
c=P((S0+S1)/2,OFF);C['pens']=[[round(c[0],2),round(c[1],2),round(math.atan2(-n[0],-n[1]),4),round(S1-S0,1),DEP]]
t=P(10,11.5);H,R=9.2,9;C['bigtree']=[[round(t[0],2),round(t[1],2),.6,H,R]]
inn=lambda x,z:math.hypot(x-t[0],z-t[1])<R+2.5
b=J['bazaar'];L=C['trees'];t0=len(b['tr'])+len(L)//3
b['tr']=[q for q in b['tr'] if not inn(q[1],q[2])];C['trees']=[v for i in range(0,len(L),3) if not inn(L[i],L[i+1]) for v in L[i:i+3]]
T=np.fromfile(W+'trees.bin','<i2').reshape(-1,3);bad=np.array([inn(x/4,z/4) for x,z,_ in T]);T[~bad].tofile(W+'trees.bin')
print('fix41: row from',S0,C['pens'],'tree',C['bigtree'],'small trees away',t0-len(b['tr'])-len(C['trees'])//3+int(bad.sum()))
for f,v in(('map.json',M),('places.json',J)):json.dump(v,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
