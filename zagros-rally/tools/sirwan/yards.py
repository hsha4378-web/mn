# The walls around the yards. After fit.py has moved the outlines of the houses, the yards have to follow: a wall never runs through a house, a yard holds its own house, and
# houses that stood without a wall get one where there is room between them, the street and the neighbours. Where the sun shows a wall (lit on one side, its shadow on the
# other), the wall goes there; along a street it stands at the edge of the street.
#   python3 yards.py <img.npy: 0.4 m per pixel, first pixel at x -1000, z -1300> <map folder>        after fit.py
import sys,os,json,math,time,numpy as np,shapely
from scipy import ndimage as ni
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)));from rects import quad,own,ar,over,shrink
W=sys.argv[2].rstrip('/');X0,Z0,ST=-1000,-1300,.4;t0=time.time();H=json.load(open(W+'/houses.json'));J=json.load(open(W+'/places.json'));M=json.load(open(W+'/map.json'));R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4)
if not M['city'].get('fit'):sys.exit('run fit.py first')
I=np.load(sys.argv[1],mmap_mode='r').astype('f4');g=I.mean(2);ref=ni.percentile_filter(g[::5,::5],70,size=15);REL=ni.gaussian_filter(g/ni.zoom(ref,(g.shape[0]/ref.shape[0],g.shape[1]/ref.shape[1]),order=1),.5);a=math.radians(311.5);SH=(math.sin(a),-math.cos(a))
# gone: houses that places took over (places.py sorts that out once more, by position)
OTH=[shapely.Polygon(q['p']).buffer(.05) for p in J['places'] for q in p['parts'] if q['s'] not in 'ct']+[shapely.Polygon(p['wall']).buffer(.1) for p in J['places'] if p.get('wall') and len(p['wall'])>2]+[quad(*h[:3],own(h)) for h in J['add']];OTH=[p if p.is_valid else p.buffer(0) for p in OTH];TO=shapely.STRtree(OTH)
B=[quad(*h[:3],own(h)) for h in H];dead={i for i in range(len(H)) if any(OTH[j].intersection(B[i]).area>.5*B[i].area for j in TO.query(B[i]))};side=lambda hw,one:2.3 if hw>3.9 or one else 1. if hw>2.7 else .35
RD=[];LS=[];o=0
for a,b,k,n,hw,one in M['edges']:
    r=R[o:o+n,:2].astype(float);o+=n
    if n>1:l=shapely.LineString(r);LS.append((l,hw,k));RD.append(l.buffer(hw+side(hw,one)-.05,cap_style='flat'))
TR=shapely.STRtree(RD);TL=shapely.STRtree([l[0] for l in LS]);TB=shapely.STRtree(B);Y={}
near=lambda p,i:[B[j] for j in TB.query(p) if j!=i and j not in dead]+[RD[j] for j in TR.query(p)]+[OTH[j] for j in TO.query(p)]
moved=0
for i,h in enumerate(H):
    if h[3]<=0 or i in dead or not(-995<h[0]<1095 and -1295<h[1]<1495):continue
    q=own(h);s=[-h[3]/2,h[3]/2,-h[4]/2,h[4]/2];n=[min(s[0],q[0]),max(s[1],q[1]),min(s[2],q[2]),max(s[3],q[3])];p=quad(*h[:3],n);n,k=shrink(h[:3],n,near(p,i),q);moved+=max(abs(a-b) for a,b in zip(n,s))>.25;Y[i]=n
def apart():
    """two yards must not lie over each other"""
    for _ in range(4):
        ids=list(Y);P=[quad(*H[i][:3],Y[i]) for i in ids];T=shapely.STRtree(P);c=0
        for a,i in enumerate(ids):
            ov=[P[b] for b in T.query(P[a]) if b!=a and P[b].intersection(P[a]).area>.4]
            if ov:Y[i],_=shrink(H[i][:3],Y[i],ov,own(H[i]),.3,.2);P[a]=quad(*H[i][:3],Y[i]);c+=1
        if not c:break
apart()
print('yards kept',len(Y),'walls moved',moved,'seconds',round(time.time()-t0),flush=True)
# ── houses without a wall ──
smp=lambda x,z:ni.map_coordinates(REL,[(z-Z0)/ST-.5,(x-X0)/ST-.5],order=1,mode='nearest')
def wall(i,s,e,far):
    """where between the house and far does a wall run along side e? distance and how clear it is"""
    x,z,t=H[i][:3];c,q=math.cos(t),math.sin(t);nu,nv=((-1,0),(1,0),(0,-1),(0,1))[e];n=(c*nu-q*nv,q*nu+c*nv);d=np.arange(.8,far+.01,.2);L=np.arange(.5,(s[3]-s[2] if e<2 else s[1]-s[0])-.4,.4);f=n[0]*SH[0]+n[1]*SH[1];w=2.2*abs(f)
    if len(d)<1 or len(L)<5:return None
    u,v=(np.full(len(L),s[e]),s[2]+L) if e<2 else (s[0]+L,np.full(len(L),s[e]));px,pz=x+c*u-q*v,z+q*u+c*v;D=np.arange(-3.4,far+3.6,.2);A=smp(px[:,None]+n[0]*D,pz[:,None]+n[1]*D);ix=lambda m:np.clip(np.round((m+3.4)/.2).astype(int),0,len(D)-1);r=[]
    for m in d:
        k=1 if f>0 else -1;lit=A[:,ix(m-k*np.array([.5,.7,.9]))].mean(1);dark=A[:,ix(m+k*np.linspace(.35,max(.6,w-.2),4))].mean(1);e_=lit-dark;r.append((np.median(e_),(e_>.05).mean()))
    r=np.array(r);j=int(np.argmax(r[:,0]*(r[:,1]>.6)));return d[j],r[j,0],r[j,1]
new=0;by=[0,0,0];ED=[]
loose=[i for i,h in enumerate(H) if h[3]<=0 and h[9]==0 and i not in dead and h[5]*h[6]>24 and min(h[5],h[6])>3.2 and -990<h[0]<1090 and -1290<h[1]<1490]
YP=[quad(*H[i][:3],Y[i]) for i in Y]
def road(i,s,e):
    """how far is it from side e to a street, with nothing between"""
    x,z,t=H[i][:3];n=list(s);n[e]+=(-14 if e in(0,2) else 14);n[e-1 if e in(1,3) else e+1]=s[e];p=quad(x,z,t,n);b=quad(x,z,t,s);r=min((RD[j].intersection(p).distance(b) for j in TR.query(p) if RD[j].intersects(p) and RD[j].intersection(p).area>1),default=99);w=min((q.intersection(p).distance(b) for q in near(p,i)[:0]+[B[j] for j in TB.query(p) if j!=i and j not in dead]+[OTH[j] for j in TO.query(p)] if q.intersection(p).area>.25*min(q.area,p.area)),default=99);return r if r<w else 99
turned=0
for i in loose:
    h=H[i];q=own(h);d=[road(i,q,e) for e in(3,0,2,1)];k=int(np.argmin(d))          # front, then turned by one, two, three quarters
    if k and d[k]<d[0]-1.5:
        t=h[2]+k*math.pi/2;x=h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10];z=h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10];h[0],h[1],h[2],h[7],h[10]=round(x,1),round(z,1),round((t+math.pi)%(2*math.pi)-math.pi,3),0,0;turned+=1
        if k%2:h[5],h[6]=h[6],h[5]
for i in sorted(loose,key=lambda i:-H[i][5]*H[i][6]):
    h=H[i];x,z,t=h[:3];q=own(h);s=list(q);p=quad(x,z,t,[q[0]-15,q[1]+15,q[2]-15,q[3]+15]);TY=shapely.STRtree(YP);ob=near(p,i)+[YP[j] for j in TY.query(p)];st=[RD[j] for j in TR.query(p)];goal=[0,0,0,0]
    for e in range(4):
        # room on this side, and what ends it
        far=0;hit=None
        while far<13:
            n=list(q);lo,hi=q[e]-far-.4 if e in(0,2) else q[e]+far,q[e]-far if e in(0,2) else q[e]+far+.4;n[e if e in(0,2) else e-1]=lo;n[e+1 if e in(0,2) else e]=hi;c=quad(x,z,t,n);b=[o for o in ob if o.intersection(c).area>.12*c.area]
            if b:hit=1 if any(o in st for o in b) else 2;break
            far+=.4
        w=wall(i,q,e,min(13,far+(.6 if hit else 0)))
        if w and w[1]>.17 and w[2]>.7 and (hit!=1 or far-w[0]<3 or w[1]>.26):goal[e]=min(w[0],far);by[0]+=1
        elif hit==1 and far<=9:goal[e]=far;by[1]+=1
        elif hit==2 and far<=6:goal[e]=far;by[2]+=1
    for _ in range(40):
        c=0
        for e in(3,2,0,1):
            g_=abs(s[e]-q[e])
            if g_>=goal[e]-.05:continue
            d=min(.4,goal[e]-g_);n=list(s);n[e]+=d*(-1 if e in(0,2) else 1);b=list(s);b[e if e in(0,2) else e-1]=min(s[e],n[e]);b[e+1 if e in(0,2) else e]=max(s[e],n[e]);r=quad(x,z,t,b)
            if sum(o.intersection(r).area for o in ob)>.15*r.area or ar(n)>620:goal[e]=g_;continue
            s=n;c=1
        if not c:break
    s,_=shrink(h[:3],s,ob,q,.4,.2)
    if ar(s)-ar(q)<9 or max(q[0]-s[0],s[1]-q[1],q[2]-s[2],s[3]-q[3])<1.4:continue
    Y[i]=s;YP.append(quad(x,z,t,s));new+=1;ED.append((round(x),round(z)))
apart()
for i,s in Y.items():
    h=H[i];c,q=math.cos(h[2]),math.sin(h[2]);u,v=(s[0]+s[1])/2,(s[2]+s[3])/2;h[0],h[1]=round(h[0]+c*u-q*v,2),round(h[1]+q*u+c*v,2);h[3],h[4]=round(s[1]-s[0],2),round(s[3]-s[2],2);h[7],h[10]=round(h[7]-v,2),round(h[10]-u,2)
json.dump(H,open(W+'/houses.json','w'),separators=(',',':'),ensure_ascii=False);print('houses without a wall',len(loose),'turned to a free street',turned,'new yards',new,'sides from a shadow, a street, a neighbour',by,'seconds',round(time.time()-t0));print(ED[:60])
