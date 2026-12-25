# Told by the owner of the game: the houses of an alley stand in one row before the road, none further forward or back than its neighbour. The row of the owner's house (338-390, houses 1020 to 1023)
# is the pattern: it turns until it is parallel with its street, all yard walls stand on one line, all house fronts on a second one, all floors on one level. Behind, the garden walls follow the back street.
#   fix27.py <map folder>       after fix26.py. Happens once (map.json city.fix27).
import sys,json,math,numpy as np
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
if C.get('fix27'):sys.exit('fix27 is already in the map')
C['fix27']=1;R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4)
GATE,YARD,DEEP,BACK=4.6,6.2,13.4,4.5   # from the middle of the street to the yard wall, from there to the house, the house itself, back wall to the middle of the back street
def street(a,b,w=4):
    a,b=np.array(a),np.array(b);l=np.linalg.norm(b-a);d=(b-a)/l;q=R[:,:2]-a;u=q@d;k=(u>0)&(u<l)&(np.abs(q@[-d[1],d[0]])<w);P=R[k][:,:2];c=P.mean(0);t=np.linalg.svd(P-c)[2][0];return c,t*np.sign(t@d)
fc,ft=street((-261.4,-695.4),(-185.7,-726.9));bc,bt=street((-228.6,-655),(-154.3,-702.9))
I=(1020,1021,1022,1023);P=np.array([H[i][:2] for i in I]);old=H[1021][2]
# u to the right as seen from the street (towards house 1023), v from the houses to the street
eu=-ft;ev=np.array([-eu[1],eu[0]]);assert (fc-P.mean(0))@ev>0;ang=math.atan2(eu[1],eu[0])
wid=[H[i][3] for i in I];mid=float((P.mean(0)-fc)@eu);u=mid-sum(wid)/2;back=lambda u:(lambda n:float(((bc-fc-u*eu)@n)/(ev@n)))(np.array([-bt[1],bt[0]]))+BACK/abs(float(ev@[-bt[1],bt[0]]))
slope=(back(1)-back(0));T=[];own={o[4]:o for o in J['own'] if o[0]=='row'};O0={i:list(H[i]) for i in I};up=[]
for n,i in enumerate(I):
    h=H[i];uc=u+wid[n]/2;u+=wid[n];v1=-GATE;v0=back(uc);p=fc+uc*eu+(v0+v1)/2*ev;pd=v1-v0
    h[0],h[1]=round(float(p[0]),2),round(float(p[1]),2);h[2]=round(ang,4);h[4]=round(pd,2);h[6]=DEEP;h[7]=round(pd/2-YARD-DEEP/2,3);h[15]['bk']=round(slope,4)
    own[n][1:]=[h[0],h[1],round(-ang,4),n,h[3],h[4],h[5],h[6],h[7],h[10],round(slope,4)];T.append((uc,v0));print(i,'plot',h[3],h[4],'garden',round(-GATE-YARD-DEEP-v0,1))
# the flight of steps stays before the front of the yellow house
q=next(o for o in J['own'] if o[0]=='steps');h=H[1020];f=h[7]+h[6]/2+1.95;c,s=math.cos(ang),math.sin(ang);q[1:4]=[round(h[0]+c*3.306-s*f,2),round(h[1]+s*3.306+c*f,2),round(-ang,4)]
# what grows beside the row turns with it
m=P.mean(0);d=ang-old;d=(d+math.pi)%(2*math.pi)-math.pi;cd,sd=math.cos(d),math.sin(d);new=fc+mid*eu+float((np.array([O0[i][:2] for i in I]).mean(0)-fc)@ev)*ev
for o in J['own']:
    if o[0]=='bed' and abs(o[3]+2.6735)<.001 and math.hypot(o[1]+207,o[2]+694)<36:
        x,z=o[1]-m[0],o[2]-m[1];o[1:4]=[round(float(new[0]+cd*x-sd*z),2),round(float(new[1]+sd*x+cd*z),2),round(-ang,4)]
# the ground: level from end to end, one height for the houses, one for the gardens
A,B=[o for o in J['own'] if o[0]=='pad' and math.hypot(o[1]+205,o[2]+695)<15];
for o,a,b in((A,-GATE+1,-GATE-YARD-DEEP-1.1),(B,-GATE-YARD-DEEP-1.1,min(back(mid-19),back(mid+19)))):
    p=fc+mid*eu+(a+b)/2*ev;o[1:7]=[round(float(p[0]),2),round(float(p[1]),2),round(-ang,4),39,round(a-b,2),[o[6][0],0]]
print('turned by',round(math.degrees(d),2),'degrees, back wall slopes',round(slope,3))
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
