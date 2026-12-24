"""Makes the people of the town: bodies, clothes, faces, skeleton weights, one picture per person type and the motion clips.
   MH = MakeHuman 1.1.1 data folder, MHT = its targets as text, CMU = folder with the mocap bvh files.   python3 tools/people.py [type ...]"""
import numpy as np,os,sys,json,subprocess
from PIL import Image,ImageFilter
import mh
from mh import MH,WEI,Cloth,BONES
HERE=os.path.dirname(os.path.abspath(__file__));OUT=os.environ.get('POUT') or os.path.join(HERE,'../app/src/main/assets/www/people');TMP=os.environ.get('PTMP','/tmp/people');os.makedirs(TMP,exist_ok=True)
rng=np.random.default_rng(7);WEB=int(os.environ.get('PWEB',512))
sm=lambda a,b,x:(lambda t:t*t*(3-2*t))(np.clip((x-a)/(b-a+1e-12),0,1));mix=lambda a,b,t:a+(b-a)*t
tri=lambda F:F if F.shape[1]==3 else np.concatenate([F[:,[0,1,2]],F[:,[0,2,3]]])
def vnorm(P,F):
    T=tri(F);n=np.zeros_like(P);f=np.cross(P[T[:,1]]-P[T[:,0]],P[T[:,2]]-P[T[:,0]])
    for q in range(3):np.add.at(n,T[:,q],f)
    return n/(np.linalg.norm(n,axis=1,keepdims=True)+1e-12)
def graph(n,F):
    """neighbour sums for smoothing"""
    import scipy.sparse as sp
    E=np.concatenate([F[:,[i,(i+1)%F.shape[1]]] for i in range(F.shape[1])]);E=np.unique(np.sort(E,1),axis=0);A=sp.coo_matrix((np.ones(len(E)),(E[:,0],E[:,1])),(n,n));A=(A+A.T).tocsr();d=np.asarray(A.sum(1)).ravel();return A,np.maximum(d,1)
def relax(P,F,k,w=.5,lock=None):
    A,d=graph(len(P),F);P=P.copy()
    for _ in range(k):
        q=mix(P,A@P/d[:,None],w)
        if lock is not None:q[lock]=P[lock]
        P=q
    return P
def used(P,F,*a):
    """keep only the points that faces use"""
    u,i=np.unique(F,return_inverse=True);return (P[u],i.reshape(F.shape))+tuple(q[u] for q in a)
# ── painting: what lies under every pixel of a part's picture ──
def bake(P,F,uv,FT,N,extra=None,ss=1):
    """position and normal of the surface for each pixel of an N×N picture"""
    n=N*ss;T=tri(F);TT=tri(FT);nr=vnorm(P,F);A=np.concatenate([P,nr]+([extra] if extra is not None else []),1);o=np.zeros((n,n,A.shape[1]),'f4');hit=np.zeros((n,n),bool);U=uv.copy();U[:,1]=1-U[:,1];U=U*n-.5
    for a,b in zip(T,TT):
        p=U[b];x0,y0=np.floor(p.min(0)).astype(int);x1,y1=np.ceil(p.max(0)).astype(int);x0=max(x0,0);y0=max(y0,0);x1=min(x1,n-1);y1=min(y1,n-1)
        if x1<x0 or y1<y0:continue
        X,Y=np.meshgrid(np.arange(x0,x1+1),np.arange(y0,y1+1));d=(p[1,0]-p[0,0])*(p[2,1]-p[0,1])-(p[2,0]-p[0,0])*(p[1,1]-p[0,1])
        if abs(d)<1e-9:continue
        u=((X-p[0,0])*(p[2,1]-p[0,1])-(p[2,0]-p[0,0])*(Y-p[0,1]))/d;v=((p[1,0]-p[0,0])*(Y-p[0,1])-(X-p[0,0])*(p[1,1]-p[0,1]))/d;m=(u>=-.02)&(v>=-.02)&(u+v<=1.02)
        if not m.any():continue
        w=np.stack([1-u-v,u,v],-1)[m];o[Y[m],X[m]]=w@A[a];hit[Y[m],X[m]]=True
    return o,hit
def spread(im,hit,k=12):
    """let colours run over the edge of the painted area so that seams stay invisible"""
    from scipy import ndimage as nd
    i=nd.distance_transform_edt(~hit,return_distances=False,return_indices=True);return im[i[0],i[1]]
def noise(P,f,s=0,o=3):
    """smooth 3D noise in −1…1"""
    P=np.asarray(P,'f8')*f;r=0;a=1;t=0
    def h(i):n=(i[...,0]*73856093)^(i[...,1]*19349663)^(i[...,2]*83492791)^(s*2654435761&0x7fffffff);n=(n^(n>>13))*1274126177&0x7fffffff;return ((n^(n>>16))&0xffff)/65535.
    for q in range(o):
        i=np.floor(P).astype('i8');f_=P-i;w=f_*f_*(3-2*f_);v=0
        for c in range(8):
            d=np.array([c&1,c>>1&1,c>>2&1]);v=v+h(i+d)*np.prod(np.where(d,w,1-w),-1)
        r=r+a*(v*2-1);t+=a;a*=.5;P=P*2.03+17.1
    return r/t
def nmap(H,sc,hit=None):
    """height (metres) → normal picture (0…1)"""
    gx=np.gradient(H,axis=1)*sc;gy=np.gradient(H,axis=0)*sc;l=np.sqrt(gx*gx+gy*gy+1);return np.stack([-gx/l*.5+.5,gy/l*.5+.5],-1)
hexc=lambda h:np.array([int(h[i:i+2],16)/255 for i in(1,3,5)])
load=lambda f,mode='RGB':np.asarray(Image.open(f).convert(mode)).astype('f4')/255

# ── parts ──
class Part:
    def __init__(s,P,F,uv,FT,W,im,nm=None,size=(256,256),tint=0,rough=.85,crop=(0,0,1,1),name='',cut=False,far=2):
        s.P,s.F,s.uv,s.FT,s.W,s.im,s.nm,s.size,s.tint,s.rough,s.crop,s.name,s.cut,s.far=P,F,uv,FT,W,im,nm,size,tint,rough,crop,name,cut,far;s.near=0;s.nr=None;s.lock=0
def rgba(a):return a if a.shape[2]==4 else np.concatenate([a,np.ones(a.shape[:2]+(1,),'f4')],2)
def cropim(a,c):h,w=a.shape[:2];return a[int(round((1-c[3])*h)):int(round((1-c[1])*h)),int(round(c[0]*w)):int(round(c[2]*w))]
def cloth(path,V,size,pic=None,tint=0,rough=.85,col=None,name='',cut=False,ao=.8,sat=1,gain=1,far=2):
    C=Cloth(path);P=C.fit(V);W=(WEI[C.R]*C.W[...,None]).sum(1);W=np.maximum(W,0);W/=W.sum(1,keepdims=True);im=rgba(load(pic or C.file('diffuseTexture'),'RGBA'));n=C.file('normalmapTexture');a=C.file('aomapTexture')
    if a and os.path.exists(a) and ao:q=load(a,'L');q=np.asarray(Image.fromarray((q*255).astype('u1')).resize(im.shape[1::-1]))/255.;im[...,:3]*=mix(1,q[...,None],ao)
    if sat!=1:g=im[...,:3].mean(2,keepdims=True);im[...,:3]=np.clip(mix(g,im[...,:3],sat),0,1)
    im[...,:3]=np.clip(im[...,:3]*np.array(gain),0,1)
    if col is not None:im=col(im)
    nm=load(n)[...,:2] if n and os.path.exists(n) else None
    return Part(P,C.F,C.uv,C.FT,W,im,nm,size,tint,rough,name=name or C.name,cut=cut,far=far),C.dele
BF,BFT=mh.faces('body');_u=mh.UV0[BFT].mean(1);HEADF=(_u[:,0]>.62)&(_u[:,1]>.13)&(_u[:,1]<.87);HANDF=(_u[:,1]<.2)&(_u[:,0]>.355)&(_u[:,0]<.77)&~HEADF;TORSF=(_u[:,1]>.12)&(_u[:,0]<.63)&~HANDF
HC=(.63,.135,.995,.865);FC=(.765,.29,.995,.71);AC=(0,.72,.76,.985);DC=(.355,.008,.77,.2)
LM=dict(tip=297,sub=343,lipt=362,lipm=493,lipb=492,chinf=5211,chinb=780)
SK=MH+'/skins/textures/'
def head_paint(V,skin,tone,size,HC=HC,m=HEADF,beard=0,must=0,bcol='#17120f',grey=0,scalp=1,mw=1,young=0,buzz=0,lips=None,fringe=0):
    """head picture: skin plus moustache, stubble and shorn hair, painted by position on the face"""
    w,h=size;im=cropim(load(SK+skin),HC);im=np.asarray(Image.fromarray((im*255).astype('u1')).resize((w,h),Image.LANCZOS)).astype('f4')/255;uv=(mh.UV0-np.array(HC[:2]))/(np.array(HC[2:])-np.array(HC[:2]))
    S=2;big=bake(V,BF[m],uv,BFT[m],1,None) if 0 else None
    P,hit=bake2(V,BF[m],uv,BFT[m],w,h);p=P[...,:3];L={k:V[i] for k,i in LM.items()};im=np.clip(im*np.array(tone),0,1);x=np.abs(p[...,0]);y=p[...,1];z=p[...,2];bc=mix(hexc(bcol),hexc('#c9c4bc'),grey)
    J=mh.joints(V);hc=J[5].mean(0);unit=(L['tip'][1]-L['chinf'][1])/.65
    hair=noise(p*np.array([1,.35,1]),26,3)*.5+.5;fine=noise(p,60,5)*.5+.5
    if beard or must:
        mid=mix(L['sub'][1],L['lipt'][1],.62);mhw=.33*unit*mw
        up=mid+.055*unit-(x/mhw)**2*.075*unit;dn=L['lipt'][1]+.012*unit-(x/mhw)**2*.17*unit-.0*unit
        ms=sm(-.028,.012,(up-y)/unit)*sm(-.022,.02,(y-dn)/unit)*(1-sm(.82,1.12,x/mhw))*(z>L['lipm'][2]-.45*unit)
        zq=np.clip((z-hc[2]-.12*unit)/(L['lipm'][2]-.2*unit-hc[2]-.12*unit),0,1);jaw=mix(L['sub'][1]+.22*unit,L['lipm'][1]-.02*unit,zq**.62);bd=sm(.05,-.1,(y-jaw)/unit)*sm(L['chinb'][1]-.42*unit,L['chinb'][1]-.02*unit,y)*sm(-.18*unit,.12*unit,z-hc[2]-.02*unit);lip=(1-sm(.24,.31,x/unit))*sm(L['lipb'][1]-.03*unit,L['lipb'][1]+.02*unit,y)*(1-sm(L['lipt'][1]-.02*unit,L['lipt'][1]+.02*unit,y));bd=bd*(1-lip)
        a=np.clip(bd*beard*(.55+.75*hair),0,.93)*(1-(ms>.2)*.0);b=np.clip(ms*must*(.72+.5*hair),0,.97);c=bc*(.75+.5*fine[...,None])
        im=mix(im,c,np.maximum(a,b)[...,None])
    if buzz or fringe:
        ey=V[np.unique(mh.faces('joint-l-eye')[0])].mean(0);un=unit;hl=ey[1]+(.98 if fringe else .74)*un-(x/(.95*un))**2*.10*un;fr=sm(-.03*un,.05*un,y-hl+.05*un*hair);te=sm(.0,.26*un,hc[2]+(-.3 if fringe else .66)*un-z+.10*un*hair)*sm(ey[1]-.30*un,ey[1]-.1*un,y);bk=sm(hc[2]+.0*un,hc[2]-.12*un,z)*sm(L['chinb'][1]+.30*un,L['chinb'][1]+.62*un,y+.10*un*hair);a=np.clip(np.maximum(np.maximum(fr,te),bk),0,1)*np.clip((buzz or fringe)*(.92+.3*hair),0,1);im=mix(im,bc*(.7+.6*fine[...,None]),a[...,None])
    if lips is not None:
        m=(1-sm(.20,.27,x/unit))*sm(L['lipb'][1]-.03*unit,L['lipb'][1]+.02*unit,y)*(1-sm(L['lipt'][1]-.03*unit,L['lipt'][1]+.015*unit,y))*(z>L['lipm'][2]-.4*unit);im=mix(im,im*np.array(lips),m[...,None])
    g=(im@[.3,.5,.2])[...,None];im=np.clip(mix(g,im,.84)*np.array([.99,1.0,1.03]),0,1);return np.where(hit[...,None],im,spread(im,hit) if (~hit).any() else im),P,hit
def relief(im,P,hit):
    """wrinkles, lips and pores out of the picture"""
    from scipy import ndimage as nd
    l=im[...,:3]@[.3,.5,.2];l=np.where(hit,l,l[hit].mean());a=nd.gaussian_filter(l,.7)-nd.gaussian_filter(l,5);b=nd.gaussian_filter(l,1.6)-nd.gaussian_filter(l,12);h=np.clip(a,-.08,.08)*.9+np.clip(b,-.1,.1)*.9+noise(P[...,:3],34,8,2)*.012;return nmap(h,3.2)
def decal(im,P,hit,part,reach,gain=1,soft=1):
    """print a thin card (brows, lashes) on the skin below it"""
    from scipy.spatial import cKDTree
    T=tri(part.F);TT=tri(part.FT);r=[];uv=[];n=26
    for i in range(n):
        for j in range(n-i):
            a,b=(i+.33)/n,(j+.33)/n;w=np.array([1-a-b,a,b]);r.append(np.einsum('k,tkd->td',w,part.P[T]));uv.append(np.einsum('k,tkd->td',w,part.uv[TT]))
    r=np.concatenate(r);uv=np.concatenate(uv);k=hit&(np.abs(P[...,0])<np.abs(r[:,0]).max()+.05)&(P[...,1]>r[:,1].min()-.05)&(P[...,1]<r[:,1].max()+.05)&(P[...,2]>r[:,2].min()-.3);d,i=cKDTree(r).query(P[k][:,:3]);q=uv[i];h,w=part.im.shape[:2];src=part.im;x=np.clip((q[:,0]*w).astype(int),0,w-1);y=np.clip(((1-q[:,1])*h).astype(int),0,h-1);c=src[y,x];a=c[:,3:]*(1-sm(reach*.6,reach,d))[:,None]*gain;im=im.copy();im[k]=mix(im[k],c[:,:3],np.clip(a,0,1));return im
def bake2(P,F,uv,FT,w,h,extra=None):
    """bake into a picture that is not square"""
    k=max(w,h);u=uv.copy();u[:,0]*=w/k;u[:,1]=1-(1-u[:,1])*h/k;o,hit=bake(P,F,u,FT,k,extra);return o[:h,:w],hit[:h,:w]
def skin(V,hide,t,cards=()):
    out=[];hd=np.zeros(len(V),bool);hd[list(hide)]=True;vis=~hd[BF].all(1);fc=t.get('hood');HC_=FC if fc else HC;hf=HEADF&((V[BF][...,2].mean(1)>mh.joints(V)[5].mean(0)[2]-.05)&(mh.UV0[BFT][...,0].min(1)>FC[0])&(mh.UV0[BFT][...,1].min(1)>FC[1])&(mh.UV0[BFT][...,1].max(1)<FC[3]) if fc else True);hs=t.get('hs',(300,548) if fc else (384,752));im,_,_=head_paint(V,t['skin'],t['tone'],hs,HC_,hf,**t.get('face',{}));P_,h_=_,None
    for c_,r_,g_ in cards:P_,h_=bake2(V,BF[hf],(mh.UV0-np.array(HC_[:2]))/(np.array(HC_[2:])-np.array(HC_[:2])),BFT[hf],*hs) if h_ is None else (P_,h_);im=decal(im,P_,h_,c_,r_,g_)
    if cards:im=np.where(h_[...,None],im,spread(im,h_&(P_[...,1]>V[LM['chinb'],1]-.5)))
    full=np.clip(load(SK+t['skin'])*np.array(t['tone']),0,1);g_=(full@[.3,.5,.2])[...,None];full=np.clip(mix(g_,full,.84)*np.array([.99,1.0,1.03]),0,1);nm_=relief(im,P_ if P_ is not None else bake2(V,BF[hf],(mh.UV0-np.array(HC_[:2]))/(np.array(HC_[2:])-np.array(HC_[:2])),BFT[hf],*hs)[0],h_ if h_ is not None else np.ones(im.shape[:2],bool))
    for m,c,s,nm in((hf,HC_,hs,'head'),(HANDF,DC,(384,178),'hand'),(TORSF,AC,(256,90),'arm')):
        k=m&vis
        if nm=='arm':k&=(mh.UV0[BFT][...,1].min(1)>.73)
        if not k.any():continue
        out.append(Part(V,BF[k],mh.UV0,BFT[k],WEI,rgba(im if nm=='head' else cropim(full,c)),nm_ if nm=='head' else relief(cropim(full,c),np.zeros(cropim(full,c).shape),np.ones(cropim(full,c).shape[:2],bool)),s,0,.62,c if nm!='head' else c,nm,far=2 if nm!='arm' else 1))
    return out
def pack(parts,N):
    """best short side fit over the largest free boxes"""
    for key in(lambda p:max(p.size),lambda p:p.size[0]*p.size[1],lambda p:p.size[1],lambda p:p.size[0]):
        for fit in(0,1,2):
            free=[(0,0,N,N)];R={}
            for i in sorted(range(len(parts)),key=lambda i:-key(parts[i])):
                w,h=parts[i].size[0]+4,parts[i].size[1]+4;c=[((min(W-w,H-h),max(W-w,H-h)) if fit==0 else (y,x) if fit==1 else (x,y),x,y) for x,y,W,H in free if W>=w and H>=h]
                if not c:break
                _,x,y=min(c);R[i]=(x+2,y+2);n=[]
                for a,b,W,H in free:
                    if a>=x+w or b>=y+h or a+W<=x or b+H<=y:n.append((a,b,W,H));continue
                    if a<x:n.append((a,b,x-a,H))
                    if a+W>x+w:n.append((x+w,b,a+W-x-w,H))
                    if b<y:n.append((a,b,W,y-b))
                    if b+H>y+h:n.append((a,y+h,W,b+H-y-h))
                n=list(set(n));free=[q for q in n if not any(o!=q and o[0]<=q[0] and o[1]<=q[1] and o[0]+o[2]>=q[0]+q[2] and o[1]+o[3]>=q[1]+q[3] for o in n)]
            if len(R)==len(parts):return R
    raise SystemExit('atlas full: '+str([(p.name,p.size) for p in parts]))
def assemble(parts,N=0):
    """one mesh and two pictures out of all parts"""
    for N in ((N,) if N else (1024,1152,1280,1408,1536)):
        try:R=pack(parts,N);break
        except SystemExit:
            if N==1536:raise
    A=np.zeros((N,N,4),'f4');A[...,:3]=.35;B=np.zeros((N,N,3),'f4');B[...]=(.5,.5,.8);cov=np.zeros((N,N),bool);PP=[];NN=[];UU=[];WW=[];TT=[];FF=[];SS=[];LL=[];o=0
    for i,p in enumerate(parts):
        x,y=R[i];w,h=p.size;c=p.crop;im=p.im if p.name=='head' or c==(0,0,1,1) or p.im.shape[1]<1500 else p.im
        q=np.clip(im,0,1);pm=q[...,:3]*q[...,3:]if p.cut else q[...,:3];rs=lambda a:np.asarray(Image.fromarray((np.clip(a,0,1)*255+.5).astype('u1')).resize((w,h),Image.LANCZOS if a.shape[1]<w*3 else Image.BOX)).astype('f4')/255
        if p.cut:al=rs(np.repeat(q[...,3:],3,2))[...,:1];col=rs(pm)/np.maximum(al,1e-3);hit=al[...,0]>.12;col=np.clip(np.where(hit[...,None],col,spread(col,hit)),0,1) if hit.any() else col
        else:al=np.ones((h,w,1),'f4');col=rs(pm)
        A[y:y+h,x:x+w]=np.concatenate([col,al],2);cov[y:y+h,x:x+w]=True
        n=rs(np.concatenate([p.nm,np.ones(p.nm.shape[:2]+(1,))],2))[...,:2] if p.nm is not None else np.full((h,w,2),.5,'f4');B[y:y+h,x:x+w]=np.concatenate([n,np.full((h,w,1),p.rough,'f4')],2)
        T,TF=tri(p.F),tri(p.FT);k=np.stack([T.ravel(),TF.ravel()],1);u,inv=np.unique(k,axis=0,return_inverse=True);n_=vnorm(p.P,p.F) if p.nr is None else p.nr;LL.append(np.full(len(u),p.lock));PP.append(p.P[u[:,0]]);NN.append(n_[u[:,0]]);q=(p.uv[u[:,1]]-np.array(c[:2]))/(np.array(c[2:])-np.array(c[:2]));q=np.clip(q,.002,.998) if c!=(0,0,1,1) else np.clip(q,0,1)
        if p.uv.min()==0 and p.uv.max()==1 and not p.cut:q=1.5/np.array([w,h])+q*(1-3/np.array([w,h]))# closed charts keep off their neighbours
        UU.append(np.stack([(x+q[:,0]*w)/N,(y+(1-q[:,1])*h)/N],1));WW.append(p.W[u[:,0]]);TT.append(np.full(len(u),p.tint));SS.append(np.full(len(T),i));FF.append(inv.reshape(-1,3)+o);o+=len(u)
    if (~cov).any():
        A[...,:3]=np.where(cov[...,None],A[...,:3],spread(A[...,:3],cov));
    return dict(p=np.concatenate(PP)*.1,n=np.concatenate(NN),uv=np.concatenate(UU),w=np.concatenate(WW),t=np.concatenate(TT),f=np.concatenate(FF),s=np.concatenate(SS),A=A,B=B,far=[p.far for p in parts],near=[p.near for p in parts],lock=np.concatenate(LL))
def preview(name,M,off=0):
    """files for the little viewer"""
    b=bytearray();put=lambda a:(len(b),b.extend(a.tobytes()))[0];J=[dict(n=len(M['p']),ni=M['f'].size,p=put(M['p'].astype('f4')),i=put(M['f'].astype('u4')),no=put(M['n'].astype('f4')),uv=put(np.stack([M['uv'][:,0],1-M['uv'][:,1]],1).astype('f4')),tex=name+'_a.png',nm=name+'_n.png',al=.45,r=.8)]
    open(f'{TMP}/{name}.bin','wb').write(b);json.dump(J,open(f'{TMP}/{name}.json','w'));Image.fromarray((np.clip(M['A'],0,1)*255).astype('u1')).save(f'{TMP}/{name}_a.png');Z=np.concatenate([M['B'][...,:2],np.sqrt(np.clip(1-((M['B'][...,:2]*2-1)**2).sum(2,keepdims=True),0,1))*.5+.5],2);Image.fromarray((np.clip(Z,0,1)*255).astype('u1')).save(f'{TMP}/{name}_n.png')
# ── files for the game ──
def astc(a,srgb,block):
    """picture 0…1 (h,w,4) → every size down to 4 pixels, compressed"""
    import astc_encoder as ae
    from astc_encoder import ASTCConfig,ASTCContext,ASTCImage,ASTCProfile,ASTCSwizzle,ASTCType
    c=ASTCConfig(ASTCProfile.LDR_SRGB if srgb else ASTCProfile.LDR,block,block,1,60.);X=ASTCContext(c);o=[]
    lin=np.where(a<=.04045,a/12.92,((a+.055)/1.055)**2.4) if srgb else a;lin=np.concatenate([lin[...,:3],a[...,3:]],2)
    while True:
        h,w=lin.shape[:2];q=np.concatenate([np.where(lin[...,:3]<=.0031308,lin[...,:3]*12.92,1.055*np.maximum(lin[...,:3],1e-9)**(1/2.4)-.055),lin[...,3:]],2) if srgb else lin
        im=ASTCImage(ASTCType.U8,w,h,1,(np.clip(q,0,1)*255+.5).astype('u1').tobytes());o.append((w,h,X.compress(im,ASTCSwizzle.from_str('RGBA'))))
        if min(w,h)<=4:return o
        # colour of see-through pixels must not leak into the smaller sizes
        al=lin[...,3:];s=lambda z:z.reshape(h//2,2,w//2,2,-1).mean((1,3));A=s(al);lin=np.concatenate([np.where(A>1e-4,s(lin[...,:3]*al)/np.maximum(A,1e-4),s(lin[...,:3])),A],2)
def export(name,V,M,lods=(17000,.012,5200,.06,1500,.3)):
    os.makedirs(OUT,exist_ok=True);p=M['p'].astype('f4');n=M['n'].astype('f4');uv=M['uv'].astype('f4');far=np.array(M['far'])[M['s']];near=np.array(M['near'])[M['s']];b=bytearray();H=dict(lod=[],tex={});put=lambda a:(len(b),b.extend(a.tobytes()),b.extend(b'\0'*(-len(b)%4)))[0]
    q=np.argsort(-M['w'],1)[:,:4];w=np.take_along_axis(M['w'],q,1);w=w/w.sum(1,keepdims=True);w8=np.floor(w*255+.5).astype(int);w8[:,0]+=255-w8.sum(1)
    lo=p.min(0)-.01;sc=(p.max(0)+.01-lo)/65535
    for k in range(3):
        F=M['f'][(far>=k)&(near<=k)];u,i=np.unique(F,return_inverse=True);i=i.reshape(-1,3).astype('u4');at=np.concatenate([n[u],uv[u],np.zeros((len(u),3),'f4')],1).astype('f4');f0=f'{TMP}/{name}_{k}'
        open(f0+'.in','wb').write(np.array([len(u),i.size],'u4').tobytes()+p[u].tobytes()+at.tobytes()+i.tobytes()+M['lock'][u].astype('u4').tobytes());r=subprocess.run(['node',HERE+'/lod.mjs',f0+'.in',f0+'.out',os.environ['MESHOPT'],str(lods[k*2]+int(M['lock'][F[:,0]].sum())),str(lods[k*2+1])],capture_output=True,text=True)
        if r.returncode:raise SystemExit(r.stderr)
        z=np.frombuffer(open(f0+'.out','rb').read(),'u4');I=u[z[1:1+z[0]]];v,i=np.unique(I,return_inverse=True)
        # points in the order in which triangles use them
        first=np.full(len(v),-1);o=0
        for a in i.ravel():
            if first[a]<0:first[a]=o;o+=1
        order=np.argsort(first);v=v[order];i=first[i.ravel()].astype('u2');P=np.concatenate([np.round((p[v]-lo)/sc),np.zeros((len(v),1))],1).astype('u2')
        H['lod'].append(dict(v=len(v),i=len(i),p=put(P),n=put(np.concatenate([np.round(n[v]*127),M['t'][v][:,None]],1).astype('i1')),uv=put(np.round(np.clip(uv[v],0,1)*65535).astype('u2')),b=put(q[v].astype('u1')),w=put(w8[v].astype('u1')),x=put(i)))
        for e in('.in','.out'):os.remove(f0+e)
    N_=len(M['A']);A=np.concatenate([M['A'][...,:3],M['A'][...,3:]],2);B=np.concatenate([M['B'],np.ones(M['B'].shape[:2]+(1,))],2)
    for k,(a,s,bl) in dict(a=(A,True,6),n=(B.reshape(N_//2,2,N_//2,2,4).mean((1,3)) if N_>1024 else B,False,8)).items():H['tex'][k]=[[w_,h_,put(np.frombuffer(d,'u1')),len(d)] for w_,h_,d in astc(a,s,bl)]
    lum=lambda t:float((lambda S:(S@[.2126,.7152,.0722]).mean() if len(S) else .3)(np.concatenate([M['A'][np.clip((uv[M['t']==t][:,1]*N_).astype(int),0,N_-1),np.clip((uv[M['t']==t][:,0]*N_).astype(int),0,N_-1),:3]]) if (M['t']==t).any() else np.zeros((0,3))))
    J=mh.joints(V)*.1;H.update(n=name,lo=lo.tolist(),sc=sc.tolist(),h=float(V[np.unique(BF),1].max()/10),j=np.round(J[:,0],4).tolist(),e=np.round(J[:,1],4).tolist(),lum=[lum(1),lum(2)]);h=json.dumps(H,separators=(',',':')).encode();h+=b' '*(-len(h)%4)
    open(f'{OUT}/{name}.bin','wb').write(len(h).to_bytes(4,'little')+h+b)
    half=lambda a:Image.fromarray((np.clip(a,0,1)*255+.5).astype('u1')).resize((WEB,WEB),Image.LANCZOS);half(A).save(f'{OUT}/{name}_a.webp',quality=80,method=6,exact=True);half(B[...,:3]).save(f'{OUT}/{name}_n.webp',quality=80,method=6,exact=True);print(name,'%.2f m'%H['h'],[(l['v'],l['i']//3) for l in H['lod']],os.path.getsize(f'{OUT}/{name}.bin')//1024,'KB')
