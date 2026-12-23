# Every house of Sirwan has a yard: from the street comes a pavement of 1 to 1.5 m, then the wall of the yard, then the house. Last step after yards.py and places.py:
# walls are drawn forward to the pavement where the ground before them is free, and every house that still stands without a wall gets one, in the town as in the
# villages and orchards around it. Which side is walled how far is measured from what really stands there (streets, houses, neighbours); the wall itself is an assumption.
#   python3 plots.py <map folder>        works once on a map ("plots" is noted in map.json)
import sys,os,json,math,time,numpy as np,shapely
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)));from rects import quad,own,ar,shrink
W=sys.argv[1].rstrip('/');t0=time.time();H=json.load(open(W+'/houses.json'));J=json.load(open(W+'/places.json'));M=json.load(open(W+'/map.json'));R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4)
if M['city'].get('plots'):sys.exit('done already')
walk=lambda hw,one:2.3 if hw>3.9 or one else 1.25 if hw>2.7 else .5
OB=[]                                            # everything that belongs to somebody else: public buildings and grounds, bazaar, parks, pitches
def poly(p):
    if isinstance(p,dict):
        for v in p.values():poly(v)
    elif isinstance(p,list):
        if len(p)>2 and all(isinstance(q,list) and len(q)==2 and all(isinstance(c,(int,float)) for c in q) for q in p):
            q=shapely.Polygon(p).buffer(.25)
            if 1<q.area<40000:OB.append(q)
        else:
            for v in p:poly(v)
poly({k:v for k,v in J.items() if k!='add'});poly(M['city']['parks']);poly(M['city']['pitch'])
for p in M['city']['parking']:OB.append(shapely.Point(p[1],p[2]).buffer(17))
OB+=[quad(*h[:3],own(h)).buffer(.2) for h in J['add'] if h];OB=[p for p in OB if p.is_valid]
o=0;RD=[]
for a,b,k,n,hw,one in M['edges']:
    r=R[o:o+n,:2].astype(float);o+=n
    if n>1:RD.append(shapely.LineString(r).buffer(hw+walk(hw,one),cap_style='flat'))
TR=shapely.STRtree(RD);TO=shapely.STRtree(OB);drop=set(J['drop']);H=[None if i in drop else h for i,h in enumerate(H)];HS=json.load(open(W+'/houses.json'));B=[quad(*h[:3],own(h)) if h else shapely.Point(0,0) for h in H];TB=shapely.STRtree(B)
S={i:[-h[3]/2,h[3]/2,-h[4]/2,h[4]/2] for i,h in enumerate(H) if h and h[3]>0};old=set(S);town=lambda h:-1000<h[0]<1100 and -1300<h[1]<1500
taken=lambda i:any(OB[j].intersection(B[i]).area>.3*B[i].area for j in TO.query(B[i]))
new=[i for i,h in enumerate(H) if h and h[3]<=0 and h[9]==0 and h[5]*h[6]>20 and min(h[5],h[6])>3 and not taken(i)]
for i in new:S[i]=own(H[i])
P={i:quad(*H[i][:3],S[i]) for i in S};CE={}
def cells(p):
    a,b,c,d=p.bounds;return[(i,j) for i in range(int(a//24),int(c//24)+1) for j in range(int(b//24),int(d//24)+1)]
for i in P:
    for c in cells(P[i]):CE.setdefault(c,set()).add(i)
def free(i,e,far):
    """how far side e can move out before it meets a street (kind 1) or somebody else (kind 2)"""
    s=list(S[i]);lo=e in(0,2)
    if lo:s[e+1]=s[e]-.02;s[e]-=far
    else:s[e-1]=s[e]+.02;s[e]+=far
    a,b=(2,3) if e<2 else (0,1);s[a]+=.15;s[b]-=.15
    if s[b]-s[a]<1:return 0,2
    q=quad(*H[i][:3],s);x,z,t=H[i][:3];c,k=math.cos(t),math.sin(t);n=(c,k) if e<2 else (-k,c);b0=S[i][e];r=far;kind=0
    def hit(p,kd):
        nonlocal r,kind
        g=p.intersection(q)
        if g.is_empty or g.area<.05:return
        v=[]
        for u in(g.geoms if hasattr(g,'geoms') else [g]):
            if u.geom_type=='Polygon' and u.area>.05:v+=[(m[0]-x)*n[0]+(m[1]-z)*n[1] for m in u.exterior.coords]
        if v:
            d=max(0,min(b0-max(v) if lo else min(v)-b0,far))
            if d<r:r=d;kind=kd
    for j in TR.query(q):hit(RD[j],1)
    for j in TO.query(q):hit(OB[j],2)
    for j in TB.query(q):
        if j!=i:hit(B[j],2 if j in S else 3)
    for j in {j for c in cells(q) for j in CE.get(c,())}:
        if j!=i:hit(P[j],2)
    return r,kind
def move(i,e,d):
    if d<.12:return
    S[i][e]+=-d if e in(0,2) else d;P[i]=quad(*H[i][:3],S[i])
    for c in cells(P[i]):CE.setdefault(c,set()).add(i)
fwd=0;turned=0
for i in new:                                     # the front looks at the street that is nearest with nothing between
    h=H[i];d=[]
    for e in(3,0,2,1):r,k=free(i,e,16);d.append(r if k==1 else 40-r)
    k=int(np.argmin(d))
    if k and d[k]<d[0]-1.5:
        t=h[2]+k*math.pi/2;x=h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10];z=h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10];h[0],h[1],h[2],h[7],h[10]=round(x,2),round(z,2),round((t+math.pi)%(2*math.pi)-math.pi,3),0,0;turned+=1
        if k%2:h[5],h[6]=h[6],h[5]
        S[i]=own(h);P[i]=quad(*h[:3],S[i])
# walls that stand on the pavement go back a little, as far as the house allows
back=0
for i in old:
    h=H[i];q=own(h)
    for e in range(4):
        s=list(S[i]);room=abs(q[e]-s[e]);m=min(room,1.1)
        if m<.15:continue
        a=list(s)
        if e in(0,2):a[e+1]=s[e]+m
        else:a[e-1]=s[e]-m
        p=quad(*h[:3],a);u=[RD[j].intersection(p) for j in TR.query(p)];u=[g for g in u if g.area>.06*(p.area/m)]
        if not u:continue
        L=p.area/m;d=min(m,max(g.area for g in u)/L+.02);S[i][e]+=d if e in(0,2) else -d;back+=1
    P[i]=quad(*h[:3],S[i])
order=sorted(S,key=lambda i:(i in new,-ar(own(H[i]))))
for i in order:                                   # forward to the pavement
    h=H[i]
    if h[9]!=0 or i in old and ar(S[i])>560:continue
    r,k=free(i,3,15 if town(h) else 12);f=S[i][3]-own(h)[3]
    if k==1:d=r
    elif k==0:d=max(0,(6 if town(h) else 7)-f) if i in new else 0
    else:d=(min(r*(.5 if i in new else 1),5) if r<9 else max(0,5-f))
    if d>.12:fwd+=1;move(i,3,d)
def grow(i,part):
    h=H[i];q=own(h);f=S[i][3]-q[3]
    for e in(2,0,1):
        g=abs(S[i][e]-q[e]);want=(5.5 if f<2.6 else 3.) if e==2 else (3.6 if f<2.6 else 2.2)
        if i in old:want=0
        r,k=free(i,e,8 if e<2 else 9);
        if k==1:d=r if r<6.5 else max(0,want-g)      # a side street: the wall goes along it
        elif k==2 and r<=4.4:d=r*(part if i in new else 1)
        elif k==3:d=max(0,min(want-g,r-.6))
        else:d=min(r,max(0,want-g))
        if ar(S[i])>620:d=0
        move(i,e,d)
for part in(.5,1):
    for i in order:
        if H[i][9]==0 and (i in new or ar(S[i])<420):grow(i,part)
for i in new:                                     # no wall across a street or through a neighbour's yard
    ob=[RD[j] for j in TR.query(P[i])]+[P[j] for j in {j for c in cells(P[i]) for j in CE.get(c,())} if j!=i and P[j].intersection(P[i]).area>.3]
    if sum(o.intersection(P[i]).area for o in ob)>.5:S[i],_=shrink(H[i][:3],S[i],ob,own(H[i]),.4,.3);P[i]=quad(*H[i][:3],S[i])
none=[];kept=0;cut=0
for i in list(S):
    h=H[i];q=own(h);s=S[i]
    if i in new and (max(q[0]-s[0],s[1]-q[1],q[2]-s[2],s[3]-q[3])<1.2 or ar(s)-ar(q)<8):
        if h[6]>=8.6 and free(i,3,2)[0]>.3 or h[6]>=11.5:h[6]=round(h[6]-3.1,2);h[7]=round(h[7]-1.55,2);cut+=1      # roof and yard could not be told apart here: a small yard in front
        else:none.append((round(h[0]),round(h[1])));continue
    c,k=math.cos(h[2]),math.sin(h[2]);u,v=(s[0]+s[1])/2,(s[2]+s[3])/2;h[0],h[1]=round(h[0]+c*u-k*v,2),round(h[1]+k*u+c*v,2);h[3],h[4]=round(s[1]-s[0],2),round(s[3]-s[2],2);h[7],h[10]=round(h[7]-v,2),round(h[10]-u,2);kept+=i in new
M['city']['plots']=1;H=[h or HS[i] for i,h in enumerate(H)];json.dump(H,open(W+'/houses.json','w'),separators=(',',':'),ensure_ascii=False);json.dump(M,open(W+'/map.json','w'),separators=(',',':'),ensure_ascii=False)
Q=[quad(*H[i][:3],[-H[i][3]/2,H[i][3]/2,-H[i][4]/2,H[i][4]/2]) for i in range(len(H)) if i not in drop and H[i] and H[i][3]>0];T=shapely.STRtree(Q);ov=sum(1 for a,p in enumerate(Q) for b in T.query(p) if b>a and Q[b].intersection(p).area>1.5)
print('new yards',kept,'of',len(new),'turned',turned,'drawn forward',fwd,'back off the pavement',back,'cut out of the roof',cut,'no room for one',len(none),none[:12],'overlapping pairs',ov,[(round(Q[a].centroid.x),round(Q[a].centroid.y)) for a,p in enumerate(Q) if any(b>a and Q[b].intersection(p).area>4 for b in T.query(p))][:12],'seconds',round(time.time()-t0))
