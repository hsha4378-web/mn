#!/usr/bin/env python3
"""The centre of Halabja as the street pictures show it (read/*.txt): every shop at its place, with its trade, name, width and storeys; plots, car parks, carts.
  centre.py <index of the pictures: folder with */index.csv> <houses.json as join.py wrote it> [picture for checking]"""
import sys,os,json,math,csv,glob,numpy as np
from keepno import keep
HERE=os.path.dirname(os.path.abspath(__file__));sys.path.insert(0,HERE);import facades as FC
W=os.path.join(HERE,'../../app/src/main/assets/www/map/halabja/')
KX,KZ=90907,110850
def pictures(d):
    P={}
    for f in sorted(glob.glob(d+'/*/index.csv')):
        for r in csv.DictReader(open(f,encoding='utf-8-sig')):P[int(r['picture'][:4])]=((float(r['lon'])-45.94)*KX,(35.254-float(r['lat']))*KZ,float(r['heading_deg']))
    return P
def by(P,x,z,r):                                               # within r metres of where a picture was taken
    from scipy.spatial import cKDTree
    return cKDTree([p[:2] for p in P.values()]).query(np.c_[x,z])[0]<r
def rd(n,k):
    L=[]
    for l in open(HERE+'/read/'+n+'.txt',encoding='utf-8'):
        if l.strip() and l[0]!='#':q=l.split(None,k);q+=['-']*(k+1-len(q));q=[v.strip() for v in q];L.append(q)
    return L
def shops():
    L=[[int(a),b,int(c),int(d),t.split('+')[0],int((t+'+1').split('+')[1]),1 if o=='open' else 0,None if n=='-' else n] for a,b,c,d,t,o,n in rd('shops',6)]
    # a shop cut in two by the edge between the halves of a picture
    for h0,h1 in(('b','t'),('t','b')):
        for q in list(L):
            if q[1]!=h0 or q[3]<1490:continue
            r=next((r for r in L if r[0]==q[0] and r[1]==h1 and r[2]<=10 and r[4]==q[4] and r[6]==q[6] and(r[7]==q[7] or None in(r[7],q[7]))),None)
            if r and r is not q and q in L:q[3]=1500+r[3];q[7]=q[7] or r[7];L.remove(r)
    return [tuple(q) for q in L]
def load():
    M=json.load(open(W+'map.json'));R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);return M,R,FC.Net(M['edges'],R)
TR=dict(tool='ftool',paint='build',melon='veg',pet='market',sport='toy',car='caracc',cloth='women',office='estate',carwash='depot',laundry='tailor',gym='depot',clean='market')
def rnd(*a):                                                  # the same number every time
    h=2166136261
    for v in repr(a).encode():h=(h^v)*16777619&0xffffffff
    return ((h^h>>15)*2246822519&0xffffffff)/2**32
def pick(L,*a):return L[int(rnd(*a)*len(L))]
def rect(x,z,nx,nz,w,d):                                      # w along the front, d behind it; x, z = middle of the front
    from shapely.geometry import Polygon
    ux,uz=nz,-nx;return Polygon([(x+ux*a-nx*b,z+uz*a-nz*b) for a,b in((-w/2,0),(w/2,0),(w/2,d),(-w/2,d))])
def rows(F,P,SH):
    """the shops of one front, side by side: the better seen one keeps its place, what is left of the others fills the gaps"""
    L={};O=[]
    for k,u,v,q,j in P:L.setdefault(k,[]).append((u,v,q,j))
    for k,S in L.items():
        nm,a,b,n=F[k];l=math.dist(a,b);K=[]
        for u,v,q,j in sorted(S,key=lambda e:-e[2]*min(1,(e[1]-e[0])/2.4)):
            t,sto,op,name=SH[j][4:8];t=TR.get(t,t);same=[e for e in K if min(v,e[1])-max(u,e[0])>.45*min(v-u,e[1]-e[0])]
            if same and any(e[2]==t or name and e[5]==name for e in same):
                e=next(e for e in same if e[2]==t or e[5]==name)
                e[5]=e[5] or name;e[3]=max(e[3],sto);continue
            for e in K:
                if u<e[1] and v>e[0]:
                    if e[0]-u>v-e[1]:v=min(v,e[0])
                    else:u=max(u,e[1])
            if v-u>1.7:K.append([u,v,t,sto,op,name])
        K.sort();R=[];c=[]
        for e in K:
            if c:
                g=e[0]-c[-1][1]
                if g>4.6 or e[1]-c[0][0]>34:R.append(c);c=[]
                elif g>1.5:c.append([c[-1][1],e[0],'depot',min(c[-1][3],e[3]),0,None])
                if c and 0<e[0]-c[-1][1]<=1.5 or R and R[-1] and not c and 0<g<=1.5:
                    p=(c or R[-1])[-1];m=(p[1]+e[0])/2;p[1]=e[0]=m
            c.append(e)
        if c:R.append(c)
        for c in R:O.append((nm,a+(b-a)*(c[0][0]/l),a+(b-a)*(c[-1][1]/l),n,c,sum(e[5] is not None for e in c)+len(c)*(1.5 if nm in('bazaar','south','great mosque','boulevard','ring') else .3 if nm[:5]=='loose' else 1)))
    return O
WALL=[[.62,.55,.42],[.52,.50,.45],[.66,.62,.52],[.40,.40,.39],[.56,.47,.35],[.48,.46,.41]]
UPW=[[.50,.47,.40],[.44,.42,.38],[.54,.46,.34],[.40,.40,.40],[.52,.42,.30]]
def build(H,PIC,SH,net,F,P):
    from shapely.geometry import Polygon,Point
    from shapely.strtree import STRtree
    from shapely import affinity
    from outlines import PLACES,CARPARKS,PARKS
    HP=[];G=[]
    for h in H:
        c,s=math.cos(h[2]),math.sin(h[2]);W2,E=h[3]/2,h[4]/2;G.append(Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((-W2,-E),(W2,-E),(W2,E),(-W2,E))]))
        b0,b1,m=h[7]-h[6]/2,h[7]+h[6]/2,h[10];HP.append(Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((m-h[5]/2,b0),(m+h[5]/2,b0),(m+h[5]/2,b1),(m-h[5]/2,b1))]))
    T=STRtree(G);drop=set();new=[];taken=[(Polygon(a['p']),Polygon()) for q in PLACES for a in q['parts']]+[(Polygon(q['p']),Polygon()) for q in CARPARKS+PARKS]+[(Point(*t[:2]).buffer(5),Polygon()) for q in PLACES for t in q.get('wtank',[])]+[(stand(*t[:3]),Polygon()) for q in PLACES for t in q.get('tiers',[])]
    for t,_ in taken+[(Polygon(q['wall']),0) for q in PLACES if q.get('wall')]:
        for i in T.query(t):
            i=int(i)
            if HP[i].intersection(t).area>.12*HP[i].area or G[i].intersection(t).area>.3*G[i].area:drop.add(i)
    free=lambda q:bool(((np.hypot(net.R[None,:,0]-q[:,0:1],net.R[None,:,1]-q[:,1:2])-net.hw[None])>.3).all())
    near=by(PIC,net.R[:,0],net.R[:,1],130)
    class N2:R=net.R[near];hw=net.hw[near]
    free=lambda q:bool(((np.hypot(N2.R[None,:,0]-q[:,0:1],N2.R[None,:,1]-q[:,1:2])-N2.hw[None])>.3).all())
    def fits(m,nx,nz,w,D):
        Q=rect(*m,nx,nz,w,D);fr=rect(*(np.array(m)+np.array([nx,nz])*3),nx,nz,max(.4,w-.6),3);pts=np.array([(m[0]+nz*x-nx*y,m[1]-nx*x-nz*y) for x in np.linspace(-w/2,w/2,max(3,int(w/3))) for y in(D*.5,D)])
        return free(pts) and not any(Q.buffer(-.15).intersects(t) for t,_ in taken) and not any(fr.intersection(t).area>1.5 or Q.intersection(f).area>1.5 for t,f in taken)
    def parts():
        """a row is cut where a street or a better seen row stands in the way; a shop with a name moves a few metres before it is given up"""
        for nm,a,b,n,c,q in sorted(rows(F,P,SH),key=lambda e:-e[5]):
            e=(b-a)/(math.dist(a,b) or 1);o=c[0][0];nn=n/np.hypot(*n);run=[];out=[]
            for s_ in c:
                ok=fits(a+e*((s_[0]+s_[1])/2-o),*map(float,nn),s_[1]-s_[0],4)
                if not ok and run:out.append(run);run=[]
                if ok:run.append(s_)
                elif s_[5]:lone.append((nm,a+e*(s_[0]-o),a+e*(s_[1]-o),n,s_))
            if run:out.append(run)
            for r in out:yield nm,a+e*(r[0][0]-o),a+e*(r[-1][1]-o),n,r,q
        for nm,a,b,n,s_ in lone:
            e=(b-a)/math.dist(a,b);nn=n/np.hypot(*n);w=min(math.dist(a,b),4.2)
            for d in(0,1.5,-1.5,3,-3,4.5,-4.5,6,-6,8,-8,10,-10):
                m=(a+b)/2+e*d
                if fits(m,*map(float,nn),w,4):yield nm,m-e*w/2,m+e*w/2,n,[[0,w,*s_[2:]]],0;break
    def rest():
        w0=['market','depot','men','home','barber','elec','phone','shoe','pen','build','kids','sweet','tailor','fabric']
        for name,pts,Lf,Rt in FC.MAIN:
            w=FC.Way(net.path(pts))
            for a0,b0,o in Lf+Rt:
                for a,b,n in w.pieces(a0,b0,o):
                    l=math.dist(a,b);e=(b-a)/l;nn=n/np.hypot(*n);k=max(1,round(l/3.4));cw=l/k;run=[]
                    for i in range(k+1):
                        ok=i<k and fits(a+e*(i+.5)*cw,*map(float,nn),cw-.05,4)
                        if ok:run.append([i*cw,(i+1)*cw,pick(w0,name,round(a0),i,'k'),1,1 if rnd(name,round(a0),i,'o')<.45 else 0,None])
                        elif run:
                            if len(run)>1 or cw>2.6:yield name,a+e*run[0][0],a+e*run[-1][1],n,run,0
                            run=[]
    import itertools
    lone=[]
    for nm,a,b,n,c,q in itertools.chain(parts(),rest()):
        w=math.dist(a,b);m=(a+b)/2;nx,nz=float(n[0]),float(n[1]);l=math.hypot(nx,nz);nx/=l;nz/=l
        if w<1.8:continue
        front=rect(*(m+np.array([nx,nz])*3),nx,nz,w-.6,3)
        for D in(10,8.5,7.2,6,5,4):
            Q=rect(*m,nx,nz,w,D)
            if fits(m,nx,nz,w,D):break
        else:continue
        taken.append((Q,front));fl=float((b-a)@np.array([nz,-nx]))<0;U=c[::-1] if fl else c;u0=0;u=[];NM=[];ups=[]
        for i,(p,r,t,sto,op,name) in enumerate(U):
            ww=round(r-p,2);u.append([ww,t,op]+([999] if not op and(t=='depot' or rnd(nm,p,i)<.4) and not name else []));NM.append(dict(n=name,k=t) if name else None)
            if sto>1:
                if ups and ups[-1][2]==sto and abs(ups[-1][1]-u0)<.02:ups[-1][1]=u0+ww
                else:ups.append([u0,u0+ww,sto])
            u0+=ww
        S=round(float(m[0])),round(float(m[1]));B=dict(u=u,w=pick(WALL,S,1))
        if nm=='great mosque':B.update(k=1,aw=[[.45,.04,.05],[.62,.60,.56]])
        elif nm=='bazaar':B.update(k=1,aw=[[.58,.24,.03],[.62,.60,.56]])
        elif ups:B['k']=pick([0,2,1],S,2)
        if ups:
            B['up']=[]
            for x0,x1,sto in ups:
                col=pick(UPW,S,3);kd='glass' if rnd(S,round(x0),4)<.3 else 'wall'
                for f in range(sto-1):B['up'].append([round(x0,2),round(x1,2),.12,3.15,kd,col,round(D-.5,1),round(f*3.6,2)] if f else [round(x0,2),round(x1,2),.12,3.15,kd,col,round(D-.5,1)])
        t=math.atan2(-nx,nz);x,z=m-np.array([nx,nz])*D/2
        new.append([round(float(x),2),round(float(z),2),round(t,3),round(w+.1,2),round(D+.1,2),round(w,2),D,0,1,1,0,int(rnd(S,5)*4),round(.4+rnd(S,6)*.4,2),None,B]+([NM] if any(NM) else []))
        for i in T.query(Q.union(front)):
            i=int(i);g=HP[i]
            if g.intersection(Q).area>.10*g.area or g.intersection(front).area>1 or G[i].intersection(Q).area>.25*G[i].area or(H[i][9] and G[i].intersection(front).area>1):drop.add(i)
    return new,drop,taken,G,HP
# ── houses: colours and forms as in tools/sirwan/fix29.py
C_=dict(g=[.285,.293,.305],d=[.24,.25,.27],l=[.50,.52,.54],w=[.72,.71,.68],c=[.66,.58,.40],y=[.60,.43,.17],o=[.62,.40,.10],p=[.60,.33,.30],s=[.60,.44,.28],n=[.27,.11,.07],r=[.42,.12,.10],b=[.30,.42,.56],t=[.45,.62,.56],e=[.36,.45,.27],k=[.045,.045,.05],u=[.42,.36,.27])
GC=dict(C_,g=[.38,.40,.41],w=[.66,.66,.63],r=[.36,.05,.035],n=[.24,.06,.04],b=[.34,.44,.56],o=[.44,.17,.05],y=[.56,.42,.18],e=[.20,.34,.22],t=[.40,.60,.50],l=[.46,.44,.60])
def mat(q):
    m,c=(q+'g')[:2]
    if c not in C_:c='g'
    if m=='b':return['b',None if c in'gu'else C_[c],.45]
    if m=='S':return['s',[.56,.57,.58],.3]
    if m=='s':return['t',{'n':[.135,.062,.045],'g':[.25,.255,.26],'r':[.16,.05,.04]}.get(c,C_[c]),.3]
    if m=='y':return['y',None if c in'yu'else[.17,.045,.03]if c in'rn'else C_[c],.3]
    return[m if m in'pcr'else'p',C_[c],.45 if m=='p'else .25]
def look(q):
    w,e,y,g,x=q;o={'w':mat(w),'s':['b'],'yh':1.7,'e':int(e[0]) if e[0].isdigit() else 1}
    if len(e)>1 and e[1]!=w[1:2] and e[1] in C_:o['pp']=['c'if e[1]in'wcyoprbtes'else'p',C_[e[1]],.3]
    if g!='-':o['gi']=int(g[0]) if g[0].isdigit() else 1;o['g']=GC.get(g[-1],GC['g'])
    o['q']=''.join(c for c in x if c in'ahDQRPzsvt')
    if y!='-':o['y']=mat(y)
    o['p']=1 if'P'in x else 0;o['st']=1 if's'in x else 0;o['tr']=1 if't'in x else .1
    if'v'in x:o['bo']=1
    if'u'in x:o['u']=1
    return o
def homes(H,PIC,drop,taken,G):
    """every reading goes to the house whose plot its line of sight meets first"""
    from shapely.geometry import LineString
    from shapely.strtree import STRtree
    nb=by(PIC,[h[0] for h in H],[h[1] for h in H],90);ID=[i for i in range(len(H)) if i not in drop and nb[i]];T=STRtree([G[i] for i in ID]);TK=STRtree([t for t,_ in taken]);R={};plots=[];miss=[]
    for q in rd('homes',8):
        n,hf,x0,x1=int(q[0]),q[1],int(q[2]),int(q[3]);x,z,h=PIC[n];V={}
        for f in(.3,.5,.7):
            b=FC.BR(h,hf,x0+(x1-x0)*f);l=LineString([(x,z),(x+48*math.sin(b),z-48*math.cos(b))]);best=None
            for k in T.query(l):
                g=G[ID[int(k)]].intersection(l)
                if not g.is_empty:
                    d=g.distance(LineString([(x,z),(x,z+.01)]))
                    if best is None or d<best[0]:best=(d,ID[int(k)])
            if best and any((not (g:=taken[int(k)][0].intersection(l)).is_empty) and g.distance(LineString([(x,z),(x,z+.01)]))<best[0]-1 for k in TK.query(l)):best=None
            if best:V.setdefault(best[1],[]).append(best[0])
        if not V:miss.append(q);continue
        i=max(V,key=lambda k:(len(V[k]),-min(V[k])));d=min(V[i])
        if q[4]=='x':plots.append((i,(q[5]+' '+q[6]+' '+q[7]+' '+q[8])));continue
        if i not in R or d<R[i][0]:R[i]=(d,(q[4:9]+['-']*5)[:5])
    return R,plots,miss
def found(L,PIC,H,drop,taken,G,net):
    """houses that the street pictures show and the old outlines do not have: the plot stands along the edge of its street,
    as wide as it is seen; the best seen reading of a plot counts"""
    from shapely.strtree import STRtree
    R=net.R[:,:2];ID=[i for i in range(len(H)) if i not in drop];T=STRtree([G[i] for i in ID]);TK=[t for t,_ in taken]+[Polygon(q['wall']) for q in PLACES if q.get('wall')];KT=STRtree(TK);C=[];why=dict(slant=0,held=0)
    for q in L:
        if q[4]=='x' or (q[4]=='-' and q[6]=='-'):continue
        n,hf,x0,x1=int(q[0]),q[1],int(q[2]),int(q[3]);x,z,h=PIC[n];d=np.hypot(R[:,0]-x,R[:,1]-z);k=np.argsort(d)[:7]
        if d[k[0]]>7:continue
        A=R[k]-R[k].mean(0);u,sv,vt=np.linalg.svd(A)
        if sv[1]>.25*sv[0]:k=k[:4];A=R[k]-R[k].mean(0);u,sv,vt=np.linalg.svd(A)
        if sv[1]>.25*sv[0]:continue
        e=vt[0];p=np.array([x,z]);c=R[k[0]];nn=np.array([-e[1],e[0]]);m=FC.BR(h,hf,(x0+x1)/2);v=np.array([math.sin(m),-math.cos(m)])
        if v@nn<0:nn=-nn
        off=float((c-p)@nn)+float(net.hw[k[0]])+1.3;I=[]
        for xx in(x0,x1):
            b=FC.BR(h,hf,xx);v=np.array([math.sin(b),-math.cos(b)]);cs=float(v@nn);I.append(float(v@e)/cs*off if cs>.36 else (1 if v@e>0 else -1)*off*2.6)
        a,b=sorted(I)
        if b-a<5:why['slant']+=1;continue
        C.append((min(b-a,14)/(1+abs(a+b)/2/off),a,b,p,e,nn,off,q))
    out=[];PG=[];free=lambda Q:bool(((np.hypot(net.R[None,:,0]-Q[:,0:1],net.R[None,:,1]-Q[:,1:2])-net.hw[None])>.4).all())
    for sc,a,b,p,e,nn,off,q in sorted(C,key=lambda c:-c[0]):
        done=False
        if b-a>18:m=min(max(0,a+8),b-8);a,b=m-8,m+8
        for ca,cb in((0,0),(1.5,0),(0,1.5),(1.5,1.5),(3,0),(0,3),(3,3),(5,0),(0,5)):
            W_=b-a-ca-cb
            if W_<7.6:continue
            m=p+e*((a+ca+b-cb)/2)+nn*off
            for D in(17,14,11.5,9.5):
                Q=rect(*map(float,m),-float(nn[0]),-float(nn[1]),W_,D);B=Q.buffer(-.2)
                if any(B.intersects(TK[int(i)]) for i in KT.query(B)) or any(B.intersection(G[ID[int(i)]]).area>1 for i in T.query(B)) or any(B.intersects(o) for o in PG):continue
                if not free(np.array([list(m+nn*y+e*t*W_/2) for t in(-1,0,1) for y in(.2,D/2,D)])):continue
                done=True;break
            if done:break
        if not done:why['held']+=1;continue
        PG.append(Q);x,z=m+nn*D/2;t=math.atan2(float(nn[0]),-float(nn[1]));b_=min(D-(4.5 if D>12 else 3),10.8)
        out.append([round(float(x),2),round(float(z),2),round(t,3),round(W_,2),D,round(W_-.6,2),round(b_,2),round(b_/2+.5-D/2,2),2 if '2' in q[8] else 1,0,0,int(rnd('f',int(q[0]),q[2])*8),.5,None,0,0,look((q[4:9]+['-']*5)[:5])])
    print('houses only the pictures show',len(out),'of',len(C),why);return out
def cars(a,b,step=2.5):
    a,b=np.array(a,float),np.array(b,float);l=np.hypot(*(b-a));t=(b-a)/l;yaw=math.atan2(-t[1],t[0]);n=max(1,int(l/step));return[[round(float(p[0]),2),round(float(p[1]),2),round(yaw+(math.pi if rnd(round(float(p[0])),i)<.5 else 0),3),0] for i in range(n+1) for p in[a+(b-a)*(i/n)] if rnd('car',round(float(p[0])),i)<.78]
def props(PIC,F,net,taken,H,drop,HP):
    """carts, cargo tricycles and stalls: seen ones at their place before the fronts, more hand carts along the bazaar, as the user knows it"""
    from shapely.geometry import Point
    from shapely.strtree import STRtree
    PR=[];SP=[];spots=[];ST=STRtree(HP);cl=lambda x,z:float((np.hypot(net.R[:,0]-x,net.R[:,1]-z)-net.hw).min())
    def ok(x,z,r=1.0,road=.15):
        c=Point(x,z).buffer(r)
        return cl(x,z)>r*.55+road and not any(t.intersects(c) for t,_ in taken) and not any(HP[int(i)].intersects(c) for i in ST.query(c) if int(i) not in drop) and all(math.hypot(x-a,z-b)>2.6 for a,b in spots)
    COL=[[.05,.18,.42],[.42,.05,.05],[.06,.28,.15],[.50,.24,.03],[.24,.10,.30]]
    def put(k,x,z,nx,nz,man=1):
        i=len(PR);t=math.atan2(nx,nz);spots.append((x,z));col=pick(COL,round(x),round(z));P=lambda a,b:(round(x+nz*a+nx*b,2),round(z-nx*a+nz*b,2))
        PR.append([k,round(x,2),round(z,2),round(t+(math.pi/2 if k=='trike' else 0),2),1,col,round(rnd(round(x),i),3)])
        if man and rnd('man',round(x),round(z))<.62:SP.append([*P(.55,-.95),round(t,2),1])
    def near(n,hf,x):
        px,pz,h=PIC[n];b=FC.BR(h,hf,x);d=np.array([math.sin(b),-math.cos(b)]);hit=FC.cast(np.array([px,pz]),b,F,40);p=np.array([px,pz])
        if hit:
            t,k,u,c=hit;nn=F[k][3]/np.hypot(*F[k][3]);e=np.array([nn[1],-nn[0]]);q=p+d*t
            for o in(1.6,1.9,1.3,2.4):
                for s in(0,2,-2,4,-4,6,-6):
                    r=q+nn*o+e*s
                    if ok(*r):return r,nn
        for t in(5,6.5,8,10,12,15):
            for s in(0,2.5,-2.5):
                r=p+d*t+np.array([-d[1],d[0]])*s
                if ok(*r):return r,-d
        return None
    K=dict(trike=['trike'],cart=['hcart'],truck=['crates','frust','vegst'],kiosk=['parasol','freez','fridge2'],counter=['hcart2'],bike=['mbike']);SK=dict(veg=['vegst','frust','crates'],fruit=['frust','melon'],vegetables=['vegst','crates'],home=['plast','potst'],cloth=['rolls','rack'],clothes=['rack'],sacks=['osack','sacks'],plants=['crates'],crates=['crates','crates'],green=['vegst'],tent=['vegst','parasol'],juice=['freez','fridge2']);lost=0
    for q in rd('stalls',4):
        n,hf,x,k,no=int(q[0]),q[1],int(q[2]),q[3],q[4].split()[0];L=K.get(k) or SK.get(no,['crates','plast'])
        if k=='counter':L=SK.get(no,['hcart2'])
        r=near(n,hf,x)
        if not r:lost+=1;continue
        p,nn=r;e=np.array([nn[1],-nn[0]])
        for i,g in enumerate(L):
            a=p+e*(i*2.7)
            if i==0 or ok(*a):put(g,*map(float,a),*map(float,nn),1 if i==0 and k not in('bike','trike') else 0)
        if k=='truck':
            a=p+e*-4
            if ok(*a,1.6):CAR.append([round(float(a[0]),2),round(float(a[1]),2),round(math.atan2(e[0],e[1]),3),0])
    seen=len(PR)
    for name,pts,Lf,Rt in FC.MAIN:
        w=FC.Way(net.path(pts));gap=dict(bazaar=13,south=22).get(name,15)
        for sd,LL in((-1,Lf),(1,Rt)):
            for a0,b0,o in LL:
                for a,b,n in w.pieces(a0,b0,o):
                    l=math.dist(a,b);nn=n/np.hypot(*n);e=(b-a)/l
                    for i in range(max(1,int(l/gap))):
                        for s in(0,2,-2,4):
                            u=(i+.5)*l/max(1,int(l/gap))+s+(rnd(name,sd,i)-.5)*3;r=a+e*min(max(u,1),l-1)+nn*1.75
                            if ok(*r):put('hcart' if rnd(name,sd,round(a0),i,'c')<.6 else 'hcart2' if rnd(name,sd,i,'d')<.75 else 'trike',*map(float,r),*map(float,nn));break
    print('stalls and carts seen',seen,'more in the bazaar',len(PR)-seen,'no room for',lost,'men',len(SP));return PR,SP
def stand(a,b,d):                                                # the ground under rows of seats
    from shapely.geometry import Polygon
    l=math.dist(a,b);x,z=-(b[1]-a[1])/l*d,(b[0]-a[0])/l*d;return Polygon([a,b,(b[0]+x,b[1]+z),(a[0]+x,a[1]+z)])
CAR=[]
if __name__=='__main__':
    from outlines import PLACES,CARPARKS,PARKS,NAMES
    from shapely.geometry import Polygon,Point
    PIC=pictures(sys.argv[1]);SH=shops();M,R,net=load();F=FC.lines(net,PIC,SH);P,miss=FC.place(PIC,SH,F,net);print(len(SH),'read',len(P),'placed',len(F),'fronts')
    H=json.load(open(sys.argv[2]));H=[h[:14] for h in H];new,drop,taken,G,HP=build(H,PIC,SH,net,F,P);print(len(new),'rows',sum(len(h[14]['u']) for h in new),'shops',sum(1 for h in new if len(h)>15 for q in h[15] if q),'names',len(drop),'houses dropped')
    N={q[7] for q in SH if q[7]};got={q['n'] for h in new if len(h)>15 for q in h[15] if q};print('names without a place:',sorted(N-got))
    RH,plots,lost=homes(H,PIC,drop,taken,G);TREE=[];two=0
    for i,(d,q) in RH.items():
        h=H[i]
        if h[9]:drop.add(i);continue                       # a row of shops was guessed where a house stands: below it becomes one
        h[8]=2 if '2' in q[4] else 1;two+=h[8]==2;h+=[0,0,look(q)]
    # a guessed row of shops where the picture shows a house becomes that house
    for i,(d,q) in RH.items():
        h=H[i]
        if h[9] and i in drop:
            drop.discard(i);D=h[4];b=min(D-3.2,11);H[i]=h[:5]+[round(h[3]-.6,2),round(b,2),round(D/2-1.6-b/2-.9,2) if D>9 else 0,2 if '2' in q[4] else 1,0,0,int(rnd(i)*8),.5,None,0,0,look(q)]
    near=[i for i in RH if i not in drop];XY=np.array([H[i][:2] for i in near]);same=0
    for i,h in enumerate(H):                              # the houses next to them have the forms of their neighbours
        if i in drop or h[9] or len(h)>14:continue
        d=np.hypot(XY[:,0]-h[0],XY[:,1]-h[1]);k=np.argsort(d)[:5];k=[a for a in k if d[a]<70]
        if k:
            q=list(RH[near[k[int(rnd(i,'n')*len(k))]]][1]);q[4]=''.join(c for c in q[4] if c not in'2ut') or '-';h+=[0,0,look(q)];same+=1
    for i,t in plots:
        if i in RH or i in drop:continue
        drop.add(i);h=H[i];c,s=math.cos(h[2]),math.sin(h[2])
        if 'park' in t:CAR.extend(cars((h[0]-c*(h[3]/2-1.4),h[1]-s*(h[3]/2-1.4)),(h[0]+c*(h[3]/2-1.4),h[1]+s*(h[3]/2-1.4))))
    print('house fronts read',len(RH),'like their neighbours',same,'two storeys',two,'plots',len(plots),'no house met',len(lost));MORE=found(lost,PIC,H,drop,taken,G,net)
    for q in CARPARKS:
        for a,b in q['rows']:CAR.extend(cars(a,b))
    WL=[]
    from big import BIGWALLS
    for P_,h_,c1,c2 in BIGWALLS:
        for a,b in zip(P_,P_[1:]):
            l=math.dist(a,b);n=max(1,round(l/8))
            for i in range(n):
                p,e=([round(a[k]+(b[k]-a[k])*t/n,1) for k in(0,1)] for t in(i,i+1));m=l/n
                if min(float((np.hypot(net.R[:,0]-v[0],net.R[:,1]-v[1])-net.hw).min()) for v in(p,e,[(p[0]+e[0])/2,(p[1]+e[1])/2]))<.3:print('  low wall on a street',p,e);continue
                WL.append([p,e,h_,'block',None,[[0,.35,c2],[.35,round(m,1),c1]]])
    # corners traced a little into a street go back to its edge
    for q in PLACES:
        for L in [a['p'] for a in q['parts']]+[q.get('wall') or []]:
            for j,(x,z) in enumerate(L):
                for _ in range(4):
                    d=np.hypot(net.R[:,0]-x,net.R[:,1]-z)-net.hw;i=int(d.argmin())
                    if d[i]>=.8:break
                    v=np.array([x-net.R[i,0],z-net.R[i,1]]);v/=np.hypot(*v) or 1;x,z=float(x+v[0]*(.9-d[i])),float(z+v[1]*(.9-d[i]))
                L[j]=[round(x,1),round(z,1)]
    # the pitches of the open map: grass in the fenced place that is there already, or a place of its own
    for n,p in M['pitch']:
        g=Polygon(p).buffer(0);c=g.centroid
        if math.dist((c.x,c.y),(3982,9618))<20:continue          # stands on a meadow, the real one is 70 m further south
        p=[[round(x,1),round(z,1)] for x,z in p];o=next((q for q in PLACES if q['k']=='turf' and q.get('wall') and Polygon(q['wall']).intersects(g)),None)
        if o:
            if not any(e['k']=='turf' for e in o.get('court',[])):o['court']=[dict(p=p,k='turf')]
        elif math.dist((c.x,c.y),(1955,5578))<30:next(q for q in PLACES if q['name']=='یاریگای هەڵەبجە')['court'].append(dict(p=p,k='turf'))
        elif not any(Polygon(e['p']).intersects(g) for q in PLACES for e in q.get('court',[])):PLACES.append(dict(k='turf',name=n,at=[round(c.x,1),round(c.y,1)],wh=.6,parts=[],court=[dict(p=p,k='turf')]))
    # what stands or is paved inside a garden stays free of trees; the gardens of the open map get trees as well
    from shapely.ops import unary_union
    held=unary_union([Polygon(a['p']).buffer(1.5) for q in PLACES for a in q['parts']+q.get('pave',[])+q.get('court',[])]+[Point(*q[k][:2]).buffer(q[k][2]+2) for q in PLACES for k in('mon',) if q.get(k)]+[Point(*r[:2]).buffer(r[2]+2) for q in PLACES for r in q.get('round',[])])
    own=[Polygon(q['p']) for q in PARKS];OP=[dict(p=q[1],tree='oak',gap=9,wall=0) for q in M['parks'] if not any(Polygon(q[1]).buffer(0).intersects(a) for a in own)]
    for q in PARKS+OP:
        g=Polygon(q['p']).buffer(-1.5).difference(held);x0,z0,x1,z1=g.bounds;gp=q['gap'];nr=(net.R[:,0]>x0-9)&(net.R[:,0]<x1+9)&(net.R[:,1]>z0-9)&(net.R[:,1]<z1+9);RX,RH=np.vstack([net.R[nr][:,:2],[[1e6,1e6]]]),np.append(net.hw[nr],0)
        for i in range(int((x1-x0)/gp)+1):
            for j in range(int((z1-z0)/gp)+1):
                x=x0+(i+.5+(rnd(i,j,'x')-.5)*.7)*gp;z=z0+(j+.5+(rnd(i,j,'z')-.5)*.7)*gp
                if g.contains(Point(x,z)) and rnd(i,j,q['tree'])<.85 and (np.hypot(RX[:,0]-x,RX[:,1]-z)-RH).min()>1:TREE.append([q['tree'],round(x,1),round(z,1),round(.75+rnd(i,j,'s')*.5,2)])
        if q['wall']:
            p=q['p'];BL=[[.55,.10,.08],[.62,.50,.10],[.10,.30,.50],[.12,.40,.22],[.60,.58,.54],[.55,.28,.08]]
            for a,b in zip(p,p[1:]+p[:1]):
                l=math.dist(a,b);WL.append([list(a),list(b),1.05,'block',None,[[round(u,1),round(min(u+3,l),1),BL[int(u/3)%6]] for u in np.arange(0,l-.5,3)]])
    PR,SP=props(PIC,F,net,taken,H,drop,HP)
    pl=[]
    for q in PLACES:
        q=dict(q);pts=[p for a in q['parts'] for p in a['p']];q.pop('own',None);q.setdefault('at',[round(sum(p[i] for p in pts)/len(pts),1) for i in(0,1)] if pts else q.get('at') or [round(sum(p[i] for p in q['wall'])/len(q['wall']),1) for i in(0,1)]);q.setdefault('wh',2.2)
        for k in('pave','court'):q.setdefault(k,[])
        i=int((np.hypot(net.R[:,0]-q['at'][0],net.R[:,1]-q['at'][1])).argmin());q['road']=[round(float(v),1) for v in net.R[i]];pl.append(q)
        for a in q['parts']+([dict(p=q['wall'])] if q.get('wall') else []):
            for x,z in a['p']:
                g=float((np.hypot(net.R[:,0]-x,net.R[:,1]-z)-net.hw).min())
                if g<.6:print('  on a street',q['k'],q['name'],x,z,round(g,1))
    for q in CARPARKS:pl.append(dict(k='lot',name='',at=[round(sum(p[i] for p in q['p'])/len(q['p']),1) for i in(0,1)],wh=.7,parts=[],court=[],pave=[dict(p=[list(p) for p in q['p']],k='g')],road=list(q['p'][0])))
    # the ground between houses is trodden earth, not a ploughed field; gardens are green
    from PIL import Image,ImageDraw
    F8=np.fromfile(W+'ground.bin','u1').reshape(2048,2048);g,p=(F8>>4).copy(),(F8&15).copy();mask=lambda L:(lambda im:(lambda d:[d.polygon([(a/4,(b-4096)/4) for a,b in q],fill=1) for q in L])(ImageDraw.Draw(im)) and np.array(im,bool))(Image.new('L',(2048,2048)))
    ub=mask(M['urban']);p[ub]=np.maximum(p[ub],np.where(g[ub]<8,13,4));pk=mask([q['p'] for q in PARKS]);g[pk]=np.maximum(g[pk],13);p[pk]=0;lot=mask([q['p'] for q in CARPARKS]);g[lot]=0;p[lot]=13;(g*16+p).astype('u1').tofile(W+'ground.bin')
    # names for the map, the search and the boards
    NM=[]
    for h in new:
        if len(h)<16:continue
        u=-h[5]/2;c,s=math.cos(h[2]),math.sin(h[2])
        for w,n in zip(h[14]['u'],h[15]):
            m=u+w[0]/2;u+=w[0]
            if n:v=h[6]/2;NM.append([n['n'],round(h[0]+c*m-s*v,1),round(h[1]+s*m+c*v,1),n['k']])
    NM+=[[n,x,z,k] for k,n,x,z in NAMES]
    # houses keep their numbers: a row takes the number of something that is gone
    # the villages and the edge of the town, where the first outlines have nothing (villages.py)
    from villages import houses
    VI=houses(H,drop,new+MORE,PLACES,net,rnd,look,rd('homes',8));print('houses of the villages',len(VI));MORE+=VI
    was=json.load(open(W+'houses.json'));out=keep(H,drop,new+MORE,was)
    from clear import clear
    from big import FREE
    from shapely.strtree import STRtree as ST_
    from align import align,plot
    free_=[Polygon(p) for p in FREE];ft=ST_(free_)
    for i,h in enumerate(out):
        if h and any(free_[j].contains(Point(h[0],h[1])) for j in ft.query(Point(h[0],h[1]))):out[i]=None
    late={id(h) for h in VI}
    print('moved off a street, gone because they stood in another',clear(out,net,len(was)))
    solid=free_+[Polygon(a['p']).buffer(0) for q in PLACES for a in q['parts']]+[Polygon(q['wall']).buffer(0) for q in PLACES if len(q.get('wall') or [])>2]+[Polygon(q['p']).buffer(0) for q in CARPARKS+PARKS]
    late={tuple(h[:2]) for h in out if h and id(h) in late}
    print('towards their street',align(out,net,solid,late));print('again',clear(out,net,len(was)));slot=[q for q in out if not q]
    # what stood on open ground before the houses came up to the pavement
    hp=[plot(h,-.1) for h in out if h];ht=ST_(hp);inside=lambda x,z:any(hp[j].contains(Point(x,z)) for j in ht.query(Point(x,z)))
    k_=len(PR)+len(SP)+len(CAR)+len(TREE);PR[:]=[q for q in PR if not inside(q[1],q[2])];SP[:]=[q for q in SP if not inside(q[0],q[1])];CAR[:]=[q for q in CAR if not inside(q[0],q[1])]
    # no tree in a building, on paving or in a ride
    hard=[Polygon(a['p']).buffer(1.5) for q in PLACES for k in('parts','pave','court') for a in q.get(k,[])]+[Point(r[1],r[2]).buffer(3) for q in PLACES for r in q.get('rides',[])];kt=ST_(hard)
    TREE[:]=[q for q in TREE if not inside(q[1],q[2]) and not any(hard[j].contains(Point(q[1],q[2])) for j in kt.query(Point(q[1],q[2])))];print('things in the way',k_-len(PR)-len(SP)-len(CAR)-len(TREE))
    json.dump(out,open(W+'houses.json','w'),ensure_ascii=False,separators=(',',':'))
    json.dump(dict(places=pl,pr=PR,sp=SP,cars=CAR,tr=TREE,wl=WL,names=NM,men=[[4330,8330,260],[4200,8500,260],[4480,8160,120]]),open(W+'centre.json','w'),ensure_ascii=False,separators=(',',':'))
    json.dump(dict(new=new,drop=sorted(drop)),open(sys.argv[3],'w'),ensure_ascii=False);print('names',len(NM),'cars',len(CAR),'trees',len(TREE),'empty numbers',len(slot),'houses',len(out),os.path.getsize(W+'houses.json')//1024,'KB',os.path.getsize(W+'centre.json')//1024,'KB')
