# A picture from the owner of the game: a house stood inside the market of Muhammad. fix34.py had taken the roof of the market (fix21.py) for a house that was missing.
#   fix37.py <map folder>       after fix36.py. Happens once (map.json city.fix37).
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');J=rd('places.json');N=rd('numbers.json');C=M['city']
if C.get('fix37'):sys.exit('fix37 is already in the map')
C['fix37']=1;i=next(i for i,h in enumerate(J['add']) if h and math.dist(h[:2],(-325.96,-371.83))<.1);J['add'][i]=None;N['a'][i]=0
for f,o in(('map.json',M),('places.json',J),('numbers.json',N)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix37: the house in the market is gone,',i)
