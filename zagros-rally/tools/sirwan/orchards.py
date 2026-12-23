# The orchards around the town: where trees stand in rows, which way the rows run and how far apart the trees are, read from the picture of the whole map (8 km).
#   python3 orchards.py grain <big.npy> <air.npy> <houses [[x,z,t,w,d],…].json> <map folder> <grain.npy>     how speckled every spot of 3.2 m is, without houses and streets (~75 s)
#   python3 orchards.py rows  <big.npy> <air.npy> <grain.npy> <rows.npy>                                     the lattice of the trees in windows of 45 m, every 12.8 m (~75 s)
#   python3 orchards.py put   <grain.npy> <rows.npy> <map folder>                                            parcels of one lattice each -> orch.json (~30 s)
# orch.json: [[kind 0 pomegranate | 1 other young fruit trees | 2 no order to be seen, direction of the rows, distance of the rows, distance of the trees, size, moved by half a tree every
# other row, [outline and holes, in half metres]], …]. Which kind of tree it is cannot be seen from above: that is a guess.
import sys,os,json,math,time,zlib,numpy as np,shapely
from scipy import ndimage as ni
from PIL import Image,ImageDraw
from multiprocessing import Pool
sys.dont_write_bytecode=True;sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import around as A
gf=ni.gaussian_filter;ST=.4;N=112;Z=256;t0=time.time();disk=lambda r:np.hypot(*np.mgrid[-int(r):int(r)+1,-int(r):int(r)+1])<=r+.2;TILES=[(i,j) for j in range(16) for i in range(16)]
def cut(ti,tj,m=64):
    """one tile of 512 m with a border, without the haze: grey, rgb, and where it lies"""
    B=np.load(G['big'],mmap_mode='r');AD=np.load(G['air']);j0,i0=tj*1280,ti*1280;y0,y1,x0,x1=max(0,j0-m),min(20480,j0+1280+m),max(0,i0-m),min(20480,i0+1280+m);I=A.clean(np.asarray(B[y0:y1,x0:x1]),-4096+x0*ST,-4096+y0*ST,AD);return I,j0,i0,y0,y1,x0,x1
G={}
def grain1(a):
    ti,tj=a;I,j0,i0,y0,y1,x0,x1=cut(ti,tj);X0,Z0=-4096+x0*ST,-4096+y0*ST;g=I.mean(2);gr=2*I[...,1]-I[...,0]-I[...,2];im=Image.new('L',g.shape[::-1]);d=ImageDraw.Draw(im);px=lambda p:[((x-X0)/ST,(z-Z0)/ST) for x,z in p];W=(x1-x0)*ST;H=(y1-y0)*ST
    for h in G['hs']:
        if X0-60<h[0]<X0+W+60 and Z0-60<h[1]<Z0+H+60:d.polygon(px(A.corner(h[0],h[1],h[2],h[3]+3,h[4]+3)),fill=1)
    for p,hw in G['st']:
        if p[:,0].max()>X0 and p[:,0].min()<X0+W and p[:,1].max()>Z0 and p[:,1].min()<Z0+H:d.line(px(p),fill=1,width=int(2*(hw+1.2)/ST))
    ok=np.asarray(im)==0;w=ok.astype('f4');n=lambda F,s:gf(F*w,s)/np.maximum(gf(w,s),.02);lo=n(g,7);h=np.where(ok,g-lo,0);b=gf(h,.8);e=n(b*b,7)**.5;t=n(gr,7);dk=n(((h<-7)&ok).astype('f4'),7)
    k=lambda F:F[j0-y0:j0-y0+1280,i0-x0:i0-x0+1280].reshape(160,8,160,8).mean((1,3));return ti,tj,k(e),k(t),k(n(g,7)),k(w),k(dk)
def grain(big,air,hs,W,out):
    G.update(big=big,air=air,hs=json.load(open(hs)),st=[(p,hw) for p,hw,_ in A.streets(W) if len(p)>1]);R=np.zeros((5,2560,2560),'f4')
    with Pool(4) as p:
        for ti,tj,*q in p.imap_unordered(grain1,TILES):
            for c,v in enumerate(q):R[c,tj*160:tj*160+160,ti*160:ti*160+160]=v
    np.save(out,R);print('grain',round(time.time()-t0),'s')
def trees(F):
    """where trees stand: speckled, with dark spots between the crowns, neither bright nor a house"""
    e,gn,lum,w,dk=F;M=(e>5.2)&(dk>.065)&(w>.4)&(lum<128);M=ni.binary_opening(M,disk(1));M=ni.binary_closing(M,disk(2))&(w>.25)&(e>4.2);M=ni.binary_opening(M,disk(2));lb,n=ni.label(M);sz=np.bincount(lb.ravel());return M&(sz[lb]>45)
fx=np.fft.fftfreq(Z,ST);FX,FY=np.meshgrid(fx,fx);FR=np.hypot(FX,FY);band=(FR>1/6.3)&(FR<1/2.05);hann=np.outer(np.hanning(N),np.hanning(N));half=(FX>0)|(FX==0)&(FY>0);BH=band&half
def rows1(a):
    ti,tj=a;C=G['c4'][tj*40:tj*40+40,ti*40:ti*40+40]
    if not(C>.4).any():return ti,tj,None
    I,j0,i0,y0,y1,x0,x1=cut(ti,tj);g=I.mean(2);K=np.kron(G['M'][y0//8:y1//8,x0//8:x1//8],np.ones((8,8),'f4'))
    lo=gf(g*K,7)/np.maximum(gf(K,7),.03);h=np.clip((g-lo)*K,-40,40);sd=np.sqrt(gf(h*h,24)/np.maximum(gf(K,24),.05))+2;h=h/sd;R=np.zeros((40,40,8),'f4')
    for v,u in np.argwhere(C>.4):
        y,x=j0-y0+v*32+16-N//2,i0-x0+u*32+16-N//2
        if y<0 or x<0 or y+N>h.shape[0] or x+N>h.shape[1]:continue
        q=h[y:y+N,x:x+N]*hann;P=np.abs(np.fft.rfft2(q,(Z,Z)))**2;P=np.concatenate([P,np.zeros((Z,Z-P.shape[1]))],1);P=ni.uniform_filter(P,3,mode='wrap');s=np.where(BH&(FX>=0),P*FR,0);tot=s[BH].mean()+1e-9;k=int(s.argmax());y1_,x1_=divmod(k,Z);f1=(FX[y1_,x1_],FY[y1_,x1_]);r1=np.hypot(*f1);sn=np.abs(FX*f1[1]-FY*f1[0])/(r1*FR+1e-9);s2=np.where(sn>.5,s,0);k2=int(s2.argmax());y2,x2=divmod(k2,Z);R[v,u]=(s.max()/tot,f1[0],f1[1],s2.max()/tot,FX[y2,x2],FY[y2,x2],C[v,u],1)
    return ti,tj,R
def rows(big,air,gr,out):
    M=trees(np.load(gr));G.update(big=big,air=air,M=M,c4=M.reshape(640,4,640,4).mean((1,3)));O=np.zeros((640,640,8),'f4')
    with Pool(4) as p:
        for ti,tj,q in p.imap_unordered(rows1,TILES):
            if q is not None:O[tj*40:tj*40+40,ti*40:ti*40+40]=q
    np.save(out,O);print('trees on km2',round(M.sum()*10.24/1e6,2),'windows',int((O[...,7]>0).sum()),round(time.time()-t0),'s')
def put(gr,rw,W):
    F=np.load(gr);O=np.load(rw);gn=F[1];p1,fx,fy,p2,gx,gy,c4,okk=[O[...,i] for i in range(8)];M=trees(F)
    n=640;good=(okk>0)&(p1>8);
    # neighbours with the same lattice grow together
    def same(a,b):
        A_=[(fx[a],fy[a]),(gx[a],gy[a])];B_=[(fx[b],fy[b]),(gx[b],gy[b])]
        d=lambda p,q:min(math.hypot(p[0]-q[0],p[1]-q[1]),math.hypot(p[0]+q[0],p[1]+q[1]))
        return d(A_[0],B_[0])<.022 or d(A_[0],B_[1])<.022 and d(A_[1],B_[0])<.03
    idx=np.flatnonzero(good.ravel());pr={i:i for i in idx}
    def root(i):
        while pr[i]!=i:pr[i]=pr[pr[i]];i=pr[i]
        return i
    G=set(idx.tolist())
    for i in idx:
        j,k=divmod(i,n)
        for a,b in((0,1),(1,0),(1,1),(1,-1)):
            q=(j+a)*n+k+b
            if q in G and 0<=k+b<n and same((j,k),(j+a,k+b)):pr[root(q)]=root(i)
    C={}
    for i in idx:C.setdefault(root(i),[]).append(i)
    C=[c for c in C.values() if len(c)>=4];C.sort(key=len);print('groups',len(C),'cells',sum(map(len,C)),'of',len(idx))
    own=np.zeros((n,n),int);par=[]
    for m,c in enumerate(C,1):
        c=np.array(c);j,k=np.divmod(c,n);own[j,k]=m
        # direction: mean of the strongest wave among those that agree with the middle one
        v=np.c_[fx[j,k],fy[j,k]];wt=p1[j,k]*1.;med=v[np.argmax([(np.minimum(np.hypot(*(v-q).T),np.hypot(*(v+q).T))<.02).astype(float)@wt for q in v])];s=np.sign(v@med);s[s==0]=1;ok=np.hypot(*(v*s[:,None]-med).T)<.025;f=((v*s[:,None])[ok]*wt[ok,None]).sum(0)/wt[ok].sum();r=np.hypot(*f);nh=f/r;rd=np.array([-nh[1],nh[0]])
        a=[];h=[]
        for q in np.r_[np.c_[gx[j,k],gy[j,k]],v[~ok]] if (~ok).any() else np.c_[gx[j,k],gy[j,k]]:
            u=abs(q@rd)
            if 1/6.5<u<1/1.5:a.append(1/u);h.append(abs(q@nh)/r)
        t=float(np.median(a)) if a else 3.;hs=[abs((x%1)-.5)<.22 for x in h];par.append((f,1/r,t,sum(hs)>len(hs)*.5 if hs else False,len(c)))
    # every spot of the mask belongs to the nearest group within 22 m
    d,(jj,kk)=ni.distance_transform_edt(own==0,return_indices=True);near=own[jj,kk]*(d<2.3);near=np.where(near==0,len(C)+1,near);par.append((np.array([.22,.2]),3.3,3.2,True,0));big=near.repeat(4,0).repeat(4,1)
    L=np.where(M,big,0);
    out=[];area=0
    for m,s in enumerate(ni.find_objects(L),1):
        if s is None:continue
        s=tuple(slice(max(0,q.start-3),q.stop+3) for q in s);B=L[s]==m;B=ni.binary_closing(B,np.ones((3,3)));B=ni.binary_opening(B,np.hypot(*np.mgrid[-2:3,-2:3])<2.4)
        lb,k=ni.label(B);cs=np.bincount(lb.ravel(),minlength=k+1)
        for q,sq in enumerate(ni.find_objects(lb),1):
            if sq is None or cs[q]*10.24<350:continue
            sq=tuple(slice(max(0,v.start-1),v.stop+1) for v in sq);A_=lb[sq]==q;fl=ni.binary_fill_holes(A_);A_=fl if (fl.sum()-A_.sum())*10.24<120 else A_
            # outline
            zz,xx=np.nonzero(A_);z0,x0=s[0].start+sq[0].start,s[1].start+sq[1].start;cells=shapely.box(-4096+(xx+x0)*3.2,-4096+(zz+z0)*3.2,-4096+(xx+x0+1)*3.2,-4096+(zz+z0+1)*3.2);p=shapely.union_all(cells).buffer(2.6,join_style='mitre').buffer(-3.4).buffer(.8).simplify(1.9)
            for g in getattr(p,'geoms',[p]):
                if g.area<300 or g.is_empty:continue
                f,dr,t,hh,_=par[m-1];rs=[g.exterior]+[r for r in g.interiors if shapely.Polygon(r).area>60];area+=g.area;out.append([m,f,dr,t,hh,[[round(v,1) for v in np.array(r.coords)[:-1].ravel()] for r in rs],g.area])
    # towns and villages keep the trees seen one by one
    U=[shapely.Polygon(p).buffer(0) for p in json.load(open(W+'/map.json'))['city']['urban']];mx=len(C)+1;o=[];nt=0;ar=0
    for m,f,d,t,h,R,a in out:
        r=[np.array(q).reshape(-1,2) for q in R];g=shapely.Polygon(r[0],r[1:]).buffer(0);c=g.representative_point()
        if g.is_empty or any(u.contains(c) for u in U):continue
        i=((r[0]+4096)/3.2).astype(int);i0,j0=i.min(0);i1,j1=i.max(0)+1;v=float(np.median(gn[j0:j1,i0:i1]));k=2 if m==mx else 0 if zlib.crc32(b'%d'%m)%100<62 else 1
        d=float(max(d,2.3));t=float(max(t,2.3));s=min(d,t)*.42/1.15*(.72 if v<5 else .86 if v<18 else 1.02);s=min(1.22,max(.6,s))
        o.append([k,round(math.atan2(f[0],-f[1]),3),round(d,2),round(t,2),round(s,2),int(h),[[int(round(w*2)) for w in q] for q in R]]);nt+=g.area/d/t;ar+=g.area
    o.sort(key=lambda q:(q[6][0][1]//512,q[6][0][0]//512));json.dump(o,open(W+'/orch.json','w'),separators=(',',':'));
    print(len(o),'parcels',round(ar/1e6,2),'km2, trees about',round(nt),round(time.time()-t0),'s')
if __name__=='__main__':{'grain':grain,'rows':rows,'put':put}[sys.argv[1]](*sys.argv[2:])
