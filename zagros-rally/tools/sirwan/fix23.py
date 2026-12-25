# Told by the owner of the game: in the quarter round code 361-346 the houses are larger and their yards smaller; beside each house runs only a narrow passage for its
# drain. And the house at the corner of that code, which had been cut in two, is there again as the street pictures show it: plastered yard wall, white gate, much green.
#   fix23.py <map folder>       after fix22.py. Happens once (map.json city.fix23).
import sys,json,math,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
if C.get('fix23'):sys.exit('fix23 is already in the map')
C['fix23']=1;D=set(J['drop'])
def rect(x,z,t,x0,x1,z0,z1):
    c,s=math.cos(t),math.sin(t);return shapely.Polygon([(x+c*u-s*v,z+s*u+c*v) for u,v in((x0,z0),(x1,z0),(x1,z1),(x0,z1))])
plot=lambda h:rect(*h[:3],-h[3]/2,h[3]/2,-h[4]/2,h[4]/2)
body=lambda h:rect(*h[:3],h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2)
# the corner house: its plot reaches the street again, as far as that of its neighbour 807
h,n=H[808],H[807];assert abs(h[0]+619.63)<.1 and abs(n[0]+616.45)<.1 and H[5581]
c,s=math.cos(h[2]),math.sin(h[2]);v=lambda p:-s*(p[0]-h[0])+c*(p[1]-h[1]);u=lambda p:c*(p[0]-h[0])+s*(p[1]-h[1])
f=v(n)+n[4]/2;d=f-h[4]/2;assert 5<d<12;h[0]=round(h[0]-s*d/2,2);h[1]=round(h[1]+c*d/2,2);h[4]=round(h[4]+d,2);h[7]=round(h[7]-d/2,2);H[5581]=None
h[15].update({'w':['p',[.60,.53,.42],.3],'s':['p',[.45,.42,.36],.4],'y':['p',[.44,.40,.33],.5],'yh':1.75,'g':[.72,.72,.69],'gk':1,'tw':1,'hc':[.42,.05,.05],'tr':0,'bo':1,'gs':1})
E=M['edges'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E])
RD=shapely.STRtree([shapely.LineString(R[O[i]:O[i+1],:2]).buffer(e[4]+.6) if e[3]>1 else shapely.Point(0,1e7) for i,e in enumerate(E)])
ok=lambda i:H[i] and i not in D and H[i][3]>0
PL=[plot(q) if ok(i) else shapely.Point(0,1e7) for i,q in enumerate(H)];PT=shapely.STRtree(PL)
FREE=[(i,rect(*q[:3],-q[5]/2+q[7]*0,q[5]/2,-q[6]/2,q[6]/2)) for i,q in enumerate(H) if q and i not in D and q[3]<=0];FT=shapely.STRtree([p for _,p in FREE])
hits=lambda P,i:sum(P.intersection(PL[j]).area for j in PT.query(P) if j!=i)+sum(P.intersection(FT.geometries[j]).area for j in FT.query(P))+sum(P.intersection(RD.geometries[j]).area for j in RD.query(P))
Q=shapely.Polygon([(-880,-560),(-690,-730),(-560,-700),(-455,-530),(-380,-370),(-560,-290),(-700,-330)]);A0=A1=0;k=0;BD=[]
for i,h in enumerate(H):
    if not ok(i) or h[9]!=0 or not Q.contains(shapely.Point(h[0],h[1])):continue
    while len(h)<11:h.append(0)
    pw,pd=h[3],h[4];old=h[:];x0,x1,z0,z1=h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2
    if pw>24 or pd>34 or pw<6.5:continue
    # the passage stays on the side where there is more room already
    side=.95 if pw>8 else .7;a,b=(side,.13) if x0+pw/2>pw/2-x1 else (.13,side)
    yard=min(3.7,max(2.7,pd*.2)) if pd>10.5 else max(1.6,pd*.17)
    n0,n1,m0,m1=min(x0,-pw/2+a),max(x1,pw/2-b),min(z0,-pd/2+.13),max(z1,pd/2-yard)
    if pw>17:n0,n1=max(n0,min(x0,(x0+x1)/2-8)),min(n1,max(x1,(x0+x1)/2+8))
    h[5],h[6],h[7],h[10]=round(n1-n0,2),round(m1-m0,2),round((m0+m1)/2,2),round((n0+n1)/2,2)
    if hits(body(h),i)>max(.6,hits(body(old),i)+.3):h[:]=old;continue
    A0+=old[5]*old[6];A1+=h[5]*h[6];k+=1;BD.append(body(h))
BT=shapely.STRtree([b.buffer(.5) for b in BD]);inn=lambda x,z:len(BT.query(shapely.Point(x,z),predicate='intersects'))>0
B=J['bazaar'];t0=len(B['tr']);B['tr']=[t for t in B['tr'] if not inn(t[1],t[2])]
T=C['trees'];n=[T[j:j+3] for j in range(0,len(T),3)];m=[t for t in n if not inn(t[0],t[1])];C['trees']=[v for t in m for v in t]
print('fix23: houses',k,'area %.0f to %.0f m2 each'%(A0/k,A1/k),'trees away',t0-len(B['tr'])+len(n)-len(m),'corner plot',H[808][:11])
# the side street next to the corner house is asphalt, as the street pictures show
sf=list(C['sf'])
for i,e in enumerate(E):
    r=R[O[i]:O[i+1],:2]
    if e[3]>1 and np.hypot(*(r[0]-(-643,-484))).min()+np.hypot(*(r[-1]-(-602,-515))).min()<12 or e[3]>1 and np.hypot(*(r[-1]-(-643,-484))).min()+np.hypot(*(r[0]-(-602,-515))).min()<12:
        print('asphalt',i,''.join(sf[O[i]:O[i+1]]))
        for q in range(O[i],O[i+1]):sf[q]='1'
C['sf']=''.join(sf)
# trees that hang over the wall of the corner house
h=H[808];c,s=math.cos(h[2]),math.sin(h[2])
for a,k,z in((-3.6,'oak',.62),(-.6,'oak',.7)):
    y=h[4]/2-1.5;B['tr'].append([k,round(h[0]+c*a-s*y,2),round(h[1]+s*a+c*y,2),z])
sc=[s for s in J['zip']['sc'] if isinstance(s[1],(int,float)) and inn(s[1],s[2])];print('things now inside a house',[(s[0],s[1],s[2]) for s in sc][:20],len(sc))
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
