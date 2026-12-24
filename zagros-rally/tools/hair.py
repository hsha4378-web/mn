"""Hair and beards out of many small cards with strands on them, combed over the head of a person of people.py. Units: decimetres."""
import numpy as np
from PIL import Image,ImageDraw,ImageFilter
from people import *
B={n:i for i,n in enumerate(BONES)} if not isinstance(BONES,dict) else BONES
nz=lambda a:a/(np.linalg.norm(a,axis=-1,keepdims=True)+1e-9)
def tufts(col,grey=0,seed=1,n=4,kind='hair',w=96,h=256):
    """n tufts side by side: colour with alpha, and normals"""
    r=np.random.default_rng(seed);S=3;C=[];H=[]
    for k in range(n):
        im=Image.new('F',(w*S,h*S),0);al=Image.new('L',(w*S,h*S),0);d=ImageDraw.Draw(im);da=ImageDraw.Draw(al);m=dict(hair=62,curl=46,beard=15)[kind]
        for i in range(m):
            x0=r.uniform(.06,.94);x1=.5+(x0-.5)*r.uniform(.25,.95)+r.normal()*.08;L=r.uniform(.62,1) if i>m*.25 else r.uniform(.3,.7);q=np.linspace(0,1,22);amp=r.uniform(.0,.035)*(5 if kind=='curl' else 1);ph=r.uniform(0,6);x=x0+(x1-x0)*q**1.6+amp*np.sin(q*(9 if kind=='curl' else 4)+ph)*q;y=1-q*L*.985
            v=r.uniform(.6,1.15);wd=r.uniform(1.6,3.4)*S*(.62 if kind=='beard' else 1)
            for a in range(21):
                u=max(1,int(round(wd*(1-.75*q[a]**1.5))));s=[(np.clip(x[a],.015,.985)*w*S,y[a]*h*S),(np.clip(x[a+1],.015,.985)*w*S,y[a+1]*h*S)];d.line(s,fill=float(v*(.80+.22*q[a])),width=u);da.line(s,fill=255,width=u)
        A=np.asarray(al.resize((w,h),Image.BOX)).astype('f4')/255;I=np.asarray(im.resize((w,h),Image.BOX)).astype('f4')/np.maximum(A,1e-2);C.append(np.dstack([I,A]));H.append(I*A)
    T=np.concatenate(C,1);hh=np.concatenate(H,1);c=mix(hexc(col),hexc('#b9b3aa'),grey)[None,None]*T[...,:1]*1.42
    if grey:c=c*(1+.5*(np.random.default_rng(seed+5).random((h,w*n))[...,None]>.8))
    gx=np.gradient(hh,axis=1)*1.5;l=np.sqrt(gx*gx+1);nm=np.stack([-gx/l*.5+.5,np.full_like(gx,.5)],-1)
    return np.dstack([np.clip(c,0,1),np.clip(T[...,1]*1.25,0,1)]).astype('f4'),nm.astype('f4')
def cards(p,n,flow,L,wd,seg,lift,bend,col,V,name,seed,tex,near_pts=None,size=(200,150),rad=None,down=0):
    """one card at each root p"""
    r=np.random.default_rng(seed);N=len(p);flow=nz(flow-n*(flow*n).sum(1,keepdims=True));d=nz(flow*(1-lift[:,None])+n*lift[:,None]);s=nz(np.cross(d,n));s=nz(s+n*(r.normal(size=(N,1))*.22));q=p-n*.025;R=[q]
    from scipy.spatial import cKDTree
    t=cKDTree(near_pts[0]) if near_pts else None
    for k in range(seg):
        q=q+d*(L/seg)[:,None]
        if t is not None:
            _,i=t.query(q,k=4);sd=((q[:,None]-near_pts[0][i])*near_pts[1][i]).sum(-1).max(1);q=q+near_pts[1][i[:,0]]*np.maximum(.035+.02*k-sd,0)[:,None]
        R.append(q);d=nz(d+(flow*.6-n*bend[:,None])/seg+np.array([0,-down/seg,0]))
    R=np.stack(R,1);w=wd[:,None]*np.linspace(1,.72,seg+1)[None];P=np.stack([R-s[:,None]*w[...,None]/2,R+s[:,None]*w[...,None]/2],2).reshape(-1,3);k=r.integers(0,4,N);fl=r.random(N)<.5;u0=np.where(fl,k+.97,k+.03)/4;u1=np.where(fl,k+.03,k+.97)/4;v=np.linspace(.004,.996,seg+1);uv=np.stack([np.stack([np.repeat(u0[:,None],seg+1,1),np.repeat(v[None],N,0)],-1),np.stack([np.repeat(u1[:,None],seg+1,1),np.repeat(v[None],N,0)],-1)],2).reshape(-1,2)
    b=np.arange(N)[:,None]*2*(seg+1)+np.arange(seg)[None]*2;F=np.stack([b,b+1,b+3,b+2],-1).reshape(-1,4);W=np.zeros((len(P),len(B)));W[:,B['head']]=1
    nr=np.repeat(n,2*(seg+1),0);nr=nz(nr*.75+(rad(P) if rad is not None else 0));o=Part(P,F,uv,F,W,tex[0],tex[1],size,3,.56,name=name,cut=True,far=0);o.nr=nr;o.lock=1;return o
def surf(V,F):
    """points spread evenly over faces: position, normal"""
    T=tri(F);A=V[T];n=np.cross(A[:,1]-A[:,0],A[:,2]-A[:,0]);a=np.linalg.norm(n,axis=1);vn=vnorm(V,BF);return T,a/2,vn
def roots(V,F,N,seed,mask,gap):
    T,a,vn=surf(V,F);r=np.random.default_rng(seed);i=r.choice(len(T),N*8,p=a/a.sum());u=r.random((N*8,2));f=u.sum(1)>1;u[f]=1-u[f];w=np.column_stack([1-u.sum(1),u]);p=np.einsum('nk,nkd->nd',w,V[T[i]]);n=nz(np.einsum('nk,nkd->nd',w,vn[T[i]]));m=r.random(len(p))<mask(p,n);p,n=p[m],n[m]
    # keep a distance from one another
    from scipy.spatial import cKDTree
    keep=np.ones(len(p),bool);t=cKDTree(p)
    for i,q in enumerate(t.query_ball_point(p,gap)):
        if keep[i]:
            for j in q:
                if j>i:keep[j]=False
    return p[keep][:N],n[keep][:N]
def frame(V):
    ey=V[np.unique(mh.faces('joint-l-eye')[0])].mean(0);hc=mh.joints(V)[5].mean(0);L={k:V[i] for k,i in LM.items()};return ey,hc,L,(L['tip'][1]-L['chinf'][1])/.65
def scalp(V,recede=0):
    ey,hc,L,un=frame(V)
    def m(p,n):
        x=np.abs(p[:,0]);y=p[:,1];z=(p[:,2]-hc[2])/un;hl=ey[1]+(.70+recede)*un-(x/(.95*un))**2*.10*un;front=sm(-.05*un,.05*un,y-hl);lo=np.where(z>.12,ey[1]-.05*un,np.where(z>-.38,ey[1]+.10*un,np.where(z>-.62,ey[1]-.42*un,L['chinb'][1]+.40*un)));side=sm(-.03*un,.03*un,y-lo)*sm(.70,.58,z+.10*sm(ey[1]+.1*un,ey[1]+.5*un,y)-.05);return np.maximum(front*(y>ey[1]+.3*un),side)*(n[:,1]>-.75)
    return m,ey,hc,L,un
def cut(col='#17110d',style='side',top=.5,side=.14,grey=0,seed=1,n=(520,420),size=(208,176),recede=0,curl=False):
    def f(V,t):
        m,ey,hc,L,un=scalp(V,recede);hf=BF[HEADF];p,nn=roots(V,hf,n[0]+n[1],seed,m,.075*un);h=sm(ey[1]+.42*un,ey[1]+.85*un,p[:,1]);r=np.random.default_rng(seed+3);x=p[:,0]/un;z=(p[:,2]-hc[2])/un;N=len(p)
        if style=='side':part=.34;fx=np.where(x>part,1,-1)*np.abs(1);fl=np.stack([fx*1.0*np.ones(N),np.zeros(N)-.1,-.55+.5*sm(.3,.7,z)],1);lf=.16+.10*sm(.35,.75,z)
        elif style=='back':fl=np.stack([x*.35,np.zeros(N),-np.ones(N)],1);lf=.20+.12*sm(.3,.8,z)
        elif style=='fwd':fl=np.stack([x*.5+.15,np.zeros(N),.9*np.ones(N)],1);lf=.18*np.ones(N)
        else:fl=np.stack([r.normal(size=N),r.normal(size=N)*.3,r.normal(size=N)+.2],1);lf=.42*np.ones(N)
        fs=np.stack([np.zeros(N),-np.ones(N),-.35*np.ones(N)],1);fl=fl*h[:,None]+fs*(1-h[:,None])+r.normal(size=(N,3))*.16;L_=(side+(top-side)*h**1.3)*un*r.uniform(.75,1.15,N);lf=lf*h+.10*(1-h)
        hv=np.unique(hf);vn=vnorm(V,BF);c=np.array([0,ey[1]+.25*un,hc[2]]);tx=tufts(col,grey,seed,kind='curl' if curl else 'hair')
        a=cards(p,nn,fl,L_,un*(.11+.12*h)*r.uniform(.85,1.2,N),3,lf,.55*np.ones(N)+.35*h,col,V,'hair',seed,tx,(V[hv],vn[hv]),size,rad=lambda q:nz(q-c)*.6);return a,[]
    return f
def face(V,p,mw=1):
    """where the moustache and the beard grow, 0…1 (as head_paint paints them)"""
    ey,hc,L,unit=frame(V);x=np.abs(p[:,0]);y=p[:,1];z=p[:,2];mid=mix(L['sub'][1],L['lipt'][1],.62);mhw=.33*unit*mw;up=mid+.055*unit-(x/mhw)**2*.075*unit;dn=L['lipt'][1]+.012*unit-(x/mhw)**2*.17*unit
    ms=sm(-.028,.012,(up-y)/unit)*sm(-.022,.02,(y-dn)/unit)*(1-sm(.82,1.12,x/mhw))*(z>L['lipm'][2]-.45*unit);zq=np.clip((z-hc[2]-.12*unit)/(L['lipm'][2]-.2*unit-hc[2]-.12*unit),0,1);jaw=mix(L['sub'][1]+.22*unit,L['lipm'][1]-.02*unit,zq**.62)
    bd=sm(.03,-.1,(y-jaw)/unit)*sm(L['chinb'][1]-.30*unit,L['chinb'][1]-.02*unit,y)*sm(-.05*unit,.16*unit,z-hc[2]-.02*unit);lip=(1-sm(.24,.31,x/unit))*sm(L['lipb'][1]-.03*unit,L['lipb'][1]+.02*unit,y)*(1-sm(L['lipt'][1]-.02*unit,L['lipt'][1]+.02*unit,y));return ms,bd*(1-lip),L,unit
def beard(col='#17120f',must=.115,beard=0,grey=0,mw=1,seed=1,size=(104,76)):
    def f(V,t):
        hf=BF[HEADF];o=[];tx=tufts(col,grey,seed+20,kind='beard')
        for k,l,N,gap,wd in((0,must,150,.026,.085),(1,beard,620,.042,.10)):
            if not l:continue
            p,n=roots(V,hf,N,seed+k,lambda p,n:(face(V,p,mw)[k]>.45)*1.,gap);r=np.random.default_rng(seed+9);M=len(p);un=face(V,p,mw)[3];x=p[:,0]/un
            fl=np.stack([np.sign(x)*(.55 if k==0 else .12)+x*.8,-np.ones(M),(.25 if k else .0)*np.ones(M)],1)+r.normal(size=(M,3))*.18;o.append(cards(p,n,fl,l*un*r.uniform(.7,1.15,M),wd*un*r.uniform(.8,1.2,M),1,(.30 if k==0 else .34)*np.ones(M),.3*np.ones(M),col,V,'beard%d'%k,seed,tx,None,size))
        # both share one picture
        if len(o)==2:
            a,b=o;q=Part(np.concatenate([a.P,b.P]),np.concatenate([a.F,b.F+len(a.P)]),np.concatenate([a.uv,b.uv]),np.concatenate([a.FT,b.FT+len(a.P)]),np.concatenate([a.W,b.W]),a.im,a.nm,size,3,.56,name='beard',cut=True,far=0);q.nr=np.concatenate([a.nr,b.nr]);q.lock=1;o=[q]
        return o,[]
    return f
