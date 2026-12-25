# The street of the owner of the game (code 338-390) after pictures of it: the houses 1020 to 1023 are drawn by js/spots.js 'row', the fence of the garden opposite gets flat red pickets,
# the long block wall behind them its white door.
#   fix25.py <map folder>       after fix24.py. Happens once (map.json city.fix25).
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
if C.get('fix25'):sys.exit('fix25 is already in the map')
C['fix25']=1
J['parks'][6][2]['pk']=1
for n,i in enumerate((1020,1021,1022,1023)):
    h=H[i];h[15]['x']=1;h[15]['yh']=(1.45,1.7,1.6,1.7)[n];J['own'].append(['row',h[0],h[1],round(-h[2],4),n,h[3],h[4],h[5],h[6],h[7],h[10]])
# the ground under the row follows the pavement before it
q=next(o for o in J['own'] if o[0]=='pad');q[4:6]=[44,38];q[6]=[32.27,.0165]
# the beds beside house 1023 lay half under it: out to the open plot, the one that is there already stays
h=H[1023];c,s=math.cos(h[2]),math.sin(h[2]);O=[]
for o in J['own']:
    if o[0]=='bed' and o[1:3]==[-217.99,-680.11]:continue
    if o[0]=='bed' and o[1:3] in([-226.33,-696.61],[-222.32,-688.22]):
        v=-(o[1]-h[0])*s+(o[2]-h[1])*c;u=h[3]/2+.5+o[4]/2;o[1:3]=[round(h[0]+c*u-s*v,2),round(h[1]+s*u+c*v,2)]
    O.append(o)
assert len(J['own'])-len(O)==1;J['own']=O
# the door stands on the side wall of house 1402, u to its right, v to its front
h=H[1402];c,s=math.cos(h[2]),math.sin(h[2]);u,v=h[3]/2-.12+.1,15.4
J['own'].append(['wdoor',round(h[0]+c*u-s*v,2),round(h[1]+s*u+c*v,2),round(math.atan2(c,s),4)])
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix25: four houses, one door',J['own'][-1])
