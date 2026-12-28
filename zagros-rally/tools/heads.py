"""Very fine heads for people seen from near by (js/heads.js): skin with pores, brows and stubble hair by hair, cards for hair, beard and lashes, wet eyes, lids that blink.
   Same surroundings as people.py.   python3 tools/heads.py shared | <type ...>    → www/heads/{all.bin,hair.webp,<type>.bin,<type>.webp}"""
import sys
from PIL import ImageDraw
from people_types import *
from scipy import ndimage as nd
from scipy.spatial import cKDTree
HO=os.environ.get('HOUT') or os.path.join(HERE,'../app/src/main/assets/www/heads');os.makedirs(HO,exist_ok=True);N=1024
QF=BF[HEADF];QT=BFT[HEADF];HV=np.unique(QF);TQ,TT_=tri(QF),tri(QT)
_k=np.stack([TQ.ravel(),TT_.ravel()],1);UQ,_inv=np.unique(_k,axis=0,return_inverse=True);IDX=_inv.reshape(-1,3);VI=np.searchsorted(HV,UQ[:,0])
LASH=mh.Cloth(MH+'/eyelashes/eyelashes01')
def warp():
    """the picture gives most of its room to the face"""
    x=np.linspace(0,1,2001);b=lambda x,a,c,s:sm(a-s,a+s,x)*(1-sm(c-s,c+s,x));dx=1+3.3*b(x,.43,.86,.05);dy=1+3.6*b(x,.40,.64,.03)+.9*(b(x,.28,.40,.02)+b(x,.64,.76,.02))
    f=lambda d:(lambda c:(c-c[0])/(c[-1]-c[0]))(np.cumsum(d));fx,fy=f(dx),f(dy);return lambda a,b_:np.stack([np.interp(a,x,fx),np.interp(b_,x,fy)],-1)
_a=(mh.UV0-np.array(HC[:2]))/(np.array(HC[2:])-np.array(HC[:2]));WUV=.004+.992*warp()(_a[:,0],1-_a[:,1]);WUV[:,1]=1-WUV[:,1]
free=lambda f:dict(zip(f.__code__.co_freevars,[c.cell_contents for c in f.__closure__]))
def target(V,n,w=1):
    i,d=mh.target(n);V=V.copy();V[i]+=d*w;return V
def lids(V):return target(target(V,'expression/units/caucasian/eye-left-closure'),'expression/units/caucasian/eye-right-closure')
def mouth(V):return target(V,'expression/units/caucasian/mouth-open')
def strokes(P,hit,area,dens,dirs,ln,rng_,wid=1,jit=.35,S=2):
    """single hairs: dens = hairs per cm² for every pixel, dirs = where they lie in space, ln = length in mm"""
    p=(dens*area*100*hit).ravel();n=int(p.sum());im=Image.new('L',(N*S,N*S),0);d=ImageDraw.Draw(im)
    if n<1:return np.zeros((N,N),'f4')
    k=rng_.choice(len(p),n,p=p/p.sum());y,x=np.divmod(k,N);gx=np.gradient(P[...,:3],axis=1)[y,x];gy=np.gradient(P[...,:3],axis=0)[y,x];D=dirs[y,x]+rng_.normal(size=(n,3))*jit;D/=np.linalg.norm(D,axis=1,keepdims=True)+1e-9
    a=(gx*gx).sum(1);b=(gx*gy).sum(1);c=(gy*gy).sum(1);u=(gx*D).sum(1);v=(gy*D).sum(1);q=np.maximum(a*c-b*b,1e-14);L=(ln[y,x] if np.ndim(ln) else ln)*rng_.uniform(.6,1.25,n)*.01;U=np.clip(np.stack([(c*u-b*v)/q,(a*v-b*u)/q],1)*L[:,None],-26,26);o=np.stack([x,y],1)+rng_.random((n,2));bend=np.stack([-U[:,1],U[:,0]],1)*rng_.normal(size=(n,1))*.12;al=rng_.integers(120,256,n)
    for i in range(n):
        A,M_,B_=o[i]*S,(o[i]+U[i]*.5+bend[i])*S,(o[i]+U[i])*S;d.line([tuple(A),tuple(M_)],fill=int(al[i]),width=wid+(1 if al[i]>215 else 0));d.line([tuple(M_),tuple(B_)],fill=int(al[i]*.8),width=wid)
    return np.asarray(im.resize((N,N),Image.BOX)).astype('f4')/255
def dots(P,hit,area,per_mm2,r_):
    p=(per_mm2*area*1e4*hit).ravel();n=int(p.sum());k=r_.choice(len(p),n,p=p/p.sum());o=np.zeros(N*N,'f4');np.add.at(o,k,r_.uniform(.4,1,n));return nd.gaussian_filter(o.reshape(N,N),.75)*4.2
def paint(V,t,seed):
    r_=np.random.default_rng(seed);f=t.get('face',{});P,hit=bake(V,QF,WUV,QT,N,None);src=load(SK+t['skin']);h,w=src.shape[:2]
    # where in the original picture every pixel lies
    uvs=np.zeros((N,N,2),'f4');U=WUV.copy();U[:,1]=1-U[:,1];U=U*N-.5
    for b in TT_:
        p=U[b];x0,y0=np.maximum(np.floor(p.min(0)).astype(int),0);x1,y1=np.minimum(np.ceil(p.max(0)).astype(int),N-1)
        if x1<x0 or y1<y0:continue
        X,Y=np.meshgrid(np.arange(x0,x1+1),np.arange(y0,y1+1));d=(p[1,0]-p[0,0])*(p[2,1]-p[0,1])-(p[2,0]-p[0,0])*(p[1,1]-p[0,1])
        if abs(d)<1e-9:continue
        u=((X-p[0,0])*(p[2,1]-p[0,1])-(p[2,0]-p[0,0])*(Y-p[0,1]))/d;v=((p[1,0]-p[0,0])*(Y-p[0,1])-(X-p[0,0])*(p[1,1]-p[0,1]))/d;m=(u>=-.02)&(v>=-.02)&(u+v<=1.02);uvs[Y[m],X[m]]=np.stack([1-u-v,u,v],-1)[m]@mh.UV0[b]
    im=np.stack([nd.map_coordinates(src[...,c],[(1-uvs[...,1])*h-.5,uvs[...,0]*w-.5],order=3,mode='nearest') for c in range(3)],-1);im=np.clip(im*np.array(t['tone']),0,1);g=(im@[.3,.5,.2])[...,None];im=np.clip(mix(g,im,.84)*np.array([.99,1.0,1.03]),0,1)
    p=P[...,:3];nr=P[...,3:6];area=np.linalg.norm(np.cross(np.gradient(p,axis=1),np.gradient(p,axis=0)),axis=-1);area=np.where(hit,np.minimum(area,np.percentile(area[hit],99.5)),0);ey,hc,L,un=hr.frame(V);x=np.abs(p[...,0]);y=p[...,1];z=p[...,2];sg=np.sign(p[...,0]);fl=p.reshape(-1,3)
    old=t['age'].get('old',0);kid=any(k in t['age'] for k in('child','baby'));man=t['g']=='male' and not kid
    front=sm(hc[2]+.15*un,hc[2]+.45*un,z);ball=lambda c,s:np.exp(-((p-c)**2).sum(-1)/(s*un)**2)
    # blood below the skin, uneven colour, freckles of the sun
    tip=L['tip'];chk=np.stack([sg*.42*un,np.full_like(x,tip[1]+.02*un),np.full_like(x,tip[2]-.42*un)],-1);red=ball(tip,.17)*.8+ball(chk,.26)*.55+ball(L['chinf'],.2)*.25;eb=np.stack([sg*ey[0],np.full_like(x,ey[1]-.17*un),np.full_like(x,ey[2]+.08*un)],-1);und=ball(eb,.17)
    n1=noise(p,5,seed+3,3);n2=noise(p,17,seed+5,3);im=im*(1+n1[...,None]*np.array([.03,.045,.06])+n2[...,None]*np.array([.02,.028,.03]));im=im*(1+red[...,None]*np.array([.05,-.07,-.075]));im=im*(1-und[...,None]*np.array([.08,.10,.06])*(.6+old))
    sp=noise(p,46,seed+9,1);im=im*(1-(sm(.55,.8,sp)*front*(.04+.05*old))[...,None]*np.array([.6,1,1.2]))
    # pores: widest on nose and cheeks
    po=dots(p,hit,area,.35+.75*front,r_);pw=(.35+.65*np.clip(red*1.6,0,1))*(.35 if kid or t['g']=='female' else 1);im=im*(1-np.clip(po,0,1)[...,None]*pw[...,None]*np.array([.12,.17,.19]));lt=nd.gaussian_filter(po,1.6);im=im*(1+(lt-lt.mean())[...,None]*.05*pw[...,None])
    if old>.4:# fine lines
        q=noise(p*np.array([.5,3.4,.5]),13,seed+21,3);fh=sm(ey[1]+.35*un,ey[1]+.5*un,y)*front;cr=ball(np.stack([sg*(ey[0]+.33*un),np.full_like(x,ey[1]),np.full_like(x,ey[2]-.15*un)],-1),.17);im=im*(1-(sm(.12,.0,np.abs(q))*(fh+cr)*.13*old)[...,None]*np.array([.8,1,1.1]))
    # the gap between the lips and what lies behind them
    bc=hexc(f.get('bcol','#17120f'));gy=hexc('#c9c4bc');grey=f.get('grey',0);
    def lay(im,a,shade=(1,1,1),gr=grey):
        n=nd.gaussian_filter(r_.random((N,N)).astype('f4'),.8);w_=(n>np.quantile(n,1-gr*.8))[...,None] if gr else 0;c=mix(bc*np.array(shade),gy*.92,w_);return mix(im,c,np.clip(a,0,1)[...,None])
    # brows, from the shape of a real pair
    b,_=cloth(MH+'/eyebrows/eyebrow'+('009' if kid or t['g']=='female' or t.get('brow')=='003' else t.get('brow','001')),V,(128,48));T=tri(b.F);TT=tri(b.FT);n=30;R=[];uv=[]
    for i in range(n):
        for j in range(n-i):W=np.array([1-(i+.33)/n-(j+.33)/n,(i+.33)/n,(j+.33)/n]);R.append(np.einsum('k,tkd->td',W,b.P[T]));uv.append(np.einsum('k,tkd->td',W,b.uv[TT]))
    R=np.concatenate(R);uv=np.concatenate(uv);bh,bw=b.im.shape[:2];al=nd.gaussian_filter(b.im[...,3],bw/90);al=al[np.clip(((1-uv[:,1])*bh).astype(int),0,bh-1),np.clip((uv[:,0]*bw).astype(int),0,bw-1)];al=al/max(np.percentile(al,96),.05)
    if kid or t['g']=='female':# thinner ones
        ax=np.abs(R[:,0]);bi=np.clip(((ax-ax.min())/np.ptp(ax)*24).astype(int),0,23);al=al.copy()
        for q in range(24):
            k=(bi==q)&(al>.45)
            if k.sum()<5:al[bi==q]=0;continue
            yy=R[k,1];md=np.median(yy);hw=max(np.percentile(np.abs(yy-md),90),.01);j=bi==q;al[j]*=sm(1.0,.55,np.abs(R[j,1]-md)/hw/(.62 if kid else .56))
    BR=(R,al)
    d,i=cKDTree(R).query(fl,distance_upper_bound=.2);ok=d<.2;br=np.zeros(N*N,'f4');br[ok]=sm(.22,.62,al[i[ok]])*sm(.2,.1,d[ok]);br=nd.gaussian_filter(br.reshape(N,N),1.5)*hit;inner=np.clip((.52*un-x)/(.42*un),0,1);bd=np.stack([sg*(1-.75*inner**2),.15+1.1*inner**2-.35*(1-inner),-.3*np.ones_like(x)],-1)
    k=(.75 if t['g']=='male' else .5)*(.6 if kid else 1);im=im*(1-br[...,None]*.30*k*np.array([.9,1,1]));fw=t['g']=='male';im=lay(im,strokes(P,hit,area,br*(330 if fw else 230)*k,bd,(6.5 if fw else 4.6)*(.7 if kid else 1),r_,1,.22)*.95,gr=grey*.75)
    # shorn hair, fading out at the edge
    m0=hr.scalp(V,next((free(c)['recede'] for c in t['wear'] if callable(c) and 'recede' in getattr(c.__code__,'co_freevars',())),0))[0]
    def m(p,n):# the edge before the ear leans back
        zq=(p[:,2]-hc[2])/un;l=.64-.60*np.clip((ey[1]+.42*un-p[:,1])/un,0,.6)+.03*np.sin(p[:,1]/un*21);return m0(p,n)*np.where(p[:,1]<ey[1]+.62*un,sm(l+.05,l-.05,zq),1)
    sc=np.zeros(N*N,'f4');hh=hit.ravel();sc[hh]=m(fl[hh],nr.reshape(-1,3)[hh]);sc=nd.gaussian_filter(sc.reshape(N,N),2.2)*hit
    dn=np.stack([sg*.15,-np.ones_like(x),-.55*np.ones_like(x)],-1)
    if f.get('buzz') or f.get('fringe'):
        s_=sc*np.clip((f.get('buzz') or 1),0,1);im=im*(1-s_[...,None]*np.array([.80,.75,.69])*(1-.45*grey));im=lay(im,strokes(P,hit,area,s_*120,dn,3.2,r_,1,.3)*.85)
    # beard: a shade below the skin, then the hairs
    ms,bd_,_,_=hr.face(V,fl,f.get('mw',1));ms=nd.gaussian_filter((ms.reshape(N,N)*hit).astype('f4'),1.5);bd_=nd.gaussian_filter((bd_.reshape(N,N)*hit).astype('f4'),5);bs=f.get('beard',0);mu=f.get('must',0);nb=noise(p,12,seed+31,2)*.5+.5;soft=np.clip(bd_*(.65+.7*nb),0,1)
    if bs:im=im*(1-(soft*min(bs*.85,.5))[...,None]*np.array([.56,.50,.42])*(1-.5*grey));im=lay(im,strokes(P,hit,area,soft*(20+95*bs),np.stack([sg*.15,-np.ones_like(x),.05*np.ones_like(x)],-1),(.7+2.0*max(bs-.25,0)*2),r_,1,.4)*.75)
    if mu:im=im*(1-(ms*mu)[...,None]*np.array([.6,.55,.5])*(1-.5*grey));im=lay(im,strokes(P,hit,area,ms*mu*150,np.stack([sg*.65,-np.ones_like(x),.1*np.ones_like(x)],-1),4.2,r_,1,.25)*.9)
    if f.get('lips') is not None:
        q=(1-sm(.20,.27,x/un))*sm(L['lipb'][1]-.03*un,L['lipb'][1]+.02*un,y)*(1-sm(L['lipt'][1]-.03*un,L['lipt'][1]+.015*un,y))*(z>L['lipm'][2]-.4*un);im=mix(im,im*np.array(f['lips']),q[...,None])
    im=np.clip(im,0,1);return spread(im,hit).astype('f4'),BR,(m,ey,hc,L,un)
def hairs(V,t,BR,ctx,seed,hd_out):
    """all cards of one head: root, three steps, side, normal, width, look"""
    m,ey,hc,L,un=ctx;hf=QF;hv=HV;vn=vnorm(V,BF);O=[];r=np.random.default_rng(seed+77)
    def put(p,n,fl,ln,wd,lift,bend,kind,near=None,shade=None,seg=3,down=0,rnd=.0):
        a=hr.cards(p,n,fl,ln,wd,seg,lift,bend,None,V,'x',seed+kind,(np.zeros((4,4,4)),None),near,rad=None,down=down);Q=a.P.reshape(len(p),seg+1,2,3);C=Q.mean(2);s=nz(Q[:,0,1]-Q[:,0,0]);O.append(dict(C=C,s=s,n=nz(n+(r.normal(size=n.shape)*rnd)),w=np.linalg.norm(Q[:,0,1]-Q[:,0,0],axis=1),k=np.full(len(p),kind),u=r.integers(0,256,len(p)),e=np.clip((shade if shade is not None else np.ones(len(p)))*r.uniform(.78,1.12,len(p)),0,1.4)))
    nz=hr.nz
    for c in t['wear']:
        if not callable(c):continue
        q=free(c) if c.__closure__ else {}
        if 'style' in q:
            col=q['col'];style,top,side=q['style'],q['top'],q['side'];p,nn=hr.roots(V,hf,2500,q['seed'],m,.038*un);h=sm(ey[1]+.42*un,ey[1]+.85*un,p[:,1]);M=len(p);x=p[:,0]/un;z=(p[:,2]-hc[2])/un
            if style=='side':fl=np.stack([np.where(x+.03*np.sin(z*9)>.34,1,-1)*np.ones(M),np.zeros(M)-.1,-.55+.5*sm(.3,.7,z)],1);lf=.16+.10*sm(.35,.75,z)
            elif style=='back':fl=np.stack([x*.35,np.zeros(M),-np.ones(M)],1);lf=.20+.12*sm(.3,.8,z)
            elif style=='fwd':fl=np.stack([x*.5+.15,np.zeros(M),.9*np.ones(M)],1);lf=.18*np.ones(M)
            else:fl=np.stack([r.normal(size=M),r.normal(size=M)*.3,r.normal(size=M)+.2],1);lf=.42*np.ones(M)
            # locks: neighbours lie the same way
            wv=np.stack([noise(p,3.2/un,seed+i,2) for i in(1,2,3)],1);fl=fl*h[:,None]+np.stack([np.zeros(M),-np.ones(M),-.45*np.ones(M)],1)*(1-h[:,None])+wv*.42+r.normal(size=(M,3))*.10;edge=np.clip(m(p+nn*0+np.array([0,-.05*un,0]),nn),0,1);ln=(side+(top-side)*h**1.3)*un*r.uniform(.72,1.12,M)*(.55+.45*edge);lf=lf*h+.07*(1-h);lf=lf*(1-.5*np.exp(-((x-.34)/.09)**2)*h*(style=='side'))
            put(p,nn,fl,ln,un*(.055+.055*h)*r.uniform(.8,1.25,M),lf,.55*np.ones(M)+.35*h,1 if q['curl'] else 0,(V[hv],vn[hv]),.70+.30*r.random(M),rnd=.10)
        elif 'must' in q and 'beard' in q and 'mw' in q:
            for k,l,n_,gap,wd in((0,q['must'],520,.013,.030),(1,q['beard'],1500,.024,.042)):
                if not l:continue
                mk_=lambda p,n:np.clip(hr.face(V,p,q['mw'])[k]*1.4-.25,0,1);sub=hf[mk_(V[hf].mean(1),None)+mk_(V[hf[:,0]],None)+mk_(V[hf[:,2]],None)>0];p,n=hr.roots(V,sub,n_*2,q['seed']+k,mk_,gap*un/.9);p,n=p[:n_],n[:n_];M=len(p);x=p[:,0]/un;wv=np.stack([noise(p,6/un,seed+i+9,2) for i in(1,2,3)],1);fl=np.stack([np.sign(x)*(.6 if k==0 else .12)+x*.8,-np.ones(M),(.22 if k else .0)*np.ones(M)],1)+wv*.3+r.normal(size=(M,3))*.12
                put(p,n,fl,l*un*r.uniform(.65,1.12,M),wd*un*r.uniform(.8,1.3,M),(.24 if k==0 else .30)*np.ones(M),.45*np.ones(M),2,None,.8+.3*r.random(M),rnd=.15)
    # hair at the temples below a turban
    if t['g']=='male' and not any('style' in free(c) for c in t['wear'] if callable(c) and c.__closure__) and 'buzz' in t.get('face',{}):
        p,n=hr.roots(V,hf,700,seed,lambda p,n:m(p,n)*(p[:,1]<ey[1]+.42*un),.036*un);M=len(p);put(p,n,np.stack([np.zeros(M),-np.ones(M),-.45*np.ones(M)],1)+r.normal(size=(M,3))*.12,.11*un*r.uniform(.7,1.1,M),.05*un*np.ones(M),.08*np.ones(M),.5*np.ones(M),0,None,rnd=.1)
    # brows stand a little off the skin
    R,al=BR;k_=cKDTree(R)
    def mk(p,n):d,i=k_.query(p);return np.where(d<.06,sm(.35,.7,al[i]),0)
    p,n=hr.roots(V,hf[V[hf][...,2].min(1)>hc[2]+.3*un],60000,seed+3,lambda p,n:mk(p,n)*((p[:,1]>ey[1])&(p[:,1]<ey[1]+.6*un)),.014*un)
    if len(p):
        p,n=p[:150],n[:150];M=len(p);x=np.abs(p[:,0]);sg=np.sign(p[:,0]);inn=np.clip((.52*un-x)/(.42*un),0,1);put(p,n,np.stack([sg*(1-.75*inn**2),.1+1.0*inn**2-.35*(1-inn),-.3*np.ones(M)],1)+r.normal(size=(M,3))*.1,.075*un*r.uniform(.7,1.1,M)*(.7 if t['g']=='female' else 1),.03*un*np.ones(M),.13*np.ones(M),.5*np.ones(M),3,None)
    return {k:np.concatenate([o[k] for o in O]) for k in O[0]} if O else None
def one(k):
    t=T[k];seed=sum(map(ord,k))*7;V,parts=make(t);M=assemble(parts);NN=len(M['A']);head=next(p for p in parts if p.name=='head');im,BR,ctx=paint(V,t,seed)
    # rooms of the old head in the shared picture of the body: hidden while the fine one is shown
    rect=[]
    for i,p in enumerate(parts):
        if p.name in('head','eyes') or p.tint==3:
            u=M['uv'][np.unique(M['f'][M['s']==i])];rect.append([float(u[:,0].min()),float(u[:,1].min()),float(u[:,0].max()),float(u[:,1].max())])
    b=open(f'{OUT}/{k}.bin','rb').read();n=int.from_bytes(b[:4],'little');h=json.loads(b[4:4+n]);l=h['lod'][0];uv=np.frombuffer(b,'u2',l['v']*2,4+n+l['uv']).reshape(-1,2)/65535;nt=np.frombuffer(b,'i1',l['v']*4,4+n+l['n']).reshape(-1,4)[:,3];pq=np.frombuffer(b,'u2',l['v']*4,4+n+l['p']).reshape(-1,4)[:,:3]*np.array(h['sc'])+np.array(h['lo']);e=2e-3
    ins=np.zeros(l['v'],bool)
    for a in rect:ins|=(uv[:,0]>a[0]-e)&(uv[:,1]>a[1]-e)&(uv[:,0]<a[2]+e)&(uv[:,1]<a[3]+e)
    top=pq[:,1]>mh.joints(V)[5].mean(0)[1]*.1
    # which faces are seen
    P=V.copy();vis=np.zeros(len(QF),bool);D=set();hood=t.get('hood')
    if hood:
        ear=np.unique(np.concatenate([mh.target('ears/'+q)[0] for q in('l-ear-scale-decr','r-ear-scale-decr')]));ear=ear[np.isin(ear,HV)];rest=np.setdiff1d(HV,ear);P[ear]=V[rest[cKDTree(V[rest]).query(V[ear])[1]]]*np.array([.95,1,1])
        sc=next(p for p in parts if p.name=='hood');tr=tri(sc.F);A=sc.P[tr];nn=nz_(np.cross(A[:,1]-A[:,0],A[:,2]-A[:,0]));c0=np.array([0,V[HV,1].mean(),V[HV,2].mean()]);W=np.array([[1/3]*3,[.6,.2,.2],[.2,.6,.2],[.2,.2,.6],[.9,.05,.05],[.05,.9,.05],[.05,.05,.9]]);Q=np.einsum('wk,tkd->wtd',W,A).reshape(-1,3);nq=np.tile(nn,(len(W),1));f=np.sign((nq*(Q-c0)).sum(1));nq*=f[:,None];d,i=cKDTree(Q).query(P[HV],k=6);v=P[HV][:,None]-Q[i];s=(v*nq[i]).sum(-1);lat=np.linalg.norm(v-s[...,None]*nq[i],axis=-1);w=(lat<.10)&(s>-.06)&(s<.6);j=np.where(w,s,-9).argmax(1);g=w.any(1);a=np.arange(len(HV));P[HV[g]]-=nq[i[a,j]][g]*(s[a,j][g]+.06)[:,None]
        z0=mh.joints(V)[5].mean(0)[2];ce=V[QF].mean(1);un=ctx[4];vis=(ce[:,2]>z0-.25*un)&(ce[:,1]>ctx[3]['chinb'][1]-.25*un)
    else:
        w=set(map(tuple,np.sort(head.F,1)));vis=np.array([tuple(q) in w for q in np.sort(QF,1)])
    C=hairs(V,t,BR,ctx,seed,None);eyes=[]
    lo_=mh.Cloth(MH+'/eyes/low-poly').fit(V)
    for s in(1,-1):
        q=lo_[lo_[:,0]*s>0];A=np.column_stack([2*q,np.ones(len(q))]);x=np.linalg.lstsq(A,(q*q).sum(1),rcond=None)[0];r=float(np.sqrt(x[3]+x[:3]@x[:3]));eyes.append([*(x[:3]*.1).tolist(),r*.1])
    ls=mh.Cloth(MH+'/eyelashes/eyelashes0'+('1' if t['g']=='male' else '2')).fit(V) if len(mh.Cloth(MH+'/eyelashes/eyelashes02').R)==len(LASH.R) else LASH.fit(V)
    p=P[HV]*.1;al=[p,ls*.1]+([C['C'].reshape(-1,3)*.1] if C is not None else []);a=np.concatenate(al);lo=a.min(0)-.002;sc=(a.max(0)+.002-lo)/65535;q16=lambda v:np.round((v-lo)/sc).astype('u2');B_=bytearray();put=lambda a:(len(B_),B_.extend(a.tobytes()),B_.extend(b'\0'*(-len(B_)%4)))[0]
    H=dict(lo=lo.tolist(),sc=sc.tolist(),rect=[[round(v,5) for v in r] for r in rect],eyes=eyes,p=put(q16(p).T),l=put(q16(ls*.1).T),f=put(np.packbits(vis)),nc=0,eg=t.get('eg',1),y=float(ctx[1][1]*.1),un=float(ctx[4]*.1))
    if C is not None:
        g=np.array([o for c in t['wear'] if callable(c) and c.__closure__ for o in [free(c).get('grey')] if o] or [0]);cc=C['C']*.1;st=np.diff(cc,axis=1);q=float(np.abs(st).max()/127);H.update(nc=len(cc),q=q,cr=put(q16(cc[:,0]).T),cs=put(np.round(st/q).astype('i1').reshape(len(cc),-1).T),cn=put(np.round(np.concatenate([C['s'],C['n']],1)*127).astype('i1').T),cw=put(np.stack([np.clip(C['w']*.1/.0002,1,255),C['k'],C['u'],np.clip(C['e']*180,0,255)],0).astype('u1')),grey=float(g.max()),kn=[int((C['k']==i).sum()) for i in range(4)])
    st=next((free(c)['col'] for c in t['wear'] if callable(c) and c.__closure__ and 'style' in free(c)),t.get('face',{}).get('bcol','#17120f'));H['hair']=st
    j=json.dumps(H,separators=(',',':')).encode();j+=b' '*(-len(j)%4);open(f'{HO}/{k}.bin','wb').write(len(j).to_bytes(4,'little')+j+B_)
    Image.fromarray((im*255+.5).astype('u1')).save(f'{HO}/{k}.webp',quality=int(os.environ.get('HQ',66)),method=6);print(k,'rect ok: hair in',round(float(ins[nt==3].mean()) if (nt==3).any() else 1,3),'head',round(float(ins[top&(nt==0)].mean()),3),'low',round(float(ins[~top].mean()),3),'cards',H['nc'],H.get('kn'),'eyes',np.round(eyes[0],4),[os.path.getsize(f'{HO}/{k}.{e}')//1024 for e in('bin','webp')],'faces',int(vis.sum()))
nz_=lambda a:a/(np.linalg.norm(a,axis=-1,keepdims=True)+1e-9)
def shared():
    V,_=make(T['m2']);rel=lambda W:(W[HV]-V[HV])*.1;bl=lids(V);mo=mouth(V);l0=LASH.fit(V);lb=(LASH.fit(bl)-l0)*.1
    # how open the sky is over every point
    import bpy
    from mathutils.bvhtree import BVHTree
    from mathutils import Vector
    bv=BVHTree.FromPolygons([tuple(v) for v in V],[tuple(map(int,q)) for q in BF]);n=vnorm(V,BF)[HV];r=np.random.default_rng(3);D=nz_(r.normal(size=(56,3)));ao=np.zeros(len(HV))
    for i,v in enumerate(HV):
        d=D*np.where((D@n[i])[:,None]<0,-1,1);w=(d@n[i]);o=V[v]+n[i]*.012;s=0
        for q,g in zip(d,w):
            h=bv.ray_cast(Vector(o),Vector(q),1.2);s+=g*(1 if h[0] is None else min(1,h[3]/1.2))
        ao[i]=s/w.sum()
    ey,hc,L,un=hr.frame(V);p=V[HV];ball=lambda c,s:np.exp(-((p-c)**2).sum(1)/(s*un)**2);tip=L['tip'];lip=np.exp(-(((p-L['lipm'])/np.array([.25,.12,.2])/un)**2).sum(1));shine=np.clip(ball(tip,.22)*.7+ball(np.array([0,ey[1]+.5*un,ey[2]+.1*un]),.4)*.55+lip*1.1+ball(np.array([ey[0],ey[1]-.1*un,ey[2]]),.1)*.5+ball(np.array([-ey[0],ey[1]-.1*un,ey[2]]),.1)*.5,0,1)
    W=WEI[HV];q=np.argsort(-W,1)[:,:4];w=np.take_along_axis(W,q,1);w/=w.sum(1,keepdims=True);w8=np.floor(w*255+.5).astype(int);w8[:,0]+=255-w8.sum(1);B_=bytearray();put=lambda a:(len(B_),B_.extend(a.tobytes()),B_.extend(b'\0'*(-len(B_)%4)))[0];H={}
    def morph(k,d):s=float(np.abs(d).max()/32000);H[k]=[put(np.round(d/s).astype('i2').T),s]
    lt=tri(LASH.F);lk=np.stack([lt.ravel(),tri(LASH.FT).ravel()],1);lu,li=np.unique(lk,axis=0,return_inverse=True);H.update(nv=len(HV),nu=len(UQ),nt=len(IDX),nl=len(l0),vi=put(VI.astype('u2')),uv=put(np.round(np.stack([WUV[UQ[:,1],0],1-WUV[UQ[:,1],1]],0)*65535).astype('u2')),ix=put(IDX.astype('u2')),b=put(q.astype('u1')),w=put(w8.astype('u1')),ao=put(np.round(np.clip(ao,0,1)*255).astype('u1')),sh=put(np.round(shine*255).astype('u1')),lvi=put(lu[:,0].astype('u2')),luv=put(np.round(np.stack([LASH.uv[lu[:,1],0],1-LASH.uv[lu[:,1],1]],0)*65535).astype('u2')),lix=put(li.astype('u2')),nlu=len(lu),nli=len(li))
    morph('bl',rel(bl));morph('mo',rel(mo));morph('lbl',lb);j=json.dumps(H,separators=(',',':')).encode();j+=b' '*(-len(j)%4);open(HO+'/all.bin','wb').write(len(j).to_bytes(4,'little')+j+B_)
    # one picture for all: strands (brightness, cover), lashes, an eye
    A=np.zeros((1024,1024,3),'f4')
    def tuft(w,h,m,seed,curl=0,taper=.5,thick=(1.2,2.6)):
        r=np.random.default_rng(seed);S=3;im=Image.new('F',(w*S,h*S),0);al=Image.new('L',(w*S,h*S),0);d=ImageDraw.Draw(im);da=ImageDraw.Draw(al)
        for i in range(m):
            x0=r.uniform(.05,.95);x1=.5+(x0-.5)*r.uniform(taper,1.0)+r.normal()*.05;l=r.uniform(.6,1) if i>m*.3 else r.uniform(.3,.75);q=np.linspace(0,1,26);am=r.uniform(.0,.03)*(1+5*curl);ph=r.uniform(0,6);x=np.clip(x0+(x1-x0)*q**1.5+am*np.sin(q*(4+7*curl)+ph)*q,.02,.98);y=1-q*l*.985;v=r.uniform(.55,1.);wd=r.uniform(*thick)*S
            for a in range(25):
                u=max(1,int(round(wd*(1-.7*q[a]**1.6))));s=[(x[a]*w*S,y[a]*h*S),(x[a+1]*w*S,y[a+1]*h*S)];d.line(s,fill=float(v*(.7+.3*q[a])),width=u);da.line(s,fill=255,width=u)
        a=np.asarray(al.resize((w,h),Image.BOX)).astype('f4')/255;l=np.asarray(im.resize((w,h),Image.BOX)).astype('f4')/np.maximum(a,1e-2);l=np.where(a>.05,l,.5);return np.dstack([l,a,l*a])
    for i in range(8):A[0:512,i*128:i*128+128]=tuft(128,512,58 if i<6 else 40,i+1,curl=i>5,thick=(.9,2.0))
    for i in range(8):A[512:768,i*64:i*64+64]=tuft(64,256,13 if i<4 else 7,i+40,taper=.6,thick=(.9,1.9))
    im=np.asarray(Image.open(LASH.file('diffuseTexture')).convert('RGBA').resize((512,256),Image.LANCZOS)).astype('f4')/255;A[512:768,512:]=np.dstack([np.full((256,512),.4),np.clip(im[...,3]*1.3,0,1),im[...,3]*0])
    e=Image.open(MH+'/eyes/materials/brown_eye.png').convert('RGB').resize((1600,1600),Image.LANCZOS).crop((468-448,1136-448,468+448,1136+448)).resize((256,256),Image.LANCZOS);A[768:,:256]=np.asarray(e).astype('f4')/255
    Image.fromarray((np.clip(A,0,1)*255+.5).astype('u1')).save(HO+'/hair.webp',quality=80,method=6);print('shared',{k:H[k] for k in('nv','nu','nt','nl','nlu')},[os.path.getsize(HO+'/'+f)//1024 for f in('all.bin','hair.webp')])
if __name__=='__main__':
    for k in sys.argv[1:]:shared() if k=='shared' else one(k)
