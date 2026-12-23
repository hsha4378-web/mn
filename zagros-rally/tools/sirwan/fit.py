# Every house of the town compared with the satellite picture once more. The sides of a house move to where its roof really ends (the roof map says how likely each spot is
# roof, what the roof itself looks like says where it stops, parapets throw thin shadows across it), houses that are not there go out, roofs the list does not have come in.
#   python3 fit.py <img.npy: 0.4 m per pixel, first pixel at x -1000, z -1300> <map folder>      after city.py, tones.py and a first run of places.py; run tones.py,
#   heights.py and places.py again afterwards. The roof map comes from roofmap.py (roof.npy beside the picture). Only outlines are stored, nothing of the picture.
# roofs.json: 'false' middles of houses to take out, 'keep' middles of houses whose outline is right already, 'found' missing roofs (x, z, turn, width, depth).
import sys,os,json,math,time,numpy as np,shapely
from shapely import affinity
from scipy import ndimage as ni
from PIL import Image,ImageDraw
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)));import rects
W=sys.argv[2].rstrip('/');X0,Z0,ST=-1000,-1300,.4;t0=time.time()
H=json.load(open(W+'/houses.json'));J=json.load(open(W+'/places.json'));M=json.load(open(W+'/map.json'));Q=json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'roofs.json')));drop=set(J['drop'])
if M['city'].get('fit'):sys.exit('this map has been fitted already: build it again first')
for h in H:h[:]=(h+[0]*11)[:13] if len(h)<13 else h
mid=lambda h:(h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10],h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10])
MID=np.array([mid(h) for h in H])
def named(L,far):
    """the houses standing at these places"""
    r=set()
    for x,z in L:
        d=np.hypot(MID[:,0]-x,MID[:,1]-z);i=int(d.argmin())
        if d[i]<far:r.add(i)
        else:print('  no house at',x,z,'nearest',round(float(d[i]),1))
    return r
bad=named(Q['false'],3)-drop;keep=named(Q['keep'],3)
def turn(h,k):
    """another side becomes the front: k quarters round (+u becomes -v)"""
    h[2]=round((h[2]+k*math.pi/2+math.pi)%(2*math.pi)-math.pi,3);u,v=h[10],h[7];h[10],h[7]=[(u,v),(v,-u),(-u,-v),(-v,u)][k%4]
    if k%2:h[5],h[6],h[3],h[4]=h[6],h[5],h[4],h[3]
P=ni.zoom(np.load(os.path.join(os.path.dirname(os.path.abspath(sys.argv[1])),'roof.npy')),2,order=1);HH,WW=P.shape;I=np.load(sys.argv[1],mmap_mode='r').astype('f4')[:HH,:WW]
g=I.mean(2);ref=ni.percentile_filter(g[::5,::5],70,size=15);REL=ni.gaussian_filter(g/ni.zoom(ref,(HH/ref.shape[0],WW/ref.shape[1]),order=1)[:HH,:WW],.7)      # light against the brightest things around
RB=ni.gaussian_filter((I[...,0]-I[...,2])/np.maximum(g,30),.8);GR=ni.gaussian_filter((2*I[...,1]-I[...,0]-I[...,2])/np.maximum(g,30),.8);a=math.radians(311.5);SH=(math.sin(a),-math.cos(a))
# who owns which spot: -2 streets and places, i+1 house i
im=Image.new('I',(WW,HH),0);dr=ImageDraw.Draw(im);px=lambda p:[((x-X0)/ST-.5,(z-Z0)/ST-.5) for x,z in p]
R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4);o=0;RD=[]
for a,b,k,n,hw,one in M['edges']:
    r=R[o:o+n,:2].astype(float);o+=n
    if n>1:dr.line(px(r),fill=-2,width=max(1,int(round(2*(hw+.15)/ST))));RD.append(shapely.LineString(r).buffer(hw+.15,cap_style='flat'))
TR=shapely.STRtree(RD);n=0
for i,h in enumerate(H):
    # the street before this house was moved or taken away, another side has one now
    if h[9] or i in drop or not(-990<h[0]<1090 and -1290<h[1]<1490):continue
    b=[-h[3]/2,h[3]/2,-h[4]/2,h[4]/2] if h[3]>0 else rects.own(h);c,q=math.cos(h[2]),math.sin(h[2]);u,v=(b[0]+b[1])/2,(b[2]+b[3])/2;d=[]
    for a,e in((u,b[3]),(b[0],v),(u,b[2]),(b[1],v)):p=shapely.Point(h[0]+c*a-q*e,h[1]+q*a+c*e);d.append(min((RD[j].distance(p) for j in TR.query(p.buffer(40))),default=99))
    k=int(np.argmin(d))
    if k and d[0]-d[k]>3:turn(h,k);n+=1
print('turned to another street',n)
def poly(p,c):
    for q in getattr(p,'geoms',[p]):
        if q.geom_type=='Polygon' and not q.is_empty:dr.polygon(px(q.exterior.coords),fill=c)
def quad(x,z,t,u0,u1,v0,v1):c,s=math.cos(t),math.sin(t);return [(x+c*u-s*v,z+s*u+c*v) for u,v in((u0,v0),(u1,v0),(u1,v1),(u0,v1))]
OTH=[shapely.Polygon(q['p']).buffer(.2) for p in J['places'] for q in p['parts']]+[shapely.Polygon(quad(*h[:3],h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2)) for h in J['add']]
for p in OTH+[shapely.Polygon(q[1]).buffer(.1) for q in J['outer']['sheet']]:poly(p,-2)
ids=[i for i,h in enumerate(H) if h and i not in drop and i not in bad and -990<h[0]<1090 and -1290<h[1]<1490]
S={i:[H[i][10]-H[i][5]/2,H[i][10]+H[i][5]/2,H[i][7]-H[i][6]/2,H[i][7]+H[i][6]/2] for i in ids};FR={i:(H[i][0],H[i][1],math.cos(H[i][2]),math.sin(H[i][2])) for i in ids}
out=lambda i,s:quad(H[i][0],H[i][1],H[i][2],*s)
for i in ids:dr.polygon(px(out(i,S[i])),fill=i+1)
own=np.array(im);S0={i:list(s) for i,s in S.items()}
def paint(i,old,new):
    a=np.array(out(i,old)+out(i,new));x0,z0=np.floor((a.min(0)-[X0,Z0])/ST).astype(int)-2;x1,z1=np.ceil((a.max(0)-[X0,Z0])/ST).astype(int)+2;x0,z0=max(x0,0),max(z0,0);w=own[z0:z1,x0:x1];w[w==i+1]=0
    m=Image.new('1',(w.shape[1],w.shape[0]));ImageDraw.Draw(m).polygon([(x-x0,z-z0) for x,z in px(out(i,new))],fill=1);m=np.asarray(m);w[m&(w==0)]=i+1
def cell(x,z):return np.clip(((x-X0)/ST).astype(int),0,WW-1),np.clip(((z-Z0)/ST).astype(int),0,HH-1)
def strip(i,side,off,s=None):
    """a line off metres outside of a side: how much roof, and what is free or the house's own"""
    x,z,c,q=FR[i];s=s or S[i]
    if side<2:v=np.arange(s[2]+.2,s[3]-.1,.4);u=np.full(len(v),s[side]+(off if side else -off))
    else:u=np.arange(s[0]+.2,s[1]-.1,.4);v=np.full(len(u),s[side]+(off if side==3 else -off))
    X,Z=cell(x+c*u-q*v,z+q*u+c*v);w=own[Z,X];return P[Z,X],(w==0)|(w==i+1),X,Z
def look(i):
    """light and colour of this roof, and how much they vary"""
    x,z,c,q=FR[i];s=S0[i];mu,mv=min(1.2,(s[1]-s[0])*.18),min(1.2,(s[3]-s[2])*.18);u,v=np.meshgrid(np.arange(s[0]+mu,s[1]-mu+.01,.4),np.arange(s[2]+mv,s[3]-mv+.01,.4));X,Z=cell(x+c*u-q*v,z+q*u+c*v);l,b,p=REL[Z,X].ravel(),RB[Z,X].ravel(),P[Z,X].ravel()
    for k in(p>.5,None):
        k=l>.66 if k is None else k
        if k.sum()>8:l,b=l[k],b[k]
    ml,mb=np.median(l),np.median(b);return ml,mb,np.clip(2.5*np.median(abs(l-ml)),.10,.2),np.clip(2.96*np.median(abs(b-mb)),.07,.13)
LK={i:look(i) for i in ids}
def like(i,X,Z):ml,mb,tl,tb=LK[i];return (abs(REL[Z,X]-ml)<tl)&(abs(RB[Z,X]-mb)<tb)&(GR[Z,X]<.3)
def shady(i,side):x,z,c,q=FR[i];n=((-1,0),(1,0),(0,-1),(0,1))[side];return (c*n[0]-q*n[1])*SH[0]+(q*n[0]+c*n[1])*SH[1]
FC={i:[shady(i,k) for k in range(4)] for i in ids};rng=np.random.default_rng(5);span=lambda s,side:s[1]-s[0] if side<2 else s[3]-s[2]
for it in range(26):
    n=0
    for i in rng.permutation(ids):
        if i in keep:continue
        s=S[i]
        for side in range(4):
            sg=1 if side in(1,3) else -1;p,f,X,Z=strip(i,side,.25);grow=sg*(s[side]-S0[i][side])
            if len(p)>4 and f.mean()>.86 and np.where(f,p,0).mean()>.56 and (p>.5).mean()>.62 and grow<6.5 and span(s,side)<26:
                a=like(i,X,Z).mean();ok=a>=.6 or grow<.35 and (REL[Z,X]<.68).mean()<.5 or FC[i][side]>=.3 and grow<2.4 and (REL[Z,X]<.7).mean()<.35
                if not ok and a>.2:p2,f2,X2,Z2=strip(i,side,.85);ok=f2.mean()>.86 and p2.mean()>.6 and like(i,X2,Z2).mean()>=.7          # over the thin shadow of a parapet
                if ok:old=list(s);s[side]+=sg*.3;paint(i,old,s);n+=1;continue
            p,f,X,Z=strip(i,side,-.2)
            if len(p)>4 and (p.mean()<.40 or p.mean()<.6 and like(i,X,Z).mean()<.2) and grow>-5 and span(s,side)>3.4:old=list(s);s[side]-=sg*.3;paint(i,old,s);n+=1
    if n<30:break
D=np.array([[(-1 if k in(0,2) else 1)*(S[i][k]-S0[i][k]) for k in range(4)] for i in ids]);ar=lambda s:(s[1]-s[0])*(s[3]-s[2])
print('rounds',it+1,'sides moved out/in, share',(D>.2).mean().round(2),(D<-.2).mean().round(2),'area',round(sum(ar(S0[i]) for i in ids)),'to',round(sum(ar(S[i]) for i in ids)),'seconds',round(time.time()-t0))
# a side that went far over the shadow of a parapet has taken in another building: that part becomes a house of its own
cut=[]
for i in ids:
    for side in np.argsort(-D[ids.index(i)]):
        g_=D[ids.index(i)][side]
        if g_<3.3 or i in keep:break
        s=S[i];sg=1 if side in(1,3) else -1;d=np.arange(-1.6,g_-.1,.2);q=list(s);q[side]=S0[i][side];L=np.array([REL[Z,X].mean() if len(X) else 1 for _,_,X,Z in(strip(i,side,e,q) for e in d)]);k=[j for j in range(4,len(d)-14) if d[j]>-.9]
        if not k:continue
        j=min(k,key=lambda j:L[j]);c=min(np.median(L[max(0,j-6):j-1]),np.median(L[j+2:j+8]))-L[j]
        if c<.06 or g_-d[j]<3:continue
        n=list(s);n[side]=S0[i][side]+sg*d[j]+sg*.1;m=list(s);m[side-1 if side in(1,3) else side+1]=n[side]
        if ar(m)<15 or span(n,side)<3.4:continue
        S[i]=n;cut.append((i,m));break
print('split',len(cut),[tuple(round(v) for v in mid(H[i])) for i,_ in cut][:40])
new=[]
for i,m in cut:h=H[i];c=out(i,m);x,z=np.mean(c,0);new.append([x,z,h[2],m[1]-m[0],m[3]-m[2]])
for i in ids:
    s=S[i];h=H[i];h[5],h[6],h[10],h[7]=round(s[1]-s[0],2),round(s[3]-s[2],2),round((s[0]+s[1])/2,2),round((s[2]+s[3])/2,2)
lv=[i for i in range(len(H)) if i not in drop and i not in bad];fr=lambda i:H[i][:3];Z=[rects.quad(*fr(i),rects.own(H[i])) for i in lv];TZ=shapely.STRtree(Z);TO=shapely.STRtree(OTH);n=0
for pas in range(3):
    for a,i in enumerate(lv):
        if i not in S:continue
        s=rects.own(H[i]);near=[Z[b] for b in TZ.query(Z[a]) if b!=a];fix=[OTH[b] for b in TO.query(Z[a])]+[RD[b] for b in TR.query(Z[a])];k=rects.over(fr(i),s,near);f_=rects.over(fr(i),s,fix)
        if k<.25 and f_<.25:continue
        lim=[s[0]+min(1.2,(s[1]-s[0])*.2),s[1]-min(1.2,(s[1]-s[0])*.2),s[2]+min(1.2,(s[3]-s[2])*.2),s[3]-min(1.2,(s[3]-s[2])*.2)]
        if f_>=.25:w=s[1]-s[0],s[3]-s[2];lim=[s[0]+w[0]*.4,s[1]-w[0]*.4,s[2]+w[1]*.4,s[3]-w[1]*.4]
        s,_=rects.shrink(fr(i),s,near+fix,lim,max(.2,k*.5 if pas==0 else 0),.1);h=H[i];h[5],h[6],h[10],h[7]=round(s[1]-s[0],2),round(s[3]-s[2],2),round((s[0]+s[1])/2,2),round((s[2]+s[3])/2,2);Z[a]=rects.quad(*fr(i),s);n+=1
print('drawn apart',n)
live=[H[i] for i in lv];B=[shapely.Polygon(quad(*h[:3],h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2)) for h in live]+OTH+RD;T=shapely.STRtree(B);LS=[shapely.LineString(R[a:a+n,:2]) for a,n in zip(np.r_[0,np.cumsum([e[3] for e in M['edges']])[:-1]],[e[3] for e in M['edges']]) if n>1];TR=shapely.STRtree(LS)
def place(x,z,t,w,d,mine):
    """a missing roof: cut back where something else stands, front to the nearest street"""
    s=[-w/2,w/2,-d/2,d/2];G=[B[j] for j in T.query(shapely.Polygon(quad(x,z,t,*s)))]+mine
    for _ in range(40):
        a=shapely.Polygon(quad(x,z,t,*s));k=sum(q.intersection(a).area for q in G)
        if k<.4:break
        best=None
        for e in range(4):
            n=list(s);n[e]+=.25*(1 if e in(0,2) else -1);v=sum(q.intersection(shapely.Polygon(quad(x,z,t,*n))).area for q in G);v=(k-v)/max(.01,ar(s)-ar(n))
            if best is None or v>best[0]:best=(v,n)
        s=best[1]
        if min(s[1]-s[0],s[3]-s[2])<2.6:return None
    if ar(s)<max(9,.4*w*d):return None
    c=quad(x,z,t,*s);x,z=np.mean(c,0);w,d=s[1]-s[0],s[3]-s[2];l=LS[int(TR.nearest(shapely.Point(x,z)))];q=l.interpolate(l.project(shapely.Point(x,z)));k=max(range(4),key=lambda k:-(q.x-x)*math.sin(t+k*math.pi/2)+(q.y-z)*math.cos(t+k*math.pi/2))
    if k%2:w,d=d,w
    t=(t+k*math.pi/2+math.pi)%(2*math.pi)-math.pi;return [round(float(x),1),round(float(z),1),round(t,3),0,0,round(w,1),round(d,1),0,1,0,0,0,.72]
mine=[];got=[];no=[]
for x,z,t,w,d in new+Q['found']:
    h=place(x,z,t,w,d,mine)
    if h is None:no.append((round(x),round(z),round(w*d)));continue
    got.append(h);mine.append(shapely.Polygon(quad(*h[:3],-h[5]/2,h[5]/2,-h[6]/2,h[6]/2)))
print('new roofs',len(got),'no room for',no)
H=[h for i,h in enumerate(H) if i not in bad]+got
# trees that would stand in a roof
A=[shapely.Polygon(quad(*h[:3],h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2)).buffer(.7) for h in H];TA=shapely.STRtree(A);t=np.array(M['city']['trees'],float).reshape(-1,3);hit=np.unique(TA.query(shapely.points(t[:,:2]),predicate='within')[0]);t=np.delete(t,hit,0)
M['city']['trees']=[int(v) if v==int(v) else round(float(v),2) for v in t.ravel()];M['city']['fit']=1
json.dump(H,open(W+'/houses.json','w'),separators=(',',':'),ensure_ascii=False);json.dump(M,open(W+'/map.json','w'),separators=(',',':'),ensure_ascii=False)
print('taken out',len(bad),'houses now',len(H),'trees taken away',len(hit),'seconds',round(time.time()-t0))
