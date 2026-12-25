# Told by the owner of the game: the two buildings at code 376-374 and the house behind them are one large market, open 24 hours: مارکێتی محەممەد.
#   fix21.py <map folder>       after fix20.py. Happens once (map.json city.fix21).
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json')
if C.get('fix21'):sys.exit('fix21 is already in the map')
C['fix21']=1;A=J['add'];B=J['bazaar'];Y=-1.0821;s,c=math.sin(Y),math.cos(Y);w,d=16.8,19.4
# the middle of the front: between the outer corners of the two buildings
x,z=-329.35,-368.1
at=lambda u,v:[round(x+c*u+s*v,2),round(z-s*u+c*v,2)]
for i in(75,76):
    assert abs(A[i][0]+326)<2;A[i]=None;J['shops'].pop(str(-1-i),None)
if 973 not in J['drop']:J['drop'].append(973)
J['own'].append(['mart',x,z,Y,w,d,4.3])
inn=lambda p,m=1:(lambda u,v:abs(u)<w/2+m and -d-m<v<m)(c*(p[0]-x)-s*(p[1]-z),s*(p[0]-x)+c*(p[1]-z))
B['wl']=[q for q in B['wl'] if not(q[0]==[-335.41,-374.24])]
B['can']=[q for q in B['can'] if not inn([sum(p[0] for p in q[1])/4,sum(p[1] for p in q[1])/4],3)]
B['tr']=[t for t in B['tr'] if not inn(t[1:3],3)]
B['clear']+=[[at(-w/2-.8,5),at(w/2+.4,5),at(w/2+.4,-d-.8),at(-w/2-.8,-d-.8)]]
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix21: the market of Muhammad')
