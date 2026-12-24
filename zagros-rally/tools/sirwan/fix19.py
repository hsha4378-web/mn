# Told by the owner of the game: Dr. Ata's pharmacy stands in the dirt lane (code 383-391) and looks towards Halabja; the lane is wide and empty; a tipper lorry fits through both new gates of the car park.
#   fix19.py <map folder>       after fix18.py. Happens once (map.json city.fix19).
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
if C.get('fix19'):sys.exit('fix19 is already in the map')
C['fix19']=1;A=J['add'];S=J['shops'];B=J['bazaar']
def at(h,a,b):c,s=math.cos(h[2]),math.sin(h[2]);return [round(h[0]+c*a-s*b,2),round(h[1]+s*a+c*b,2)]
# the lane as wide as on the satellite picture: the plots beside it give way (their side with negative u)
h=H[2564];h[0],h[1]=at(h,1.1,0);h[3]=6.04;h[5]=5.4;h[6]=7.6;h[7]=-.02;h[15]['tr']=0;h[15].pop('wc')
q=H[1355];q[0],q[1]=at(q,.45,0);q[3]=q[5]=15.2
# the pharmacy in the rear of that plot, open to the lane
k,s=next((k,s) for k,s in S.items() if s[0] and s[0]['n']=='دکتۆر عەتا');a=A[-1-int(k)];d=4.6;w=4.4;b=-6.2
x,z=at(h,-h[3]/2-.1+d/2,b);a[0],a[1],a[2],a[5],a[6]=x,z,round(h[2]+math.pi/2,4),w,d;a[14]['u'][0][0]=w;a[14].pop('sd');h[15]['ws']=[-1,b-w/2+.05,b+w/2-.05]
# gates for lorries
g=next(q for q in J['places'] if q['k']=='garage' and q['name']=='غەسلی جاف')
g['gate'][1][2]=5.2;g['gate'][2][2]=6.4
g['pave'][-1]['p']=[[-250.9,-231.1],[-240.7,-236.5],[-238.2,-231.9],[-248.4,-226.5]]
# the passage between the shops: a metre from each row
r=next(q for q in A if q and q[:2]==[-252.72,-243.01]);r[0],r[1]=at(r,-.5,0);r[5]-=1;r[14]['u'][-1][0]-=1
r=next(q for q in A if q and q[:2]==[-239.5,-218.15]);r[0],r[1]=at(r,.5,0);r[5]-=1;t=r[14];t['u'][0][0]-=1
for c in t['cp']:c[0]=round(max(0,c[0]-1),2);c[1]=round(c[1]-1,2)
for c in t['bb']:c[0]=round(c[0]-1,2)
# a tree stood where the pharmacy is
T=C['trees'];i=next(i for i in range(0,len(T),3) if T[i:i+2]==[-183,-268]);T[i:i+2]=[-214,-262]
# nothing stands before it, nor in the lane
B['clear']+=[[[-158,-260],[-163,-277],[-206,-255],[-201,-245],[-170,-260]],[[-263,-225],[-258,-215],[-237,-228],[-242,-239]]]
for t in B['tr']:
    if t[1:3]==[-256.74,-229.89]:t[1:3]=[-257.2,-230.7]
    if t[1:3]==[-254.37,-227.07]:t[1:3]=[-251.9,-222.4]
B['cars']=[c for c in B['cars'] if c[:2]!=[-258.13,-223.02]]
for c in B['pr']:
    if c[1:3]==[-255.78,-231.3]:c[1:3]=[-256.2,-232.1]
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix19: Ata, wide lane, gates for lorries')
