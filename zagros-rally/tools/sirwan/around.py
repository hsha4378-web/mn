# Everything around the town, over the whole map of 8 km: what is a roof and what is a street there? Learnt from the town itself, whose houses and streets have been checked,
# then looked for on one picture of the whole map.
#   python3 around.py air <big.npy> <air.npy>                                    dust and haze: how far they lift the darkest tones, every 256 m
#   python3 around.py learn <img.npy> <finished map folder> <models> <air.npy>           the picture of the town: 0.4 m per pixel, first pixel at x -1000, z -1300
#   python3 around.py see <big.npy> <models> <roof8.npy> <road8.npy> <air.npy>       the picture of the whole map: 0.4 m per pixel, first pixel at -4096,-4096; both results 0.8 m, one byte
#   python3 around.py houses <big.npy> <roof8.npy> <map folder> <air.npy> <list.json>    rectangles where roofs are likely, village blocks divided into houses
#   python3 around.py judge …                                                              throws out what is no roof when looked at more closely (greenhouses, bare ground, heaps)
#   python3 around.py ways <road8.npy> <map built with NOOWN=1> <houses.json: [[x,z,t,w,d],…]> <ways.json>   the own way of every house that stands away from the streets
#   python3 around.py put <homes.json> <map folder> around.json                            houses.json out of the town's own houses and those found around it
#   python3 around.py fields <big.npy> <air.npy> <map folder> <houses.json> <folder>       green, bare and ploughed ground (ground.bin) and every single tree (trees.bin)
# What came out of all this, looked over by eye in contact sheets, is kept in around.json: houses, halls, tunnels, fields under low arches, own ways. build.sh runs the whole chain.
import sys,os,json,math,time,pickle,numpy as np,shapely
from scipy import ndimage as ni
from PIL import Image,ImageDraw
ST=.4;t0=time.time();gf=ni.gaussian_filter;AZ=math.radians(311.5);s=(math.sin(AZ),-math.cos(AZ));q_=(-s[1],s[0])
BLACK=np.array([80,79,54],'f4');HAZE=140
def air(pic,out,dark=62):
    B=np.load(pic,mmap_mode='r');n=640;N=B.shape[0]//n;D=np.zeros((N,N,3),'f4')
    for j in range(N):
        for i in range(N):D[j,i]=np.percentile(np.asarray(B[j*n:(j+1)*n:3,i*n:(i+1)*n:3]).reshape(-1,3),.7,axis=0)
    D=np.where(D.mean(2,keepdims=True)<dark,200,D);D=np.stack([gf(ni.percentile_filter(D[...,c],30,size=5,mode='nearest'),1.2,mode='nearest') for c in range(3)],-1).astype('f4');np.save(out,D);print('lifted by',np.round(np.percentile(D.mean(2)-BLACK.mean(),[0,25,50,75,100])),round(time.time()-t0))
def clean(I,x0,z0,D):
    """the picture without the haze: every spot as clear as over the town"""
    h_,w_=I.shape[:2];yy=(z0+(np.arange(0,h_+16,16)+.5)*ST+4096)/256-.5;xx=(x0+(np.arange(0,w_+16,16)+.5)*ST+4096)/256-.5;Y,X=np.meshgrid(yy,xx,indexing='ij');O=np.empty(I.shape,'f4');L=[ni.map_coordinates(D[...,c],[Y,X],order=1,mode='nearest') for c in range(3)];t=np.clip((HAZE-sum(L)/3)/(HAZE-BLACK.mean()),.3,1.15)
    sm=lambda a:np.asarray(Image.fromarray(a.astype('f4')).resize((a.shape[1]*16,a.shape[0]*16),Image.BILINEAR))[:h_,:w_]
    T=1/sm(t)
    for c in range(3):O[...,c]=np.clip(BLACK[c]+(I[...,c]-sm(L[c]))*T,0,255)
    return O
def feats(I):
    """what every spot and its surroundings look like, on every second pixel; shadows fall along s"""
    I=I.astype('f4');g=I.mean(2);h_,w_=g.shape;green=2*I[...,1]-I[...,0]-I[...,2];red=I[...,0]-I[...,2];ref=ni.percentile_filter(g[::5,::5],70,size=15);rel=g/np.maximum(ni.zoom(ref,(h_/ref.shape[0],w_/ref.shape[1]),order=1),20)
    rs=gf(rel,.9);dark=rs<.62;c=lambda A:A[::2,::2].astype('f4')
    def run(x,z,mx=16):
        D=np.full(dark.shape,mx,'f4')
        for m in np.arange(mx,0,-.4):
            dy,dx=int(round(z*m/ST)),int(round(x*m/ST));q=np.zeros_like(dark);q[max(0,-dy):h_-max(0,dy),max(0,-dx):w_-max(0,dx)]=dark[max(0,dy):h_-max(0,-dy),max(0,dx):w_-max(0,-dx)];D[q]=m
        return D
    off=lambda x,z,m:np.roll(rs,(-int(round(z*m/ST)),-int(round(x*m/ST))),(0,1))
    F=[c(rs)]+[c(gf(a,k)) for a,k in((green,1.2),(red,1.2),(red,4),(green,4))];r2=rel*rel
    for k in(1.5,3.5,8):F.append(c(np.sqrt(np.maximum(gf(r2,k)-gf(rel,k)**2,0))))
    F+=[c(gf(rel,k)) for k in(3,7,16)]+[c(run(*v)) for v in((*s,16),(-s[0],-s[1],16),(*q_,12),(-q_[0],-q_[1],12))]
    F+=[c(off(*s,m)) for m in(1.2,2.4,4,6,9)]+[c(off(-s[0],-s[1],m)) for m in(1.2,2.4,4,6,9)]+[c(off(*q_,m)) for m in(-9,-5,-2.4,2.4,5,9)]
    return F
def learn(pic,W,out,D):
    from sklearn.ensemble import HistGradientBoostingClassifier as HG
    X0,Z0=-1000,-1300;I=clean(np.load(pic),-1000,-1300,np.load(D));F=feats(I);h_,w_=F[0].shape;H=json.load(open(W+'/houses.json'));J=json.load(open(W+'/places.json'));M=json.load(open(W+'/map.json'));drop=set(J['drop'])
    def box(h):
        c,q=math.cos(h[2]),math.sin(h[2]);dx=h[10] if len(h)>10 else 0;return shapely.Polygon([(h[0]+c*u-q*v,h[1]+q*u+c*v) for u,v in((dx-h[5]/2,h[7]-h[6]/2),(dx+h[5]/2,h[7]-h[6]/2),(dx+h[5]/2,h[7]+h[6]/2),(dx-h[5]/2,h[7]+h[6]/2))])
    def ras(L,gr=0):
        im=Image.new('L',(w_,h_));d=ImageDraw.Draw(im)
        for p in L:
            p=p.buffer(gr) if gr else p
            for q in getattr(p,'geoms',[p]):
                if q.geom_type=='Polygon' and not q.is_empty:d.polygon([((x-X0)/.8,(z-Z0)/.8) for x,z in q.exterior.coords],fill=1)
        return np.asarray(im)>0
    good=[box(h) for i,h in enumerate(H) if h and i not in drop]+[box(h) for h in J['add']]+[shapely.Polygon(q['p']).buffer(0) for p in J['places'] for q in p['parts'] if q['s'] in 'somhwlg'];sh=ras([shapely.Polygon(q[1]).buffer(0) for q in J['outer']['sheet']],.8)
    R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4);o=0;L=[]
    for a,b,k,n,hw,one in M['edges']:L.append((R[o:o+n,:2].astype(float),hw));o+=n
    def rd(gr):
        im=Image.new('L',(w_,h_));d=ImageDraw.Draw(im)
        for p,hw in L:
            if len(p)>1:d.line([((x-X0)/.8,(z-Z0)/.8) for x,z in p],fill=1,width=max(1,int(round(2*(hw+gr)/.8))))
        return np.asarray(im)>0
    Gi,Go=ras(good,-.7),ras(good,1.3);on,wide=rd(-.6),rd(1.3);rng=np.random.default_rng(3);res={}
    for nm,P,N in(('roof',Gi&~sh,~Go&~sh),('road',on&~Go,~wide)):
        p=np.flatnonzero(P.ravel());n=np.flatnonzero(N.ravel());n1,n0=min(len(p),130000),min(len(n),260000);ix=np.r_[rng.choice(p,n1,False),rng.choice(n,n0,False)];y=np.r_[np.ones(n1),np.zeros(n0)];X=np.stack([f.ravel()[ix] for f in F],1)
        fit=lambda X,y,k:HG(max_iter=110,max_leaf_nodes=36,min_samples_leaf=120,learning_rate=.14,random_state=k).fit(X,y)
        c=fit(X,y,1);q=c.predict_proba(X)[:,1];keep=(y==1)|(q<.6);c=fit(X[keep],y[keep],2);res[nm]=c;print(nm,'examples',n1,n0,'left out',int((~keep).sum()),'right',round(float(((c.predict_proba(X)[:,1]>.5)==y).mean()),3),round(time.time()-t0),flush=True)
    g=F[1].ravel();res['green']=[float(np.percentile(g[np.flatnonzero(P.ravel())],99.7)) for P in(Gi&~sh,on&~Go)];b=F[0].ravel();res['dark']=[float(np.percentile(b[np.flatnonzero(P.ravel())],.6)) for P in(Gi&~sh,on&~Go)];print('never greener than',res['green'],'nor darker than',res['dark']);pickle.dump(res,open(out,'wb'))
def see(pic,mod,roof,road,D,part=0,parts=1):
    C=pickle.load(open(mod,'rb'));D=np.load(D);I=np.load(pic,mmap_mode='r');n=I.shape[0];B=2560;m=80
    A={'roof':np.load(roof,mmap_mode='r+'),'road':np.load(road,mmap_mode='r+')};k=0
    for j in range(0,n,B):
        for i in range(0,n,B):
            k+=1
            if k%parts!=part:continue
            a,b=max(0,j-m),max(0,i-m);F=feats(clean(np.asarray(I[a:min(n,j+B+m),b:min(n,i+B+m)]),-4096+b*ST,-4096+a*ST,D));y,x=(j-a)//2,(i-b)//2;e=min(B,n-j)//2,min(B,n-i)//2;F=[f[y:y+e[0],x:x+e[1]].ravel() for f in F]
            for q,nm in enumerate(('roof','road')):          # what is too green or too dark need not be asked
                ix=np.flatnonzero((F[1]<C['green'][q])&(F[0]>C['dark'][q]));o=np.zeros(e[0]*e[1],'u1')
                for u in range(0,len(ix),600000):v=ix[u:u+600000];o[v]=(255*C[nm].predict_proba(np.stack([f[v] for f in F],1))[:,1]).astype('u1')
                A[nm][j//2:j//2+e[0],i//2:i//2+e[1]]=o.reshape(e)
            print(k,round(time.time()-t0),flush=True)
def streets(W):
    M=json.load(open(W+'/map.json'));R=np.fromfile(W+'/roads.bin','<f4').reshape(-1,4);o=0;L=[]
    for a,b,k,n,hw,one in M['edges']:L.append((R[o:o+n,:2].astype(float),hw,k));o+=n
    return L
IN=(-985,-1285,1085,1485)          # the town itself, done with more care by city.py, fit.py and yards.py
def corner(x,z,t,w,d):c,q=math.cos(t),math.sin(t);return np.array([(x+c*u-q*v,z+q*u+c*v) for u,v in((-w/2,-d/2),(w/2,-d/2),(w/2,d/2),(-w/2,d/2))])
def tile(job):
    """roofs whose middle lies in this square of 512 m"""
    pic,roof,W,D,town,tx,tz=job;sys.path.insert(0,os.path.dirname(os.path.dirname(os.path.abspath(__file__))));from roofs import best
    A=4096;m=40;P=np.load(roof,mmap_mode='r');n=P.shape[0];C=.8;x0,z0=-A+tx*512-m,-A+tz*512-m;i0,j0=max(0,int(round((x0+A)/C))),max(0,int(round((z0+A)/C)));i1,j1=min(n,int(round((x0+512+2*m+A)/C))),min(n,int(round((z0+512+2*m+A)/C)));X0,Z0=-A+i0*C,-A+j0*C
    S=np.asarray(P[j0:j1,i0:i1]).astype('f4')/255-.5
    if (S>0).sum()<22:return []
    I=np.load(pic,mmap_mode='r');g=clean(np.asarray(I[2*j0:2*j1,2*i0:2*i1]),X0,Z0,np.load(D)).mean(2);ref=ni.percentile_filter(g[::5,::5],70,size=15);rel=g/np.maximum(ni.zoom(ref,(g.shape[0]/ref.shape[0],g.shape[1]/ref.shape[1]),order=1),20);rel=gf(rel,.7)
    im=Image.new('L',S.shape[::-1]);dr=ImageDraw.Draw(im)
    for p,hw,k in streets(W):
        if p[:,0].max()>X0 and p[:,0].min()<X0+(i1-i0)*C and p[:,1].max()>Z0 and p[:,1].min()<Z0+(j1-j0)*C:dr.line([((x-X0)/C-.5,(z-Z0)/C-.5) for x,z in p],fill=1,width=max(1,int(round(2*(hw-.2)/C))))
    S=np.where(np.asarray(im)>0,-1,S);Sm=ni.gaussian_filter(S,.6);gz,gx=np.gradient(ni.gaussian_filter(S,1.));lab,k_=ni.label(ni.binary_opening(S>0,iterations=1));sl=ni.find_objects(lab);out=[]
    at=lambda F,x,z,c:ni.map_coordinates(F,[(z-Z0)/c-.5,(x-X0)/c-.5],order=1,mode='nearest')
    for k in range(k_):
        a=lab[sl[k]]==k+1;ar=a.sum()*C*C
        if ar<13:continue
        ys,xs=np.nonzero(a);ys+=sl[k][0].start;xs+=sl[k][1].start;cx,cz=X0+(xs.mean()+.5)*C,Z0+(ys.mean()+.5)*C
        if not(-A+tx*512<=cx<-A+tx*512+512 and -A+tz*512<=cz<-A+tz*512+512) or (IN[0]<cx<IN[2] and IN[1]<cz<IN[3])!=town:continue
        b=ni.binary_dilation(np.pad(a,2),iterations=2);yb,xb=np.nonzero(b);yb=np.clip(yb+sl[k][0].start-2,0,S.shape[0]-1);xb=np.clip(xb+sl[k][1].start-2,0,S.shape[1]-1);u,v=gx[yb,xb],gz[yb,xb];w=np.hypot(u,v);th=np.arctan2(v,u);T_=[math.atan2((w*w*np.sin(4*th)).sum(),(w*w*np.cos(4*th)).sum())/4]
        px,pz=X0+(xs+.5)*C,Z0+(ys+.5)*C
        if ar<420:
            r=np.array(shapely.MultiPoint(np.c_[px,pz]).minimum_rotated_rectangle.exterior.coords) if len(px)>3 else None
            if r is not None and len(r)>4:e=max((r[1]-r[0],r[2]-r[1]),key=lambda e:np.hypot(*e));T_.append(math.atan2(e[1],e[0]))
        bestof=None
        for t in T_:
            co,si=math.cos(t),math.sin(t);U,V=px*co+pz*si,-px*si+pz*co;u,v=np.arange(U.min()-1.6,U.max()+1.7,C),np.arange(V.min()-1.6,V.max()+1.7,C);uu,vv=np.meshgrid(u,v);G=at(S,uu*co-vv*si,uu*si+vv*co,C).astype('f4');b=best(G-.03,4,min(120,len(u)),4,min(120,len(v))) if len(u)>3 and len(v)>3 else (0,)
            if bestof is None or b[0]>bestof[0]:bestof=(b[0],t,u,v,G)
        _,t,u,v,G=bestof;co,si=math.cos(t),math.sin(t)
        for q in range(40):
            b=best(G-.03,4,min(120,len(u)),4,min(120,len(v))) if len(u)>3 and len(v)>3 else (0,)
            if b[0]<=0:break
            _,a0,a1,b0,b1=b;mp=float(G[a0:a1,b0:b1].mean()+.5);s_=[u[b0]-C/2,u[b1-1]+C/2,v[a0]-C/2,v[a1-1]+C/2];G[a0:a1,b0:b1]=-.6
            if (s_[1]-s_[0])*(s_[3]-s_[2])<13 or mp<.6:break
            for _ in range(2):          # every side to where the roof ends
                for j in range(4):
                    o=np.arange(-1.6,1.61,.2);sg=1 if j in(1,3) else -1;l=np.arange(s_[2]+.6,s_[3]-.5,.5) if j<2 else np.arange(s_[0]+.6,s_[1]-.5,.5)
                    if len(l)<2:continue
                    a_=s_[j]+sg*o[:,None];uu,vv=(np.broadcast_to(a_,(len(o),len(l))),np.broadcast_to(l,(len(o),len(l)))) if j<2 else (np.broadcast_to(l,(len(o),len(l))),np.broadcast_to(a_,(len(o),len(l))));f=at(Sm,uu*co-vv*si,uu*si+vv*co,C).mean(1);z=[i for i in range(len(o)-1) if f[i]>=0>f[i+1]]
                    if z:i=min(z,key=lambda i:abs(o[i]));s_[j]+=sg*(o[i]+.2*f[i]/(f[i]-f[i+1]+1e-9))
            w,d=s_[1]-s_[0],s_[3]-s_[2]
            if w<2.6 or d<2.6 or w*d<13:continue
            uc,vc=(s_[0]+s_[1])/2,(s_[2]+s_[3])/2;x,z=uc*co-vc*si,uc*si+vc*co;P4=corner(x,z,t,w,d);sh=[];D=np.arange(.4,3,.4)[:,None]
            for a_,b_ in zip(P4,np.roll(P4,-1,0)):
                e=b_-a_;l=np.hypot(*e);nn=np.array([e[1],-e[0]])/l;c_=nn@np.array(s)
                if c_>.3:f=np.arange(.6,l-.5,.5);p=a_+e*f[:,None]/l;sh+=[(c_,float(v)) for v in at(rel,p[:,0]+s[0]*D,p[:,1]+s[1]*D,.4).min(0)]
            uu,vv=np.meshgrid(np.arange(s_[0]+.5,s_[1]-.4,.4),np.arange(s_[2]+.5,s_[3]-.4,.4));r=at(rel,uu*co-vv*si,uu*si+vv*co,.4);W_=sum(a for a,_ in sh) or 1
            out.append([round(x,1),round(z,1),round(t,3),round(w,1),round(d,1),round(mp,2),round(sum(a*(v<.66) for a,v in sh)/W_,2),round(float(np.median(r)),2),round(float((r<.6).mean()),2),round(ar)])
    return out
def houses(pic,roof,W,D,out,town=0):
    from multiprocessing import Pool
    with Pool(4) as p:L=[r for q in p.imap_unordered(tile,[(pic,roof,W,D,bool(int(town)),i,j) for j in range(16) for i in range(16)]) for r in q if max(abs(r[0]),abs(r[1]))<4050]
    json.dump(L,open(out,'w'));q=np.array([r[:10] for r in L]);print(len(L),'roofs, area',round((q[:,3]*q[:,4]).sum()),'with a shadow',int((q[:,6]>=.6).sum()),'sizes',np.histogram(q[:,3]*q[:,4],[13,20,30,45,70,110,200,400,9000])[0].tolist(),round(time.time()-t0))
def look(job):
    """what tells a house from a bright patch of earth: how sharp its four sides are, what lies around it"""
    pic,roof,road,D,L=job;B=np.load(pic,mmap_mode='r');P=np.load(roof,mmap_mode='r');Q=np.load(road,mmap_mode='r');D=np.load(D);o=[]
    for r in L:
        x,z,t,w,d=r[:5];h=math.hypot(w,d)/2+7;i0,j0=max(0,int((x-h+4096)/ST)),max(0,int((z-h+4096)/ST));I=np.asarray(B[j0:j0+int(2*h/ST),i0:i0+int(2*h/ST)]);X0,Z0=-4096+i0*ST,-4096+j0*ST;I=clean(I,X0,Z0,D);g=I.mean(2);ref=np.percentile(g,70);g=gf(g,.6);red=gf(I[...,0]-I[...,2],1);gr=gf(2*I[...,1]-I[...,0]-I[...,2],1);co,si=math.cos(t),math.sin(t)
        a0,b0=max(0,int((z-h+4096)/.8)),max(0,int((x-h+4096)/.8));p8,q8=(np.asarray(A[a0:a0+int(2*h/.8)+2,b0:b0+int(2*h/.8)+2]).astype('f4')/255 for A in(P,Q))
        at=lambda F,u,v:ni.map_coordinates(F,[(z+si*u+co*v-Z0)/ST-.5,(x+co*u-si*v-X0)/ST-.5],order=1,mode='nearest');a8=lambda F,u,v:ni.map_coordinates(F,[(z+si*u+co*v+4096)/.8-.5-a0,(x+co*u-si*v+4096)/.8-.5-b0],order=1,mode='nearest')
        uu,vv=np.meshgrid(np.linspace(-w/2+.5,w/2-.5,max(3,int(w/.6))),np.linspace(-d/2+.5,d/2-.5,max(3,int(d/.6))));c=at(g,uu,vv);sd=[];ou=[];pg=[];gg=[]
        for k in range(4):
            l,e=(w,d) if k<2 else (d,w);f=np.linspace(-l/2+.5,l/2-.5,max(3,int(l/.5)));q=np.array([-1.4,-.8,.6,1.,1.6,2.6,4.])[:,None]+e/2;sg=1 if k%2 else -1;uv=(np.broadcast_to(f,(7,len(f))),np.broadcast_to(sg*q,(7,len(f))));uv=uv if k<2 else uv[::-1];v=at(g,*uv);df=v[:2].mean(0)-v[2:5].mean(0);sd.append((float(np.median(df)),float((np.abs(df)>10).mean())));ou.append(float(np.median(v[3:])));pg.append(float(a8(p8,*uv)[3:].mean()));gg.append(float(at(gr,*uv)[3:].mean()))
        S_=sorted(sd,key=lambda a:-abs(a[0]));A_=[abs(a[0]) for a in S_];o.append([r[5],r[6],r[8],w,d,w*d,max(w,d)/min(w,d),*A_,sorted(a[1] for a in sd)[0],sorted(a[1] for a in sd)[1],float(np.mean([a[1] for a in sd])),float(np.median(c)),float(np.median(c)/ref),float(c.std()),float(np.median(at(red,uu,vv))),float(np.median(at(gr,uu,vv))),*sorted(ou)[::3],float(np.mean(ou)),*sorted(pg)[::3],float(np.mean(pg)),float(np.mean(gg)),max(gg),float(a8(q8,uu,vv).mean()),float(a8(p8,uu,vv).min()),r[9]/(w*d)])
    return o
def judge(pic,roof,road,D,town,W,list_,out):
    """learns from the town, where every house is known, which of the found roofs are houses; adds the likeness to every record"""
    from multiprocessing import Pool;from sklearn.ensemble import HistGradientBoostingClassifier as HG
    T,L=json.load(open(town)),json.load(open(list_));L=[r for r in L if max(abs(r[0]),abs(r[1]))<4050];al=T+L;ch=[al[i:i+250] for i in range(0,len(al),250)]
    with Pool(4) as p:F=np.array([f for q in p.imap(look,[(pic,roof,road,D,c) for c in ch]) for f in q])
    H=json.load(open(W+'/houses.json'));J=json.load(open(W+'/places.json'));drop=set(J['drop']);B=[]
    for h in [h for i,h in enumerate(H) if h and i not in drop]+J['add']:c,q=math.cos(h[2]),math.sin(h[2]);dx=h[10] if len(h)>10 else 0;B.append(shapely.Polygon(corner(h[0]+c*dx-q*h[7],h[1]+q*dx+c*h[7],h[2],h[5],h[6])))
    B+=[shapely.Polygon(q['p']).buffer(0) for p in J['places'] for q in p['parts']];S_=shapely.STRtree(B);y=[]
    for r in T:
        g=shapely.Polygon(corner(*r[:5]));a=sum(B[j].intersection(g).area for j in S_.query(g));m=max((B[j].intersection(g).area/B[j].union(g).area for j in S_.query(g)),default=0);y.append(a>.62*g.area or m>.45)
    y=np.array(y);n=len(T);kf=np.arange(n)%5;pr=np.zeros(n);mk=lambda:HG(max_iter=140,max_leaf_nodes=12,min_samples_leaf=25,learning_rate=.07,l2_regularization=1.,random_state=1)
    for k in range(5):pr[kf==k]=mk().fit(F[:n][kf!=k],y[kf!=k]).predict_proba(F[:n][kf==k])[:,1]
    print('in the town',n,'found, houses',int(y.sum()),'told apart',round(float(((pr>.5)==y).mean()),3));q=mk().fit(F[:n],y).predict_proba(F[n:])[:,1]
    for r,v in zip(L,q):r.append(round(float(v),3))
    json.dump(L,open(out,'w'));print('around',len(L),[int((q>t).sum()) for t in(.2,.35,.5,.65,.8,.9)],round(time.time()-t0))
def quarter(job):
    """ways to the houses in one quarter of the map: from every house the easiest way to a street, over what looks like a track, round roofs and water; ways that meet become one"""
    road,W,HS,qx,qz=job;from skimage.graph import MCP_Geometric
    A=4096;C=1.6;n0=2560;m=240;R=np.load(road,mmap_mode='r');i0,j0=max(0,qx*n0-m),max(0,qz*n0-m);i1,j1=min(5120,(qx+1)*n0+m),min(5120,(qz+1)*n0+m);r=np.asarray(R[2*j0:2*j1,2*i0:2*i1]).astype('f4')/255;r=r.reshape(j1-j0,2,i1-i0,2).mean((1,3));X0,Z0=-A+i0*C,-A+j0*C;h_,w_=r.shape
    M=json.load(open(W+'/map.json'));px=lambda p:[((x-X0)/C-.5,(z-Z0)/C-.5) for x,z in p];inn=lambda x,z:X0<x<X0+w_*C and Z0<z<Z0+h_*C
    def ras(f):im=Image.new('L',(w_,h_));f(ImageDraw.Draw(im));return np.asarray(im)>0
    ST_=[(p,hw,k) for p,hw,k in streets(W) if p[:,0].max()>X0 and p[:,0].min()<X0+w_*C and p[:,1].max()>Z0 and p[:,1].min()<Z0+h_*C];RV=np.fromfile(W+'/rivers.bin','<f4').reshape(-1,3);o=0;RI=[]
    for hw,n in M['rivers']:RI.append((RV[o:o+n,:2].astype(float),hw));o+=n
    H=[(k,h) for k,h in enumerate(HS) if inn(h[0],h[1])];roofs=ras(lambda d:[d.polygon(px(corner(*h[:5])),fill=1) for _,h in H]);edge=ras(lambda d:[d.polygon(px(corner(h[0],h[1],h[2],h[3]+3,h[4]+3)),fill=1) for _,h in H])
    river=ras(lambda d:[d.line(px(p),fill=1,width=max(1,int(round(2*hw/C)))) for p,hw in RI if len(p)>1]);lake=ras(lambda d:[d.polygon(px(l[0] if isinstance(l[0][0],list) else l),fill=1) for l in ([q['r'] if isinstance(q,dict) else q[0] if isinstance(q[0][0],list) else q for q in M['lakes']])]) if M['lakes'] else np.zeros_like(river)
    way=ras(lambda d:[d.line(px(p),fill=1,width=1) for p,hw,k in ST_ if len(p)>1]);wide=ras(lambda d:[d.line(px(p),fill=1,width=max(1,int(round(2*hw/C)))) for p,hw,k in ST_ if len(p)>1])
    c=1/(.09+np.clip(gf(r,.5),0,1))+edge*4+river*14;c[wide]=1;c[roofs]=70;c[lake]=400;c[way]=.9;mc=MCP_Geometric(c.astype('f8'));cum,_=mc.find_costs(np.argwhere(way));dist=ni.distance_transform_edt(~wide)*C;used=np.zeros(c.shape,bool)|way;out=[];todo=[]
    for k,h in H:
        if not(-A+qx*n0*C<=h[0]<-A+(qx+1)*n0*C and -A+qz*n0*C<=h[1]<-A+(qz+1)*n0*C) or len(h)>5 and h[5]:continue
        b=None
        for u in range(4):          # the easiest spot before one of its sides
            P=corner(h[0],h[1],h[2],h[3]+5.4,h[4]+5.4);e=(P[u]+P[(u+1)%4])/2;i,j=int((e[0]-X0)/C),int((e[1]-Z0)/C)
            if 0<=i<w_ and 0<=j<h_ and not roofs[j,i] and (b is None or cum[j,i]<b[0]):b=(float(cum[j,i]),j,i)
        d=float(dist[min(h_-1,max(0,int((h[1]-Z0)/C))),min(w_-1,max(0,int((h[0]-X0)/C)))])-min(h[3],h[4])/2
        if b is None or not np.isfinite(b[0]):out.append((k,None,d,0));continue
        todo.append((b[0],k,b[1],b[2],d))
    for cost,k,j,i,d in sorted(todo):
        if d<(26 if IN[0]<HS[k][0]<IN[2] and IN[1]<HS[k][1]<IN[3] else 11):continue     # in the town itself the lanes are traced; only what lies off them
        T_=mc.traceback((j,i))[::-1];q=[]
        for y,x in T_:
            q.append((y,x))
            if used[y,x]:break
        if len(q)*C<9:continue
        for y,x in q:used[y,x]=True
        y,x=np.array(q).T;pr=float(np.mean(r[y,x]));p=np.c_[X0+(x+.5)*C,Z0+(y+.5)*C];out.append((k,p.round(1).tolist(),round(d,1),round(pr,2)))
    return out
def ways(road,W,list_,out):
    """list_: [x,z,t,w,d] of all houses (a sixth value 1: in the way, but needs no way of its own) → ways [house, half width, points, how much it looks like a track]; the first point lies before the house"""
    from multiprocessing import Pool
    sys.path.insert(0,os.path.dirname(os.path.dirname(os.path.abspath(__file__))));import lanes
    HS=json.load(open(list_))
    with Pool(4) as p:L=[w for q in p.map(quarter,[(road,W,HS,i,j) for i in(0,1) for j in(0,1)]) for w in q]
    Q=np.load(road,mmap_mode='r').astype('f4')/255;res=[];lost=[]
    for k,p,d,pr in L:
        if p is None:lost.append(k);continue
        p=np.array(p);s_=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];n=max(3,int(s_[-1]/2)+1);t=np.linspace(0,s_[-1],n);p=np.c_[np.interp(t,s_,p[:,0]),np.interp(t,s_,p[:,1])];lin=p[0]+(p[-1]-p[0])*(t/s_[-1])[:,None];D=p-lin;D=np.r_[-D[1:][::-1],D,-D[:-1][::-1]];p=lin+gf(D,(1.8,0))[n-1:2*n-1]
        e=lanes.Piece(p,1.5,Q,-4096,-4096)
        if len(e.q)>6:f=np.clip(e.path(0.,None),-3,3);p=np.c_[e.x,e.z]+e.n*gf(f,1.5,mode='nearest')[:,None]
        O_=np.arange(-4,4.1,.4);V=ni.map_coordinates(Q,[(e.z[:,None]+e.n[:,1:]*O_+4096)/.8-.5,(e.x[:,None]+e.n[:,:1]*O_+4096)/.8-.5],order=1);w=float(np.median((V>.5).sum(1))*.2);l=shapely.LineString(p).simplify(.35);res.append([k,round(float(np.clip(w,1.3,2.3)),1),[[round(x,1),round(z,1)] for x,z in l.coords],pr])
    json.dump(res,open(out,'w'));g=np.array([shapely.LineString(r[2]).length for r in res]);print(len(res),'ways,',round(g.sum()/1000,1),'km, plain to see',sum(r[3]>=.5 for r in res),'faint',sum(.3<=r[3]<.5 for r in res),'none seen',sum(r[3]<.3 for r in res),'cut off',len(lost),round(time.time()-t0))
def field(job):
    """the ground of one square of 512 m: how green and how pale it is, every 4 m, and the trees that stand there"""
    pic,D,W,hs,tx,tz=job;A=4096;m=24;x0,z0=-A+tx*512,-A+tz*512;B=np.load(pic,mmap_mode='r');i0,j0=max(0,int((x0-m+A)/ST)),max(0,int((z0-m+A)/ST));i1,j1=min(20480,int((x0+512+m+A)/ST)),min(20480,int((z0+512+m+A)/ST));X0,Z0=-A+i0*ST,-A+j0*ST;I=clean(np.asarray(B[j0:j1,i0:i1]),X0,Z0,np.load(D))
    gi=2*I[...,1]-I[...,0]-I[...,2];lm=I.mean(2);gs=gf(gi,2.2);l1=gf(lm,2.);dip=gf(lm,9)-l1;a,b=int((z0-Z0)/ST+.5),int((x0-X0)/ST+.5);k=lambda F:F[a:a+1280,b:b+1280].reshape(128,10,128,10).mean((1,3));im=Image.new('L',lm.shape[::-1]);d=ImageDraw.Draw(im);px=lambda p:[((x-X0)/ST,(z-Z0)/ST) for x,z in p]
    for h in json.load(open(hs)):
        if X0-40<h[0]<X0+600 and Z0-40<h[1]<Z0+600:d.polygon(px(corner(h[0],h[1],h[2],h[3]+2.2,h[4]+2.2)),fill=1)
    for p,hw,_ in streets(W):
        if len(p)>1 and p[:,0].max()>X0 and p[:,0].min()<X0+600 and p[:,1].max()>Z0 and p[:,1].min()<Z0+600:d.line(px(p),fill=1,width=int(2*(hw+1.1)/ST))
    ok=(np.asarray(im)==0)&(gs>9)&(l1<112)&(dip>6.5);ok&=l1<=ni.minimum_filter(l1,17);zz,xx=np.nonzero(ok);T=[]
    for i,j in zip(xx,zz):
        x,z=X0+(i+.5)*ST,Z0+(j+.5)*ST
        if x0<=x<x0+512 and z0<=z<z0+512 and not(IN[0]<x<IN[2] and IN[1]<z<IN[3]):T.append((round(x*4),round(z*4),int(np.clip(42+dip[j,i]*1.7,45,100))))
    return tx,tz,np.clip((k(gs)-7)/24,0,1),np.clip((k(lm)-92)/80,0,1),T
def fields(pic,D,W,hs,out):
    """ground.bin: 4 m per byte, how green in the upper four bits, how pale in the lower four; trees.bin: x*4, z*4, size (16 bits each)"""
    from multiprocessing import Pool
    G=np.zeros((2,2048,2048));T=[]
    with Pool(4) as p:
        for tx,tz,g,l,t in p.imap_unordered(field,[(pic,D,W,hs,i,j) for j in range(16) for i in range(16)]):G[0,tz*128:tz*128+128,tx*128:tx*128+128]=g;G[1,tz*128:tz*128+128,tx*128:tx*128+128]=l;T+=t
    q=lambda a:np.round(np.clip(gf(a,.55),0,1)*15).astype('u1');(q(G[0])*16+q(G[1])).tofile(out+'/ground.bin');T.sort(key=lambda t:(t[1]//1024,t[0]//1024));np.array(T,'<i2').tofile(out+'/trees.bin');print('green',round(G[0].mean(),2),'pale',round(G[1].mean(),2),'trees',len(T),[os.path.getsize(out+'/'+f)//1024 for f in('ground.bin','trees.bin')],'KB',round(time.time()-t0))
def tones(pic,D,town,hs):
    """roof tone and brightness of houses [x,z,t,w,d], by the likeness of their colour in the cleaned picture to that of the town's houses, whose tones tones.py has read"""
    B=np.load(pic,mmap_mode='r');AD=np.load(D)
    def col(x,z,t,w,d):
        i0,j0=max(0,int((x+4096)/ST)-60),max(0,int((z+4096)/ST)-60);I=clean(np.asarray(B[j0:j0+120,i0:i0+120]),i0*ST-4096,j0*ST-4096,AD);u,v=np.meshgrid(np.linspace(-.34,.34,9)*w,np.linspace(-.34,.34,9)*d);c,q=math.cos(t),math.sin(t)
        i=((x+c*u-q*v+4096)/ST).astype(int)-i0;j=((z+q*u+c*v+4096)/ST).astype(int)-j0;f=I[j.clip(0,I.shape[0]-1),i.clip(0,I.shape[1]-1)].reshape(-1,3);L=f.mean(1);return np.median(f[L>=np.percentile(L,35)],0)
    A_=np.array([col(h[0]-math.sin(h[2])*h[7]+math.cos(h[2])*h[10],h[1]+math.cos(h[2])*h[7]+math.sin(h[2])*h[10],h[2],h[5],h[6]) for h in town]);k=np.array([h[11] for h in town]);l=np.array([h[12] for h in town]);C=np.array([col(*h[:5]) for h in hs])
    e=np.array([h[0]>3860 for h in hs]);
    if e.any():C[e]*=np.median(C[~e])/np.median(C[e])      # the strip in the east is another, darker picture
    o=[]
    for c in C:i=np.argsort(((A_-c)**2).sum(1))[:15];o.append((int(np.bincount(k[i]).argmax()),round(float(l[i].mean()),2)))
    return o
def put(base,W,js):
    """houses.json: the town's own houses (base) and those of around.json, each turned with its front to the nearest street"""
    H=[h for h in json.load(open(base)) if IN[0]<h[0]<IN[2] and IN[1]<h[1]<IN[3]];n=len(H);S_=[p for p,_,_ in streets(W) if len(p)>1];ts=shapely.STRtree([shapely.LineString(p) for p in S_])
    for x,z,t,w,d,k,b in json.load(open(js))['houses']:
        c=shapely.Point(x,z);l=ts.geometries[ts.nearest(c)];q=l.interpolate(l.project(c));e=np.array([q.x-x,q.y-z]);r=max(range(4),key=lambda r:-math.sin(t+r*math.pi/2)*e[0]+math.cos(t+r*math.pi/2)*e[1]);t=t+r*math.pi/2
        if r%2:w,d=d,w
        H.append([round(x,1),round(z,1),round(math.remainder(t,2*math.pi),3),0.,0.,w,d,0.,1,0,0.,k,b])
    json.dump(H,open(W+'/houses.json','w'),separators=(',',':'),ensure_ascii=False);print('houses of the town',n,'around it',len(H)-n)
if __name__=='__main__':
    if sys.argv[1]=='air':air(*sys.argv[2:4])
    elif sys.argv[1]=='learn':learn(*sys.argv[2:6])
    elif sys.argv[1]=='see':
        for f in sys.argv[4:6]:
            if not os.path.exists(f):n=np.load(sys.argv[2],mmap_mode='r').shape[0]//2;np.lib.format.open_memmap(f,'w+','u1',(n,n)).flush()
        see(*sys.argv[2:7],*map(int,sys.argv[7:9]))
    elif sys.argv[1]=='houses':houses(*sys.argv[2:8])
    elif sys.argv[1]=='judge':judge(*sys.argv[2:10])
    elif sys.argv[1]=='ways':ways(*sys.argv[2:6])
    elif sys.argv[1]=='put':put(*sys.argv[2:5])
    elif sys.argv[1]=='fields':fields(*sys.argv[2:7])
