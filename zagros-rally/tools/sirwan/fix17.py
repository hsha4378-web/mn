# The hall of martyr Haji Ali: the building itself with its small yard towards the street, as the street pictures show it; the empty plot beside it is open again.
#   fix17.py <map folder>       after fix16.py. Happens once (map.json city.fix17).
import sys,json,math,shapely
from shapely.geometry import Point,Polygon
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json')
if C.get('fix17'):sys.exit('fix17 is already in the map')
i,=[i for i,q in enumerate(J['places']) if q['name']=='هۆڵی شەهید حاجی عەلی' and q['k']=='place'];old=J['places'][i]
plot=Polygon(old['wall'])
S=(-163.4,-247.7);d=(-.468,-.884);n=(-.884,.468)       # south corner of the yard at the street; along the front, into the plot
at=lambda u,v:[round(S[0]+d[0]*u+n[0]*v,2),round(S[1]+d[1]*u+n[1]*v,2)]
WL=['p',[.30,.255,.20],.5]
J['places'][i]=dict(k='place',name=old['name'],at=at(8,18),wh=1.55,sb=1,gw=2.7,gc=[.075,.035,.02],
  parts=[dict(p=[at(0,8.2),at(16.3,8.2),at(16.3,32.5),at(0,32.5)],h=4.9,s='n',r=0,dp=at(3.6,8.2))],
  wall=[at(0,0),at(16.3,0),at(16.3,32.8),at(-.3,32.8),at(-.3,8),at(0,7.9)],gate=[at(3.6,0)],awn=[[at(3.6,.35),at(3.6,8.1),3.6,2.65]],
  court=[],pave=[dict(p=[at(.2,.2),at(16.1,.2),at(16.1,8.1),at(.2,8.1)],k='c')],road=at(3.6,-6),col=dict(w=WL,y=WL,t=[.33,.29,.24]))
yard=Polygon(J['places'][i]['wall']).buffer(.4);t=C['trees'];keep=[];gone=0
for k in range(0,len(t),3):
    p=Point(t[k],t[k+1])
    if yard.contains(p) or plot.contains(p):gone+=1
    else:keep+=t[k:k+3]
C['trees']=keep;J['bazaar']['tr'].append(['oak',*at(7.6,-2),.55])       # the tree on the pavement before the yard
C['fix17']=1
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False)
print('trees taken away',gone,'hall',at(0,8.2),at(16.3,32.5))
