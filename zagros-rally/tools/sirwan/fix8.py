# Fences and kerbs that reach into a road: where the main road leaves the town for Basharat and three more places.
#   fix8.py <map folder>       after fix7.py. Happens once (map.json city.fix8); restore the map before a second run.
import sys,json,math,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
if C.get('fix8'):sys.exit('fix8 is already in the map')
L=[shapely.LineString(R[O[i]:O[i+1],:2]) if e[3]>1 else shapely.Point(0,1e6) for i,e in enumerate(E)]
on=[l.buffer(e[4]-.1,cap_style='flat') for l,e in zip(L,E)];off=[l.buffer(e[4]+(1.6 if e[2]>1 else .4)) for l,e in zip(L,E)];T=shapely.STRtree(on);keep=[]
for q in J['zip']['sc']:
    if q[0] in('mesh','wire','pick','kb') and len(q)>5 and isinstance(q[4],list):
        l=shapely.LineString(q[4:6]);H=[i for i in T.query(l,predicate='intersects') if l.intersection(on[i]).length>.4]
        if H:
            if q[0]=='kb':print('gone',q);continue
            r=l
            for i in H:r=r.difference(off[i])
            r=max(getattr(r,'geoms',[r]),key=lambda g:g.length)
            if r.length<1:print('gone',q);continue
            a,b=[[round(v,1) for v in p] for p in(r.coords[0],r.coords[-1])];print('shorter',q[0],q[4:6],'->',a,b);q[4],q[5]=a,b;q[1],q[2]=round((a[0]+b[0])/2,2),round((a[1]+b[1])/2,2)
    keep.append(q)
J['zip']['sc']=keep;C['fix8']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J)
