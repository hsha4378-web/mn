# Told by the owner of the game: the garden at code 335-389 had two fences, one inside the other; the inner one goes, one closed fence with its gate stays along the pavement.
#   fix24.py <map folder>       after fix23.py. Happens once (map.json city.fix24).
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json')
if C.get('fix24'):sys.exit('fix24 is already in the map')
C['fix24']=1
P=J['parks'][6];assert P[1][0]==[-265,-721.5]
Q=[[-266.1,-718.8],[-195.4,-750.3],[-188.0,-732.3],[-256.9,-703.6]]
P[1]=Q;a,b=Q[2],Q[3];g=P[2]['gate'];l=math.dist(a,b);t=((g[0]-a[0])*(b[0]-a[0])+(g[1]-a[1])*(b[1]-a[1]))/l**2
P[2]['gate']=[round(a[0]+(b[0]-a[0])*t,2),round(a[1]+(b[1]-a[1])*t,2)]
on=lambda p:min(abs((p[0]-u[0])*(v[1]-u[1])-(p[1]-u[1])*(v[0]-u[0]))/math.dist(u,v) for u,v in zip(Q,Q[1:]+Q[:1]))<.3 and -268<p[0]<-186 and -752<p[1]<-702
S=J['zip']['sc'];n=len(S);J['zip']['sc']=[s for s in S if not(s[0]=='pick' and on(s[4]) and on(s[5]))];n-=len(J['zip']['sc']);assert n==10,n
print('fix24: pieces of the second fence away',n,'gate',P[2]['gate'])
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
