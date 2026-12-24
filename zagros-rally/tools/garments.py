"""Clothes made here: Kurdish dress for men (baggy trousers, tucked jacket, sash, turban, woven shoes) and for women (long dress, coat, head scarf)."""
import numpy as np
from scipy.spatial import cKDTree
from people import *
TF,TFT=mh.faces('helper-tights');SF,SFT=mh.faces('helper-skirt');TI=np.unique(TF)
B={b:i for i,b in enumerate(BONES)}
def isl(uv,FT,size,pad=.004):
    """uv of one island stretched to its own square"""
    u=np.unique(FT);a=uv[u].min(0);b=uv[u].max(0);s=(b-a);return (uv-a)/s*(1-2*pad)+pad
TUV=isl(mh.UV0,TFT,1);SUV=isl(mh.UV0,SFT,1)
def nearw(P,V,I,k=5):
    """skin weights taken from the closest points I of V"""
    d,j=cKDTree(V[I]).query(P,k);w=1/(d+.02)**2;w/=w.sum(1,keepdims=True);W=(WEI[I[j]]*w[...,None]).sum(1);return W/W.sum(1,keepdims=True)
def px2m(P,hit):
    """metres per pixel in both directions (P in dm)"""
    a=np.linalg.norm(np.gradient(P,axis=1),axis=2)*.1;b=np.linalg.norm(np.gradient(P,axis=0),axis=2)*.1;f=lambda q:np.where((q<.02)&hit,np.maximum(q,2e-4),.0025);return f(a),f(b)
def relief(H,P,hit,k=1):
    """height in metres over a baked position picture → normal picture"""
    from scipy import ndimage as nd
    H=np.where(hit,H,spread(H,hit)) if (~hit).any() else H;mx,my=px2m(P,hit);mx=nd.gaussian_filter(mx,2);my=nd.gaussian_filter(my,2);gx=np.gradient(H,axis=1)/mx*k;gy=np.gradient(H,axis=0)/my*k;gx=np.clip(gx,-1.6,1.6);gy=np.clip(gy,-1.6,1.6);l=np.sqrt(gx*gx+gy*gy+1);return np.stack([-gx/l*.5+.5,gy/l*.5+.5],-1)
def polyax(P,J):
    """closest point on a chain of joints, and how far along it (0…1)"""
    L=np.linalg.norm(np.diff(J,axis=0),axis=1);tot=L.sum();best=np.full(len(P),1e9);Q=np.zeros_like(P);T=np.zeros(len(P));s=0
    for a,b,l in zip(J,J[1:],L):
        t=np.clip(((P-a)@(b-a))/(l*l),0,1);q=a+t[:,None]*(b-a);d=np.linalg.norm(P-q,axis=1);m=d<best;best[m]=d[m];Q[m]=q[m];T[m]=(s+t[m]*l)/tot;s+=l
    return Q,T
ip=lambda x,X,Y:np.interp(x,X,Y)
def body_info(V):
    J=mh.joints(V);j=lambda b,e=0:J[B[b],e];wy=(j('spine_01')[1]+j('spine_02')[1])/2-.1;return J,j,wy
def suit(V,loose=1,legs=1,arms=1,torso=1,seed=0,belly=0,sway=1,cut=None):
    """one surface from neck to wrists and ankles, blown up like loose cloth"""
    J,j,wy=body_info(V);P=V.copy();n=np.zeros_like(V);n[TI]=vnorm(V,TF)[TI];W=WEI;leg={s:W[:,B['thigh_'+s]]+W[:,B['calf_'+s]]+W[:,B['foot_'+s]] for s in'lr'};arm={s:W[:,B['upperarm_'+s]]+W[:,B['lowerarm_'+s]]+W[:,B['hand_'+s]] for s in'lr'};H=j('head',1)[1]/17.5
    y=V[:,1];off=np.full(len(V),.16*torso);off+=torso*.16*np.exp(-((y-wy-.95*H)/.55/H)**2);off-=.05*np.exp(-((y-wy)/.4)**2);D=n*off[:,None]
    D[:,2]+=np.where(V[:,2]>0,1,0)*belly*np.exp(-((y-wy-.5)/1.3)**2)*np.exp(-(V[:,0]/1.1)**2)
    for s in'lr':
        q,t=polyax(V,np.array([j('thigh_'+s),j('calf_'+s),j('foot_'+s)]));r=V-q;r[:,1]*=.15;l=np.linalg.norm(r,axis=1,keepdims=True);r/=l+1e-6;e=ip(t,[0,.12,.3,.5,.66,.82,.92,.97,1],[.28,.45,.68,.78,.80,.70,.50,.20,.10])*loose
        a=np.arctan2(r[:,2],r[:,0]);e=e*(1+.16*sway*(np.sin(a*5+t*7+seed)+.6*np.sin(a*8-t*11+seed*2))*sm(.05,.3,t)*(1-sm(.93,1,t)));e+=.12*sway*np.sin(t*46+a*2+seed)*sm(.72,.86,t)*(1-sm(.95,1,t))*loose
        w=sm(.25,.85,leg[s])[:,None];D=D*(1-w)+w*r*e[:,None]*legs
        q,t=polyax(V,np.array([j('upperarm_'+s),j('lowerarm_'+s),j('hand_'+s)]));r=V-q;l=np.linalg.norm(r,axis=1,keepdims=True);r/=l+1e-6;a=np.arctan2(r[:,2],r[:,1]);e=ip(t,[0,.2,.5,.8,.95,1],[.12,.2,.26,.34,.3,.14])*arms*(1+.18*np.sin(a*4+t*14+seed));w=sm(.3,.9,arm[s])[:,None];D=D*(1-w)+w*r*e[:,None]
    P=V+D;cr=np.array([0,(j('thigh_l')[1]+j('thigh_r')[1])/2-.75*H,j('thigh_l')[2]]);k=np.exp(-((V[:,0]/.9)**2+((y-cr[1])/.8)**2));P[:,1]-=.55*loose*legs*k*H
    
    for s in'lr':
        q,t=polyax(V,np.array([j('thigh_'+s),j('calf_'+s),j('foot_'+s)]));sd=1 if s=='l' else -1;inn=sm(.0,.7,-(V-q)[:,0]*sd/(np.linalg.norm((V-q)[:,[0,2]],axis=1)+1e-6));w=inn*sm(.40,.16,t)*sm(.2,.7,leg[s])*min(1,loose)*legs;P[:,0]=P[:,0]*(1-w)+.03*sd*w
    lg=np.maximum(leg['l'],leg['r'])>.35;sg=np.where(V[:,0]>=0,1,-1);x=P[:,0]*sg;P[:,0]=np.where(lg,np.maximum(x,.03),x)*sg
    keep=(V[TF][...,1].min(1)>j('foot_l')[1]-.12);P2,F2=P,TF[keep];u=np.unique(F2);P2,F2=used(P,F2);suit.ft=TFT[keep];P2=relax(P2,F2,4,.45);W2=WEI[u];return P2,F2,W2,u
def paint(P,F,uv,FT,N,fn):
    o,hit=bake(P,F,uv,FT,N);c,h,r=fn(o[...,:3],o[...,3:6],hit);nm=relief(h,o[...,:3],hit);c=np.where(hit[...,None],c,spread(c,hit)) if (~hit).any() else c;return np.clip(c,0,1).astype('f4'),nm.astype('f4')
def cavity(H,k=5):
    from scipy import ndimage as nd
    return np.clip(1+(H-nd.gaussian_filter(H,k))*70,.55,1.25)
def folds(P,J,j,wy,N=None,big=1,seed=0):
    """height of the folds of loose cloth, metres"""
    y=P[...,1];x=np.abs(P[...,0]);sd=np.where(P[...,0]>=0,1,-1);h=0
    hip=j('thigh_l');kn=j('calf_l');an=j('foot_l');t=np.clip((hip[1]-y)/(hip[1]-an[1]),0,1);cx=ip(y,[an[1],kn[1],hip[1]],[an[0],kn[0],hip[0]]);cz=ip(y,[an[1],kn[1],hip[1]],[an[2],kn[2],hip[2]]);a=np.arctan2(P[...,2]-cz,x-cx);leg=sm(wy-.2,wy-1.4,y)
    q=np.stack([np.cos(a)*1.4+sd*3,np.sin(a)*1.4,t*2.1+seed],-1);r1=noise(q,1.7,seed,3);v=1-np.abs(r1)*2.2;h=h+leg*.0075*big*v;b=noise(np.stack([np.cos(a)*.8,np.sin(a)*.8,y*1.6+seed],-1),1.5,seed+3,2);h=h+leg*.007*big*b*(sm(.7,.88,t)+.7*np.exp(-((t-.5)/.08)**2))
    # chest and arms
    up=1-leg;sh=j('upperarm_l');ar=sm(sh[0]-.1,sh[0]+.7,x);rad=np.hypot(x-sh[0],y-sh[1]);aa=np.arctan2(y-sh[1],x-sh[0]);ch=noise(np.stack([aa*1.5+sd*3,rad*.35+seed,P[...,2]*.25],-1),1.6,seed+5,2);h=h+up*(1-ar)*.0042*big*(1-np.abs(ch)*2.2);tuck=np.exp(-((y-wy-.9)/.7)**2);h=h+up*tuck*.0042*big*(1-np.abs(noise(np.stack([np.arctan2(P[...,2],P[...,0])*1.2,y*.18,0*y+seed],-1),2.6,seed+7,2))*2.2)
    el=np.array(j('lowerarm_l'));L=np.array(j('hand_l'))-np.array(j('upperarm_l'));L=L/np.linalg.norm(L);s_=(x-sh[0])*L[0]+(y-sh[1])*L[1];h=h+ar*.0045*big*(1-np.abs(noise(np.stack([s_*1.1+seed,P[...,2]*.8,(y-sh[1]-s_*L[1]/max(L[0],.1)*.0)*.5],-1),1.7,seed+8,2))*2);return h
def stripes(P,J,j,wy,w=.12):
    """thin upright stripes that follow the cloth"""
    x=np.abs(P[...,0]);y=P[...,1];hip=j('thigh_l');kn=j('calf_l');an=j('foot_l');cx=ip(y,[an[1],kn[1],hip[1]],[an[0],kn[0],hip[0]]);cz=ip(y,[an[1],kn[1],hip[1]],[an[2],kn[2],hip[2]]);leg=y<wy-.6;a=np.where(leg,np.arctan2(P[...,2]-cz,x-cx)*1.35,P[...,0]*1.0);return .5+.5*np.sin(a/w*2*np.pi)
def neckline(V,J,j,P,wide=1,deep=1):
    """1 inside the V of the jacket, with the two crossing edges"""
    ny=j('neck_01')[1];top=ny+.35;bot=ny-2.1*deep;y=P[...,1];x=P[...,0];t=np.clip((top-y)/(top-bot),0,1);hw=mix(.62*wide,.0,t**.85);f=sm(0,.1,P[...,2]-j('neck_01')[2]+.02);return (y>bot)*sm(.05,-.05,np.abs(x)-hw)*f,(np.abs(x)-hw)*f+(1-f)*9,t
def kurd_man(col='#6d6350',shirt='#e8e6df',stripe=.1,size=(620,620),seed=1,loose=1,belly=0,sash='#d9d4c6',spat='#7c2f38',wide=1):
    def f(V,t):
        J,j,wy=body_info(V);P,F,W,u=suit(V,loose,seed=seed,belly=belly);ft=suit.ft
        def fn(p,n,hit):
            H=folds(p,J,j,wy,seed=seed);c=np.ones(p.shape[:2]+(1,))*hexc(col);s=stripes(p,J,j,wy);c=c*(1-stripe+stripe*2*s[...,None])*(1+.09*noise(p,2.2,3)[...,None]+.05*noise(p,22,4,2)[...,None]);c=c*np.where(p[...,1:2]>wy,1.04,.97)
            v,e,tt=neckline(V,J,j,p,wide);sh=hexc(shirt)*(1+.05*noise(p,9,8)[...,None]);sx=np.abs(p[...,0:1]);sh=sh*(1-.35*np.exp(-(sx/.035)**2)*(sx>.012));c=mix(c,sh,v[...,None]);H=H-v*.006;ed=np.exp(-(e/.045)**2)*(p[...,1]>wy);H=H+ed*.003;c=c*(1-.35*np.exp(-((e+.05)/.03)**2)*(p[...,1]>wy))[...,None]
            # chest pockets, cuffs, front edge under the V
            ny=j('neck_01')[1];
            for sg in(-1,1):
                dx=np.abs(p[...,0]-sg*.86)-.36;dy=np.abs(p[...,1]-(ny-1.9))-.4;d=np.maximum(dx,dy)*(p[...,2]>0)+(p[...,2]<=0)*9;H=H+.0022*sm(.02,-.02,d);c=c*(1-.28*np.exp(-(d/.018)**2))[...,None];fl=np.maximum(dx,np.abs(p[...,1]-(ny-1.62))-.12)*(p[...,2]>0)+(p[...,2]<=0)*9;H=H+.0025*sm(.02,-.02,fl);c=c*(1-.25*np.exp(-(fl/.016)**2))[...,None]
            fr=np.exp(-(p[...,0]/.022)**2)*(p[...,2]>0)*(p[...,1]>wy)*(1-v);c=c*(1-.4*fr[...,None]);return c*cavity(H)[...,None],H,0
        ft=suit.ft;im,nm=paint(P,F,TUV,ft,1024,fn);return [Part(P,F,TUV,ft,W,rgba(im),nm,size,1,.92,name='kurd'),belt(V,P,F,u,sash,spat,seed)],covered(V)
    return f
TB=[]
def covered(V,neck=.25,wrist=.12):
    """points of the body that cloth from neck to wrists and ankles hides"""
    J,j,wy=body_info(V);I=np.unique(BF);W=WEI;hd=W[:,B['head']]+W[:,B['neck_01']];hn=W[:,B['hand_l']]+W[:,B['hand_r']]+W[:,B['fing_l']]+W[:,B['fing_r']];keep=(hd>.35)|(hn>.4)|((V[:,1]>j('neck_01')[1]-.35)&(np.abs(V[:,0])<.75)&(V[:,2]>j('neck_01')[2]));return [i for i in I if not keep[i]]
def loft(R,C,f):
    P=np.array([f(r/(R-1),c/C*2*np.pi) for r in range(R) for c in range(C)]);F=[];FT=[];uv=np.array([[c/C,r/(R-1)] for r in range(R) for c in range(C+1)])
    for r in range(R-1):
        for c in range(C):d=(c+1)%C;F.append([r*C+c,r*C+d,(r+1)*C+d,(r+1)*C+c]);FT.append([r*(C+1)+c,r*(C+1)+c+1,(r+1)*(C+1)+c+1,(r+1)*(C+1)+c])
    return P,np.array(F),uv,np.array(FT)
def support(P,c,ang,ys,dy=.3,da=.25,ax=(0,2)):
    """largest reach of a point cloud from an upright axis, for each angle at each height"""
    a=np.arctan2(P[:,ax[1]]-c[1],P[:,ax[0]]-c[0]);r=np.hypot(P[:,ax[1]]-c[1],P[:,ax[0]]-c[0]);o=np.zeros((len(ys),len(ang)))
    for i,y in enumerate(ys):
        m=np.abs(P[:,3-sum(ax)]-y)<dy
        for k,q in enumerate(ang):d=np.abs((a-q+np.pi)%(2*np.pi)-np.pi);w=m&(d<da);o[i,k]=r[w].max() if w.any() else np.nan
    for i in range(len(ys)):
        g=~np.isnan(o[i]);o[i]=np.interp(np.arange(len(ang)),np.nonzero(g)[0],o[i][g],period=len(ang)) if g.any() else 0
    return o
def smooth2(a,n=2,wrap=True):
    from scipy import ndimage as nd
    return nd.gaussian_filter(a,(n*.6,n),mode=('nearest','wrap' if wrap else 'nearest'))
def flowers(u,v,s,seed=0):
    """small printed flowers on a square net"""
    U=u*s;V_=v*s;i=np.floor(U);j=np.floor(V_);h=np.sin(i*127.1+j*311.7+seed)*43758.5;h=h-np.floor(h);x=U-i-.5+(h-.5)*.3;y=V_-j-.5+((h*7)%1-.5)*.3;r=np.hypot(x,y);a=np.arctan2(y,x);p=.24+.09*np.cos(a*5+h*6);return sm(.03,-.03,r-p),sm(.02,-.02,r-.08),h
def belt(V,P,F,u,col,pat,seed=0,half=.8,name='sash',size=(300,96),thick=1):
    """a long cloth wound round the waist"""
    J,j,wy=body_info(V);C=40;ang=np.arange(C)/C*2*np.pi;c=(0,V[TI][np.abs(V[TI][:,1]-wy)<.4][:,2].mean());m=np.abs(P[:,0])<1.9;ys=np.linspace(wy-half,wy+half,9);S=smooth2(support(P[m],c,ang,ys),1.2);pr=np.array([-.12,.08,.18,.23,.25,.23,.18,.08,-.12])*thick
    f=lambda t,a:(lambda r,q:[c[0]+np.cos(a)*r,q,c[1]+np.sin(a)*r])(S[int(round(t*8)),int(round(a/2/np.pi*C))%C]+pr[int(round(t*8))]+.035*np.sin(a*3+t*16+seed),ys[int(round(t*8))]+.05*np.sin(a*2+seed))
    Q,Fq,uv,FT=loft(9,C,f);Fq=Fq[:,::-1];FT=FT[:,::-1];W=nearw(Q,P,np.arange(len(P)),6) if 0 else (lambda d,k:(lambda w:(WEI[u][k]*w[...,None]).sum(1)/w.sum(1)[:,None])(1/(d+.05)**2))(*cKDTree(P).query(Q,6))
    def fn(p,n,hit):
        a=np.arctan2(p[...,2]-c[1],p[...,0]);v=(p[...,1]-wy)/half;w=v*3.1+.35*np.sin(a*2+seed)+.25*noise(np.stack([np.cos(a),np.sin(a),v],-1),2,seed,2);H=.007*(1-np.abs((w%1)*2-1)**1.6)+.003*noise(np.stack([np.cos(a)*2,np.sin(a)*2,v*5],-1),2.6,seed+4,2);f1,f2,h=flowers(a*1.0,w*.32,9,seed);k=np.ones(p.shape[:2]+(1,))*hexc(col);k=mix(k,hexc(pat),(f1*.75)[...,None]);k=mix(k,hexc(col)*1.1,(f2*.8)[...,None]);return k*np.clip(1+(H-.004)*55,.5,1.2)[...,None],H,0
    im,nm=paint(Q,Fq,uv,FT,512,fn);return Part(Q,Fq,uv,FT,W,rgba(im),nm,size,0,.95,name=name)
def turban(col='#e9e6df',net='#1c1b1d',cap='#d8d0bf',cpat='#2f2a2b',size=(420,128),seed=3,fat=1,dens=1,tail=True):
    """cloth wound round a small cap, with the net pattern of a jamana"""
    def f(V,t):
        J,j,wy=body_info(V);I=np.unique(BF[HEADF]);e=mh.V0*0;ey=V[np.unique(mh.faces('joint-l-eye')[0])].mean(0);yb=ey[1]+.36;hp=V[I];hp=hp[(hp[:,1]>yb-.6)];c=(0,(hp[:,2].max()+hp[:,2].min())/2);C=44;ang=np.arange(C)/C*2*np.pi;tilt=-.24
        pr=[(.02,-.02),(.16,-.16),(.40,-.1),(.56,.14),(.62,.42),(.57,.70),(.42,.92),(.18,1.03),(-.12,1.0),(-.34,.93),(-.60,1.0),(-.9,1.07),(-1.2,1.09)];R=len(pr)
        pr=[(a*(fat if a>.05 else 1),b*(.9+.1*fat)) for a,b in pr];ys=np.linspace(yb-.3,yb+1.5,8);S=smooth2(support(hp,c,ang,ys,.22,.3),2);bs=S[:4].max(0)
        Q=[];ri=[]
        for r,(o,y) in enumerate(pr):
            for k,a in enumerate(ang):
                w=o>0;rr=bs[k]+o if o>-.2 else max(bs[k]*(1+(o+.12)/.95),.0);wr=.06*np.sin(r*2.1+a*2+seed)*(o>.1);q=[np.cos(a)*(rr+wr),yb+y+wr*.5,c[1]+np.sin(a)*(rr+wr)];q[1]+=(q[2]-c[1])*-tilt+(.10*np.exp(-((a-np.pi/2+np.pi)%(2*np.pi)-np.pi)**2/.3)) ;Q.append(q)
        Q=np.array(Q);_,F,uv,FT=loft(R,C,lambda t,a:[0,0,0]);F=F[:,::-1];FT=FT[:,::-1];top=yb+1.12
        W=np.zeros((len(Q),24));W[:,B['head']]=1;cc=np.array([0,0,c[1]])
        def fn(p,n,hit):
            a=np.arctan2(p[...,2]-c[1],p[...,0]);r=np.hypot(p[...,2]-c[1],p[...,0]);y=p[...,1]-(p[...,2]-c[1])*-tilt-yb;g=np.arctan2(y-.42,r-bs.mean()-.2);w=g*1.15+a*.95+.5*np.sin(a*2+seed)+.3*noise(np.stack([np.cos(a),np.sin(a),g*.4],-1),1.6,seed,2);H=.010*(1-np.abs((w%1)*2-1)**1.5)+.003*noise(p,7,seed+2,2);s=np.stack([a*2.1+g*.6,g*.9-a*.5],-1)*dens;q=np.minimum(np.abs((s[...,0]*6)%1-.5),np.abs((s[...,1]*9)%1-.5));k=sm(.16,.08,q);bb=sm(.62,.7,(w*1)%1)*0;c_=mix(hexc(col),hexc(net),(k*.86)[...,None]);cp=(r<bs.mean()-.12)&(y>.75);R_=bs.mean();v=r/R_*4.6;zz=np.abs(((a/(2*np.pi)*14)%1)*2-1);bd=np.abs(((v-.55*zz)%1)-.5);cc_=mix(hexc(cap),hexc(cpat),(sm(.22,.14,bd)*sm(.25,.5,v))[...,None]);st=np.cos(a*46)*np.cos(r/R_*46);cc_=cc_*(1+.10*st*sm(.3,.8,v))[...,None];c_=np.where(cp[...,None],cc_,c_);return c_*np.where(cp,sm(-.12,-.4,r-R_)*.35+.65,np.clip(1+(H-.005)*60,.42,1.25))[...,None],np.where(cp,.0012*st,H),0
        im,nm=paint(Q,F,uv,FT,512,fn);o=[Part(Q,F,uv,FT,W,rgba(im),nm,size,2,.95,name='turban')]
        if tail:
            n=7;X=-.62;pz=c[1]-.85;L=[];
            for i in range(n):
                q=i/(n-1);L+=[[X-.12-.05*q,yb+.15-q*1.7,pz-.08-.05*np.sin(q*3)],[X+.2,yb+.1-q*1.75,pz-.18-.06*np.sin(q*3+1)]]
            L=np.array(L);Fa=np.array([[2*i,2*i+1,2*i+3,2*i+2] for i in range(n-1)]);ua=np.array([[k,i/(n-1)] for i in range(n) for k in(0,1)],float);Wt=np.zeros((len(L),24))
            for i in range(n):q=i/(n-1);Wt[2*i:2*i+2,B['head']]=1-q*.7;Wt[2*i:2*i+2,B['neck_01']]=q*.7
            ti=np.zeros((96,32,4),'f4');yy,xx=np.mgrid[:96,:32];q=np.minimum(np.abs((xx/5.3)%1-.5),np.abs((yy/7)%1-.5));ti[...,:3]=mix(hexc(col),hexc(net),(sm(.18,.1,q)*.8)[...,None]);ti[...,3]=np.where(yy>74,(np.sin(xx*1.9)>-.2),1);o.append(Part(L,Fa,ua,Fa,Wt,ti[::-1],None,(28,92),2,.95,name='tail',cut=True,far=1))
        return o,[]
    return f
def shoes(k='shoes01',white=False,size=(190,190),**q):
    def f(V,t):
        def c(im):
            if white:g=im[...,:3].mean(2,keepdims=True);g=g/max(g.mean(),1e-3);im[...,:3]=np.clip(np.array([.80,.77,.69])*mix(1,g,.42),0,1)
            return im
        return cloth(MH+'/clothes/'+k,V,size,col=c,**q)
    return f
# ── women ──
def skirt(V,J,j,wy,low=.9,wide=1,top=.35,seed=0,waves=9,amp=.13):
    """long skirt from the waist to near the ground, with folds that open towards the hem"""
    P,F=used(V,SF)[:2];u=np.unique(SF);ft=np.unique(SFT,return_inverse=True);y0=P[:,1].min();y1=P[:,1].max();t=(y1-P[:,1])/(y1-y0);Y=wy+top-t*(wy+top-low);W=WEI[u].copy();cz=j('thigh_l')[2];ax=np.stack([0*t,Y,np.full(len(P),cz)],1)
    a=np.arctan2(P[:,2]-cz,P[:,0]);C=60;ang=np.arange(C)/C*2*np.pi;body=V[TI];hip=body[np.abs(body[:,0])<2.1];ys=np.linspace(low,wy+top,12);ys=np.concatenate([np.linspace(low,wy-2.2,5),np.linspace(wy-1.9,wy+top,8)]) if low<wy-3 else np.linspace(low,wy+top,13);S=smooth2(support(hip,(0,cz),ang,ys,.2,.3),2)
    for i in range(11,-1,-1):S[i]=np.maximum(S[i],S[i+1]*.965)
    from scipy.interpolate import RegularGridInterpolator as RG
    g=RG((ys,np.arange(C+1)),np.concatenate([S,S[:,:1]],1),bounds_error=False,fill_value=None);r=g(np.stack([np.clip(Y,ys[0],ys[-1]),(a%(2*np.pi))/2/np.pi*C],1));hm=np.clip((wy-Y)/(wy-low),0,1);r=r+.05+.13*sm(0,.12,hm)+hm*.62*wide+amp*(.15+hm)*(np.sin(a*waves+seed)+.45*np.sin(a*(waves+4)+seed*3))*sm(0,.25,hm)
    Q=np.stack([np.cos(a)*r,Y,cz+np.sin(a)*r],1)
    # legs move the front of the cloth, the hem follows the calves only half
    lw=sm(-.75,.75,Q[:,0]/np.maximum(1.0+hm,1));W[:]=0;p=sm(.02,.34,hm);cw=sm(.42,.8,hm)*.62
    for s,k in(('l',lw),('r',1-lw)):W[:,B['thigh_'+s]]+=p*(1-cw)*k;W[:,B['calf_'+s]]+=p*cw*k
    W[:,B['pelvis']]+=(1-p)*sm(wy+.25,wy-.35,Q[:,1]);W[:,B['spine_01']]+=(1-p)*(1-sm(wy+.25,wy-.35,Q[:,1]));return Q,F,W/W.sum(1,keepdims=True)
def dress(col='#5b1f3a',pat='#d9b45a',trim='#caa24a',kind='flowers',low=.75,wide=1,coat=None,size=(500,470),seed=1,belt_=False,sleeve=1):
    """dress with long sleeves; coat = colour of an open coat over it"""
    def f(V,t):
        J,j,wy=body_info(V);Q,F,W=skirt(V,J,j,wy,low,wide,seed=seed);
        def cl(p,n,hit,sk):
            a=np.arctan2(p[...,2]-j('thigh_l')[2],p[...,0]);y=p[...,1];hm=np.clip((wy-y)/(wy-low),0,1)
            if sk:q=np.stack([np.cos(a)*2,np.sin(a)*2,hm*.7+seed],-1);H=.012*(.25+hm)*(1-np.abs(noise(q,2.4,seed,3))*2.2)+.003*noise(p,2.5,seed+1,2)
            else:H=folds(p,J,j,wy,seed=seed)*.8
            c=np.ones(p.shape[:2]+(1,))*hexc(col)*(1+.07*noise(p,3,seed)[...,None])
            U=a*1.6 if sk else p[...,0]
            if kind=='flowers':f1,f2,h=flowers(U,y*.55,2.6,seed);c=mix(c,hexc(pat),(f1*.75)[...,None]);c=mix(c,hexc(trim),(f2*.9)[...,None])
            elif kind=='glitter':g=noise(p,34,seed,1);c=mix(c,hexc(pat),(sm(.45,.8,g)*.85)[...,None]);w=np.abs(np.sin(y*5.2+np.sin(U*9)*.35));c=mix(c,hexc(trim),(sm(.985,.998,w)*.8)[...,None])
            elif kind=='dots':q=np.hypot((U*5)%1-.5,(y*3.1+np.floor(U*5)%2*.5)%1-.5);c=mix(c,hexc(pat),(sm(.17,.12,q)*.8)[...,None])
            if sk:b=np.abs(y-low-.32)-.12;c=mix(c,hexc(trim),(sm(.02,-.02,b)*(.35+.4*(np.sin(a*70)>0)))[...,None])
            if coat:
                op=(.34+.55*hm if sk else .30+.0*y);x=np.abs(p[...,0]);cov=np.where(p[...,2]>j('thigh_l')[2]-.1 if sk else p[...,2]>j('neck_01')[2]-.1,sm(op-.02,op+.02,x),1);cc=hexc(coat)*(1+.06*noise(p,4,seed+3)[...,None]);c=mix(c,cc,cov[...,None]);e=np.exp(-((x-op-.03)/.03)**2)*(cov<.999)*0;H=H+cov*.004;ed=np.exp(-((x-op)/.035)**2)*((p[...,2]>j('thigh_l')[2]-.1));c=c*(1-.3*ed)[...,None]
            return c*np.clip(1+(H-.002)*(26 if sk else 45),.5,1.25)[...,None],H,0
        im,nm=paint(Q,F,SUV,SFT,1024,lambda p,n,h:cl(p,n,h,True));o=[Part(Q,F,SUV,SFT,W,rgba(im),nm,(size[0],int(size[0]*.76)),1,.9,name='skirt')]
        P,G,W2,u=suit(V,.12,legs=0,seed=seed,torso=1.0,arms=.9*sleeve);ft=suit.ft;y=P[G][...,1].mean(1);k=y>wy-.42;P2=relax(P,G,10,.4,lock=np.nonzero((P[:,1]>j('neck_01')[1]+.2)|(np.abs(P[:,0])>5))[0]);G=G[k];ft=ft[k];uv=TUV.copy();im,nm=paint(P2,G,uv,ft,1024,lambda p,n,h:cl(p,n,h,False));ub=np.unique(ft);c0=uv[ub].min(0);c1=uv[ub].max(0);cr=(float(c0[0]),float(c0[1]),float(c1[0]),float(c1[1]));o.append(Part(P2,G,uv,ft,W2,rgba(cropim(im,cr)),cropim(nm,cr),(size[1],int(size[1]*.66)),1,.9,cr,name='top'))
        if belt_:o.append(belt(V,P2,G,u,trim,pat,seed,.35,'belt',(200,40),.35))
        return o,covered(V)
    return f
def scarf(col='#1d1c22',pat='#6d6a78',size=(300,300),seed=2,loose=1,kind='plain',hair_=0):
    """head scarf: a hood round the face, and its ends over the shoulders and chest"""
    def f(V,t):
        J,j,wy=body_info(V);hi=np.unique(BF[HEADF]);hv=V[hi];ey=V[np.unique(mh.faces('joint-l-eye')[0])].mean(0);L={k:V[i] for k,i in LM.items()};un=(L['tip'][1]-L['chinf'][1])/.65;cy=ey[1]-.05*un;zf=ey[2];zb=hv[:,2].min();C=44;ang=np.arange(C)/C*2*np.pi;top=hv[:,1].max();hv=hv[hv[:,1]>L['chinb'][1]-.75*un]
        zs=np.linspace(zf-.55*un,zb+.02,10);cys=cy-1.05*un*np.linspace(0,1,10)**1.7;S=np.stack([support(hv if i<5 else hv[hv[:,1]>L['chinb'][1]-.55*un],(0,cys[i]),ang,zs[i:i+1],.24,.26,ax=(0,1))[0] for i in range(10)]);S=smooth2(S,1.4);S[-1]*=.80
        fx,fu,fd=.60*un,(top-cy)*.60,cy-L['chinb'][1]+.09*un;e=np.sqrt((np.cos(ang)/fx)**2+(np.sin(ang)/np.where(np.sin(ang)>0,fu,fd))**2)**-1
        dn=sm(-.35,-.95,np.sin(ang));up=sm(.2,1,np.sin(ang));rows=[]
        for i in range(13):
            if i==0:r=np.minimum(e,S[0]+.04);z=np.full(C,zf-.24*un)+.12*un*up-.42*un*dn;c_=cy
            elif i==1:r=np.minimum(e*1.05+.085,S[0]+.17);z=np.full(C,zf-.255*un)+.12*un*up-.40*un*dn;c_=cy
            elif i<12:q=(i-2)/9;k=q*9;a_=int(min(np.floor(k),8));r=mix(S[a_],S[a_+1],k-a_)+.15;c_=mix(cys[a_],cys[a_+1],k-a_);z=np.full(C,mix(zs[0],zs[-1]-.12,q))-.05*un*dn
            else:r=np.full(C,.02);c_=cys[-1];z=np.full(C,zs[-1]-.20)
            rows.append(np.stack([np.cos(ang)*r,c_+np.sin(ang)*r,z],1))
        Q=np.concatenate(rows);R=len(rows);_,F,uv,FT=loft(R,C,lambda t,a:[0,0,0]);Q=relax(Q,F,3,.35,lock=np.concatenate([np.arange(C),np.arange((R-1)*C,R*C)]))
        W=nearw(Q,V,hi,6);lo=sm(L['chinb'][1]+.1*un,L['chinb'][1]-.6*un,Q[:,1])[:,None];W=W*(1-.35*lo);W[:,B['neck_01']]+=.35*lo[:,0]
        # the ends: from under the chin over shoulders, chest and back
        body=np.concatenate([V[TI]+vnorm(V,TF)[TI]*.2,V[hi][V[hi][:,1]<L['chinb'][1]+.1*un]]);nb=j('neck_01');cz=nb[2]+.05;yt=L['chinb'][1]+.02*un;ys=yt+(nb[1]-1.75*loose-yt)*np.linspace(0,1,10)**1.15;cp=body[(np.abs(body[:,0])<1.8)];S2=np.stack([smooth2(support(cp,(0,cz),ang,ys[i:i+1],.12,.22),1.5)[0] for i in range(10)]);nk=S2[0].copy()
        for i in range(1,10):S2[i]=np.maximum(S2[i],S2[i-1]*1.0)
        rows=[]
        for i in range(10):
            q=i/9;fr=np.sin(ang);sd_=np.abs(np.cos(ang));rr=S2[i]+(.10 if i else -.04)+.05*sm(0,.2,q)+(.055*np.sin(ang*9+i*.5+seed)+.04*np.sin(ang*5-i*.4+seed*2))*sm(.1,.6,q);y=ys[i]+(1-q)**3*.34*un*sm(.55,-.1,fr)+.42*q*sd_-.65*q*q*sm(.45,1,fr)*(1+.35*np.sin(ang*3+seed))+.10*q*sm(-.6,-1,fr);rows.append(np.stack([np.cos(ang)*rr,y,cz+np.sin(ang)*rr],1))
        Q2=np.concatenate(rows);_,F2,uv2,FT2=loft(10,C,lambda t,a:[0,0,0]);F2=F2[:,::-1];FT2=FT2[:,::-1];Q2=relax(Q2,F2,2,.3);I=np.concatenate([TI,hi]);W2=nearw(Q2,V,I,8);W2[:,[B['upperarm_l'],B['upperarm_r'],B['lowerarm_l'],B['lowerarm_r']]]*=.35;W2/=W2.sum(1,keepdims=True)
        def cl(p,n,hit,hood):
            if hood:a=np.arctan2(p[...,1]-cy,p[...,0]);q=np.stack([np.cos(a)*1.2,np.sin(a)*1.2,(p[...,2]-zb)*1.3+seed],-1);H=.0045*(1-np.abs(noise(q,1.7,seed,3))*2.2)*sm(zf-.3*un,zf-1.1*un,p[...,2])+.0012*noise(p,5,seed,2)
            else:a=np.arctan2(p[...,2]-cz,p[...,0]);q=np.stack([np.cos(a)*1.1,np.sin(a)*1.1,p[...,1]*.55+seed],-1);H=.007*(1-np.abs(noise(q,2.1,seed+1,3))*2.2)
            c=np.ones(p.shape[:2]+(1,))*hexc(col)*(1+.05*noise(p,4,seed)[...,None])
            if kind=='flowers':f1,f2,h=flowers(p[...,0]*.62,(p[...,1]+p[...,2]*.75)*.62,3.4,seed) if hood else flowers(a*1.2,p[...,1]*.7,3.4,seed);c=mix(c,hexc(pat),(f1*.8)[...,None]);c=mix(c,hexc(col)*1.3+.1,(f2*.8)[...,None])
            elif kind=='stripes':w=np.abs(np.sin((p[...,1]*2.2+p[...,2]*1.6)*2.2));c=mix(c,hexc(pat),(sm(.86,.95,w)*.7)[...,None])
            return c*np.clip(1+(H-.002)*50,.5,1.22)[...,None],H,0
        a1=paint(Q,F,uv,FT,512,lambda p,n,h:cl(p,n,h,True));a2=paint(Q2,F2,uv2,FT2,512,lambda p,n,h:cl(p,n,h,False));return [Part(Q,F,uv,FT,W,rgba(a1[0]),a1[1],size,2,.9,name='hood'),Part(Q2,F2,uv2,FT2,W2,rgba(a2[0]),a2[1],(size[0],int(size[1]*.7)),2,.9,name='ends')],[]
    return f

def trousers(col='#2f4766',loose=.22,seed=4,size=(420,300),denim=True):
    def f(V,t):
        J,j,wy=body_info(V);P,F,W,u=suit(V,loose,seed=seed,torso=.5,arms=.3);ft=suit.ft;k=P[F][...,1].max(1)<wy+.3;F=F[k];ft=ft[k]
        def fn(p,n,hit):
            H=folds(p,J,j,wy,seed=seed)*.55;c=np.ones(p.shape[:2]+(1,))*hexc(col);h=j('thigh_l');kn=j('calf_l');an=j('foot_l');cx=ip(p[...,1],[an[1],kn[1],h[1]],[an[0],kn[0],h[0]]);x=np.abs(p[...,0]);w=np.exp(-((x-cx)/.32)**2)*(np.abs(p[...,1]-kn[1]-.9)<2.2)*np.exp(-((p[...,1]-kn[1]-.8)/1.3)**2)
            if denim:c=mix(c,c*1.7+.05,(w*.55)[...,None]);c=c*(1+.10*noise(p,16,3,2)[...,None])
            return c*np.clip(1+(H-.001)*60,.55,1.25)[...,None],H,0
        im,nm=paint(P,F,TUV,ft,1024,fn);b=np.unique(ft);a0=TUV[b].min(0);a1=TUV[b].max(0);cr=tuple(float(q) for q in(*a0,*a1));return Part(P,F,TUV,ft,W,rgba(cropim(im,cr)),cropim(nm,cr),size,0,.9,cr,name='legs'),covered(V)
    return f
