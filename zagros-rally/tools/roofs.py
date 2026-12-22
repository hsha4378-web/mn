"""Reads houses one by one from a roof map: cuts each block into plots along the seams between roofs, then measures the roof inside each plot."""
import numpy as np,math,shapely,io,concurrent.futures as cf
from shapely import affinity
from scipy import ndimage as ni
st=.4
class Roofs:
    def __init__(s,S,D,x0,z0):s.S,s.D,s.x0,s.z0=S,D,x0,z0   # roof score (+ roof, - not), seam strength
    def grid(s,A,u,v,t,fill):
        c,q=math.cos(t),math.sin(t);U,V=np.meshgrid(u,v);x=U*c-V*q;z=U*q+V*c
        return ni.map_coordinates(A,[(z-s.z0)/st,(x-s.x0)/st],order=1,cval=fill)
def best(S,wmin,wmax,dmin,dmax):
    """rectangle of the largest total score: (sum,i0,i1,j0,j1) with i along rows (v), j along columns (u)"""
    n,m=S.shape;I=np.zeros((n+1,m+1));I[1:,1:]=S.cumsum(0).cumsum(1);b=(0,0,0,0,0)
    for w in range(wmin,min(wmax,m)+1):
        C=I[:,w:]-I[:,:m+1-w]                       # column sums over a window of w, cumulated in v
        for d in range(dmin,min(dmax,n)+1):
            T=C[d:]-C[:n+1-d];k=int(T.argmax())
            if T.flat[k]>b[0]:i,j=divmod(k,T.shape[1]);b=(float(T.flat[k]),i,i+d,j,j+w)
    return b
def cuts(E,lo,hi,ideal,sig,lam):
    """seam positions along a profile E (one value per cell): widths lo..hi cells, close to ideal, on strong seams"""
    n=len(E)
    if n<lo*1.6:return[0,n]
    F=np.full(n+1,1e9);F[0]=0;B=np.zeros(n+1,int)
    for i in range(lo,n+1):
        w=np.arange(lo,min(hi,i)+1);c=F[i-w]+np.where(w<ideal,((w-ideal)/sig)**2,((w-ideal)/(sig*1.35))**2)*1.
        k=int(c.argmin());F[i]=c[k]-(lam*E[i] if i<n else 0);B[i]=i-w[k]
    if F[n]>1e8:return[0,n]
    o=[n]
    while o[-1]>0:o.append(int(B[o[-1]]))
    return o[::-1]
def prof(D,W,ax):
    q=(D*W).sum(ax)/np.maximum(W.sum(ax),1);q=q-ni.uniform_filter1d(q,45);q=ni.maximum_filter1d(q,3)*.3+q*.7;return q/max(q.std(),1e-3)
def block(R,blk,t,TW=11.2,TD=17.5):
    """plots of one block: [(u0,u1,v0,v1,house rectangle or None,share inside the block)] in the frame turned by t"""
    r=affinity.rotate(blk,-t,origin=(0,0),use_radians=True);u0,v0,u1,v1=r.bounds;u=np.arange(u0+st/2,u1,st);v=np.arange(v0+st/2,v1,st);o=[]
    if min(len(u),len(v))<14:return o
    U,V=np.meshgrid(u,v);IN=shapely.contains_xy(r,U,V);S=np.where(IN,R.grid(R.S,u,v,t,-1),-1.);n=len(v)
    gu=R.grid(R.D,u,v,t,0);ed=lambda q,ax:np.abs(ni.sobel(ni.gaussian_filter(np.maximum(q,-.6),1),ax))
    rv=cuts(prof(ed(S,0)+gu,IN,1),int(10/st),int(27/st),TD/st,4.2/st,.55)
    for a,b in zip(rv,rv[1:]):
        W=IN[a:b];col=np.flatnonzero(W.mean(0)>.4)
        if len(col)<5/st:continue
        c0,c1=col[0],col[-1]+1;s=S[a:b,c0:c1];cu=cuts(prof(ed(s,1)+gu[a:b,c0:c1],W[:,c0:c1],0),int(6.8/st),int(19/st),TW/st,2.6/st,.8)
        def fit(p,q):
            c=s[:,p:q];h=best(c-.04,int(5/st),int(15.5/st),int(5/st),int(17.5/st))
            return h if h[0]>0 and (h[2]-h[1])*(h[4]-h[3])*st*st>=30 and c[h[1]:h[2],h[3]:h[4]].mean()>.11 else None
        L=[[p,q,fit(p,q)] for p,q in zip(cu,cu[1:])];i=0
        # a sliver of roof next to a house is part of that house
        while i<len(L)-1:
            A,B=L[i],L[i+1];hA,hB=A[2],B[2]
            if hA and hB and min((h[2]-h[1])*(h[4]-h[3]) for h in(hA,hB))*st*st<48 and (B[1]-A[0])*st<17:
                m=fit(A[0],B[1])
                if m and m[0]>max(hA[0],hB[0])+.6*min(hA[0],hB[0]):L[i:i+2]=[[A[0],B[1],m]];continue
            i+=1
        for p,q,h in L:o.append((u0+(c0+p)*st,u0+(c0+q)*st,v0+a*st,v0+b*st,h and (u0+(c0+p+h[3])*st,u0+(c0+p+h[4])*st,v0+(a+h[1])*st,v0+(a+h[2])*st),float(W[:,c0+p:c0+q].mean())))
    return o
def fetch(session,I,lon,lat,kx,ky,path,z=18):
    """the satellite picture of the town on a grid of st metres, moved by I['shift'] so that it lies on the map's streets"""
    from PIL import Image
    x0,z0,x1,z1=I['box'];n=2**z;tx=lambda x:(lon+x/kx+180)/360*n;ty=lambda q:(1-np.arcsinh(np.tan(np.radians(lat-q/ky)))/math.pi)/2*n
    X0,X1,Y0,Y1=int(tx(x0-9)),int(tx(x1+9)),int(ty(z0-9)),int(ty(z1+9));T=np.zeros(((Y1-Y0+1)*256,(X1-X0+1)*256,3),'u1')
    def g(p):
        r=session().get(f'https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{p[1]}/{p[0]}',timeout=30);r.raise_for_status();T[(p[1]-Y0)*256:(p[1]-Y0+1)*256,(p[0]-X0)*256:(p[0]-X0+1)*256]=np.asarray(Image.open(io.BytesIO(r.content)).convert('RGB'))
    with cf.ThreadPoolExecutor(6) as ex:list(ex.map(g,[(x,y) for x in range(X0,X1+1) for y in range(Y0,Y1+1)]))
    gx=np.arange(x0+st/2,x1,st);gz=np.arange(z0+st/2,z1,st);yy,xx=np.meshgrid((ty(gz-I['shift'][1])-Y0)*256-.5,(tx(gx-I['shift'][0])-X0)*256-.5,indexing='ij')
    np.save(path,np.stack([ni.map_coordinates(T[...,c].astype('f4'),[yy,xx],order=1,mode='nearest') for c in range(3)],-1).astype('u1'))
def score(A,G,streets,x0,z0):
    """learns what a roof looks like here from the rough public footprints G, and scores every point of the picture"""
    from PIL import Image,ImageDraw
    from sklearn.ensemble import HistGradientBoostingClassifier as HG
    A=A.astype('f4');H,W=A.shape[:2];px=lambda c:[((x-x0)/st,(z-z0)/st) for x,z in c]
    M=Image.new('L',(W,H));d=ImageDraw.Draw(M)
    for g in G:
        for q in getattr(g,'geoms',[g]):
            if q.geom_type=='Polygon' and not q.is_empty:d.polygon(px(q.exterior.coords),fill=1)
    B=np.asarray(M)>0;M=Image.new('L',(W,H));d=ImageDraw.Draw(M)
    for l,w in streets:d.line(px(l.coords),fill=1,width=max(1,round(2*w/st)))
    Rd=np.asarray(M)>0;g=A.mean(2);rb=A[...,0]-A[...,2];gr=A[...,1]-A[...,0];F=[g,rb,gr,A[...,1]-A[...,2]];gf=ni.gaussian_filter
    for s in(1.5,4,10):m=gf(g,s);F+=[m,np.sqrt(np.maximum(gf(g*g,s)-m*m,0)),gf(rb,s),gf(gr,s)]
    F+=[g-gf(g,30),ni.minimum_filter(ni.uniform_filter(g,3),(13,5))]+[ni.shift(F[4],(k,0),order=0,mode='nearest') for k in(-8,8)];F=np.stack(F,-1).astype('f4').reshape(H*W,-1)
    near=ni.binary_dilation(B[::4,::4],iterations=45).repeat(4,0).repeat(4,1)[:H,:W];near=np.pad(near,((0,H-near.shape[0]),(0,W-near.shape[1])))
    pos=ni.binary_erosion(B,iterations=3)&~Rd;neg=near&(Rd|~ni.binary_dilation(B,iterations=5));rng=np.random.default_rng(1);k=min(30000,pos.sum())
    ix=np.r_[rng.choice(np.flatnonzero(pos),k,False),rng.choice(np.flatnonzero(neg),int(k*1.5),False)];c=HG(max_iter=90,max_leaf_nodes=24,min_samples_leaf=200,random_state=1).fit(F[ix],np.arange(len(ix))<k)
    P=np.zeros(H*W,'f4');need=np.flatnonzero(near);P[need]=c.predict_proba(F[need])[:,1];P=P.reshape(H,W)
    gs=gf(g,.8);sh=np.tanh((gs-158-1.3*np.maximum(gf(rb,1)-44,0))/16);sh=np.where(rb<4,.4,sh)   # pale flat roofs, and blue sheds
    return(.55*(2*P-1)+.45*sh).astype('f4'),np.clip((gf(g,3)-gs)/25,0,1.2).astype('f4')
