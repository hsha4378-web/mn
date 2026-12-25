"""Surface materials of the town as two texture arrays: colour, and normal.xy + roughness.
ASSETS=<package folder of com.mavrodiev.asset-library> BARK=<ez-tree/src/lib/assets/bark> OUT=<www/mat> [KEEP=1] python3 tools/mats.py [preview.jpg [layer …]]
KEEP leaves layers alone that the file in OUT already holds.
Scans are CC0 (Poly Haven, ambientCG); blocks, stone facing, bricks, pavers, corrugated sheet, render and asphalt are made here."""
import numpy as np,os,sys,struct,json
from PIL import Image
from scipy.spatial import cKDTree
from scipy.ndimage import gaussian_filter as gf_,map_coordinates
from concurrent.futures import ProcessPoolExecutor
A=os.environ['ASSETS']+'/Textures/';N=1024;K=N/512;R=np.random.default_rng
gaussian_filter=lambda a,s,**k:gf_(a,np.multiply(s,K),**k)  # widths are given for a picture of 512
lin=lambda c:np.where(c<=.04045,c/12.92,((c+.055)/1.055)**2.4)
srgb=lambda c:np.where(c<=.0031308,c*12.92,1.055*np.clip(c,1e-9,None)**(1/2.4)-.055)
def img(p,n=N,m='RGB'):return np.asarray(Image.open(A+p).convert(m).resize((n,n),Image.LANCZOS)).astype(np.float32)/255
def poly(name):
    d=A+'PolyHaven/'+name+'/'+name;c=lin(img(d[len(A):]+'_diff_1k.jpg'));n=img(d[len(A):]+'_nor_gl_1k.jpg')
    r=None
    for s in('_mask_1k.png','_MetallicSmoothness.png'):
        if os.path.exists(d+s):r=1-np.asarray(Image.open(d+s).convert('RGBA').resize((N,N),Image.LANCZOS))[...,3]/255.
    return c,n[...,:2]*2-1,r
def acg(name):
    d='ambientCG/'+name+'/'+name+'_1K-JPG_';return lin(img(d+'Color.jpg')),img(d+'NormalGL.jpg')[...,:2]*2-1,(img(d+'Roughness.jpg',m='L') if os.path.exists(A+d+'Roughness.jpg') else None)
def noise(beta,seed,n=N,lo=0,hi=1e9):
    f=np.fft.fftfreq(n)*n;k=np.hypot(*np.meshgrid(f,f));k[0,0]=1;s=np.where((k>=lo)&(k<=hi),k**(-beta/2),0);s[0,0]=0
    a=np.fft.ifft2(np.fft.fft2(R(seed).normal(size=(n,n)))*s).real;return a/a.std()
def nrm(h,k):  # height in pixels-free units, k = strength
    k=k*K;return np.stack([(np.roll(h,1,1)-np.roll(h,-1,1))*k,-(np.roll(h,1,0)-np.roll(h,-1,0))*k],-1)  # row 0 is the top, y points up
def cells(cnt,seed,jit=None,n=N,warp=0,asp=1):
    r=R(seed);p=r.random((cnt,2)) if jit is None else jit;t=cKDTree(p*[1,asp],boxsize=[1,asp]);y,x=np.mgrid[0:n,0:n]/n
    if warp:x=x+warp*noise(3,seed+1);y=y+warp*noise(3,seed+2)
    d,i=t.query(np.stack([x%1,(y%1)*asp],-1).reshape(-1,2),k=2);return d[:,0].reshape(n,n),d[:,1].reshape(n,n),i[:,0].reshape(n,n)
sm=lambda a,b,v:(lambda t:t*t*(3-2*t))(np.clip((v-a)/(b-a),0,1))
mix=lambda a,b,t:a+(b-a)*(t[...,None] if np.ndim(t)==2 and np.ndim(a+b)>=1 and np.shape(a+b)[-1]==3 else t)
C=lambda *v:np.array(v,np.float32)
def grey(c):return c@np.array([.3,.6,.1])
def flat(c,k=.9,s=60):  # take the slow light and dark patches out of a scan
    g=grey(c);b=gaussian_filter(g,s,mode='wrap');return c*(1-k+k*g.mean()/b)[...,None]
# ── the layers ──
def asphalt(seed=1,old=False):
    d1,d2,i=cells(52000,seed);r=R(seed+5);t=r.random(52000);tone=.045+.10*t**2.2;big=r.random(52000)<.05;tone=np.where(big,.16+.12*r.random(52000),tone)
    e=sm(.0,.0016,d2-d1);h=e*(.5+.5*t[i]);g=np.where(e>.35,tone[i],.022)*(.7+.3*e);n1=noise(2.2,seed+9,lo=1,hi=20);g=g*(1+.10*n1);c=g[...,None]*C(1.0,.985,.955)
    c=c*.72+gaussian_filter(c,[1.2,1.2,0],mode='wrap')*.28;ro=.88-.12*t[i]*e;H=gaussian_filter(h,.7,mode='wrap')*1.1
    if old:
        w=.035;a,b,_=cells(26,seed+3,warp=w);cr=sm(.0075,.0015,b-a)*(noise(3,seed+4,lo=1,hi=6)>-.35);a,b,_=cells(170,seed+6,warp=.02);cr=np.maximum(cr,sm(.0055,.001,b-a)*(noise(3,seed+8,lo=1,hi=5)>.75));cr=gaussian_filter(cr,.45,mode='wrap')
        c=c*1.32+.018;c=c*(1-.82*np.clip(cr*1.3,0,1))[...,None];d=sm(.2,1.6,noise(2.6,seed+11,lo=1,hi=12));c=mix(c,C(.27,.225,.165)*(.75+.12*n1[...,None]),d*.38);H=H*.8-cr*2.2;ro=ro+.05
    return c,nrm(H,.42),np.clip(ro,.4,1)
def plaster():
    c,n,r=poly('plaster_grey_04');m=c.mean((0,1));c=c*(m/np.stack([gaussian_filter(c[...,i],9,mode='wrap') for i in range(3)],-1))**.9;c=mix(c,grey(c)[...,None]*C(1.03,1,.93),.45);n=n-.9*np.stack([gaussian_filter(n[...,i],7,mode='wrap') for i in(0,1)],-1);return c,n*1.2,np.clip(r,.6,1)  # without the big stains, which would come back every three metres
def paint():
    c,n,r=acg('PaintedPlaster004');g=grey(c);g=g/g.mean();g=1+(g-1)*.42;m=noise(2.4,31,lo=1,hi=40);g=g*(1+.022*m);return (g*.62)[...,None]*C(1,1,1),n*.8,np.clip(r if r is not None else np.full((N,N),.85),.55,1)
def bricks(W,H,rows,cols,mort,seed,shift=.5,round_=.0015):
    # running bond over a tile of W×H metres → id, distance to the joint, local coordinates
    y,x=np.mgrid[0:N,0:N]/N;x=x*W;y=y*H;w=noise(3,seed,lo=2,hi=24)*.0008;x=x+w;y=y+noise(3,seed+1,lo=2,hi=24)*.0008;bh=H/rows;bw=W/cols;j=np.floor(y/bh).astype(int);xs=x+(j%2)*shift*bw;i=np.floor(xs/bw).astype(int)%cols;fx=xs%bw;fy=y%bh;dx=np.minimum(fx,bw-fx);dy=np.minimum(fy,bh-fy);d=np.minimum(dx,dy)-mort/2;return (j%rows)*cols+i,d,fx/bw,fy/bh
def block():
    W=2.;idd,d,fx,fy=bricks(W,W,10,5,.012,41);r=R(43);t=r.random(50);k=r.random(50);base,_,_=poly('plaster_grey_04');base=grey(flat(base,.8,40));base=base/base.mean();det=noise(1.2,45,lo=20,hi=250*K);pit=sm(1.6,2.6,noise(.6,47,lo=30,hi=250*K));ed=d+noise(1.6,49,lo=8,hi=120)*.0011
    m=sm(.0005,.0035,ed);b=(.235+.075*(t[idd]-.5))*(.82+.18*base)*(1+.075*det)*(1-.45*pit);col=b[...,None]*mix(C(1.0,.975,.93),C(.93,.96,1.0),k[idd]);mo=(.30+.03*det)*(.85+.15*base);mc=mo[...,None]*C(1,.98,.94);c=mix(mc,col,m);h=m*1.0+det*.10*m-pit*.5*m+noise(1.4,51,lo=12,hi=160)*.12*(1-m);return c,nrm(gaussian_filter(h,.6,mode='wrap'),.55),np.full((N,N),.93)
def stone():
    W=2.4;S=N;r=R(61);hs=[];tot=0
    while tot<W-.12:
        q=r.choice([.15,.2,.2,.25,.3]);
        if tot+q>W-.1:q=W-tot
        hs.append(q);tot+=q
    y,x=np.mgrid[0:S,0:S]/S*W;x=x+noise(3,62,lo=2,hi=20)*.0011;y=y+noise(3,63,lo=2,hi=20)*.0011;idd=np.zeros((S,S),int);d=np.ones((S,S));u=np.zeros((S,S));k=0;y0=0;tones=[]
    for q in hs:
        xs=[r.random()*.3];
        while xs[-1]<W+xs[0]-.18:xs.append(xs[-1]+r.choice([.2,.28,.36,.45,.55]))
        xs[-1]=xs[0]+W;row=(y>=y0)&(y<y0+q)
        for a,b in zip(xs[:-1],xs[1:]):
            X=(x-a)%W;M=row&(X<b-a);idd[M]=k;d[M]=np.minimum(np.minimum(X[M],b-a-X[M]),np.minimum(y[M]-y0,y0+q-y[M]));k+=1
        y0+=q
    rk,_,_=poly('rock_face_03');g=grey(rk);g=g/gaussian_filter(g,10,mode='wrap');g=np.clip(g,.4,1.8);fine=noise(1.1,65,lo=16,hi=250*K);mid=noise(1.8,66,lo=5,hi=60);r=R(67);t=r.random((k,3));base=[C(.56,.47,.34),C(.62,.54,.42),C(.50,.40,.27),C(.60,.50,.39),C(.52,.45,.36),C(.63,.57,.48)];B=np.stack([base[int(v*6)%6]*(.86+.28*w) for v,w in t[:,:2]]);ed=d-.006+fine*.0009;m=sm(.0,.006,ed);dome=sm(.0,.045,ed)
    c=B[idd]*(.80+.20*g+.055*mid+.05*fine)[...,None];mo=C(.40,.37,.32)*(1+.06*fine[...,None]);c=mix(mo,c,m)*(1-.16*(1-dome))[...,None];h=m*1.2+dome*1.4+((g-1)*1.3+mid*.42+fine*.16)*m;return c,nrm(gaussian_filter(h,.7,mode='wrap'),.42),.86+.05*np.clip(fine,-1,1)
def ybrick():
    W=1.5;idd,d,fx,fy=bricks(W,W,20,6,.011,71);r=R(73);t=r.random((120,3));fine=noise(1.0,75,lo=20,hi=250*K);mid=noise(2.,76,lo=3,hi=40);ed=d+noise(1.4,77,lo=10,hi=120)*.0009;m=sm(.0,.003,ed);base=np.stack([mix(C(.56,.43,.26),C(.64,.53,.36),np.float32(a))*(.84+.3*b) if e>.12 else C(.50,.33,.19)*(.8+.4*b) for a,b,e in t]);c=base[idd]*(1+.07*fine+.05*mid)[...,None];mc=C(.42,.39,.34)*(1+.07*fine[...,None]);c=mix(mc,c,m);h=m*1.1+fine*.14;return c,nrm(gaussian_filter(h,.6,mode='wrap'),.6),np.full((N,N),.9)
def render():  # sprayed cement
    a=noise(.9,81,lo=22,hi=130);b=noise(1.2,82,lo=60,hi=250*K);h=np.maximum(sm(-.1,1.5,a),sm(.6,2.,b)*.6);big=noise(2.2,83,lo=1,hi=14);g=.34*(1+.05*big)*(.80+.30*h);return g[...,None]*C(1,.97,.9),nrm(gaussian_filter(h,.8,mode='wrap'),1.5),np.full((N,N),.96)
def paving():
    c,n,r=poly('concrete_pavement_02');c=flat(c,.5,80);return mix(c,(grey(c)*1.02)[...,None]*C(1,.99,.95),.55),n,np.clip(r,.55,1)
def paver():  # herringbone 20×10 cm
    W=1.6;y,x=np.mgrid[0:N,0:N]/N*W;w=noise(3,91,lo=2,hi=16)*.0011;x=x+w;y=y+w[::-1];u=x/.1;v=y/.1;i=np.floor(u).astype(int);j=np.floor(v).astype(int);k=(i-j)%4;hor=k<2;fx=u-i;fy=v-j;X=np.where(hor,fx+k,fx);Y=np.where(hor,fy,fy+(3-k));LX=np.where(hor,2,1);LY=np.where(hor,1,2);d=np.minimum(np.minimum(X,LX-X),np.minimum(Y,LY-Y))*.1-.0022;ax=np.where(hor,i-k,i)%16;ay=np.where(hor,j,j-(3-k))%16;idd=ax*16+ay
    r=R(93);t=r.random((256,2));fine=noise(.9,95,lo=20,hi=250*K);m=sm(.0,.0035,d);dm=sm(0,.012,d);c=(.27*(.86+.28*t[idd,0])*(1+.08*fine))[...,None]*C(1,.97,.92);c=mix(C(.17,.145,.11)*(1+.1*fine[...,None]),c,m);h=m*.9+dm*.9+fine*.1;return c,nrm(gaussian_filter(h,.6,mode='wrap'),.55),np.full((N,N),.9)
def tiles():
    c,n,r=poly('large_floor_tiles_02');g=grey(flat(c,.6,60));g=g/g.mean();return (g*.40)[...,None]*C(1,.95,.86),n,np.clip(r*.9,.3,1)
def corr():
    y,x=np.mgrid[0:N,0:N]/N;ph=x*16;f=ph-np.floor(ph);h=sm(.12,.32,f)-sm(.62,.82,f);st=noise(2.,101,lo=1,hi=60);st=gaussian_filter(st,[14,0],mode='wrap');st/=st.std();g=.55*(1+.03*st)*(.93+.07*h);sc=np.zeros((N,N));
    for yy in(.25,.75):sc=np.maximum(sc,sm(.0065,.004,np.hypot((f-.47)/16,(y-yy))))
    g=g*(1-.45*sc);return g[...,None]*C(1,1,1),nrm(gaussian_filter(h,1.,mode='wrap')*3,1.3),np.clip(.42+.06*st,.25,.8)
def metal():
    c,n,r=acg('Metal041A');g=grey(c);g=g/g.mean();sp=noise(1.1,111,lo=8,hi=160);b=noise(2.4,112,lo=1,hi=20);ch=sm(2.2,2.9,sp+.5*b);sc=gaussian_filter(R(113).random((N,N))**40,[7,.5],mode='wrap');sc=np.clip(sc/sc.max()*1.4,0,1);col=(.62*(1+.5*(g-1))*(1+.02*b)*(1-.12*sc))[...,None]*C(1,1,1);col=mix(col,C(.20,.095,.045)*(1+.15*sp[...,None]*.3),ch*.8);return col,n*.6+nrm(gaussian_filter(-ch,.7,mode='wrap'),.35),np.clip(.42+.08*b*.5+.4*ch,.2,1)
def rust():
    a=noise(1.6,121,lo=2,hi=250*K);b=noise(2.4,122,lo=1,hi=18);t=sm(-1.2,1.3,a*.6+b*.7);c=mix(C(.12,.055,.028),C(.33,.15,.062),t);c=mix(c,C(.21,.20,.19),sm(1.1,1.8,b-.3*a)*.7);c=c*(1+.10*noise(.7,123,lo=30,hi=250*K)[...,None]);return c,nrm(gaussian_filter(a,.7,mode='wrap'),.18),np.full((N,N),.88)
def wood():
    c,n,r=acg('PaintedWood009C');c=np.rot90(c).copy();n=np.rot90(n).copy();n=np.stack([-n[...,1],n[...,0]],-1);g=grey(flat(c,.7,60));g=g/g.mean();return (g*.40)[...,None]*C(1,.93,.82),n,np.clip(np.rot90(r) if r is not None else np.full((N,N),.7),.45,1)
def soil():
    c,n,r=poly('coast_sand_01');c=flat(c,.55,70);return mix(c*1.05,grey(c)[...,None]*C(1.22,1.0,.74)*1.02,.5),n,np.clip(r,.7,1)
def gravel():
    c,n,r=poly('rocky_trail');c=flat(c,.5,70);return mix(c,grey(c)[...,None]*C(1.1,1.0,.86),.6),n*1.1,np.clip(r,.7,1)
def grass():
    c,n,r=poly('forrest_ground_01');c=flat(c,.7,50);g=grey(c);k=sm(.0,.05,c[...,1]-c[...,0]*.98);c=mix(c,g[...,None]*C(.72,1.16,.38),.55*k+.2);return c*.92,n*1.15,np.clip(r,.75,1)
def weeds():
    c,n,r=poly('brown_mud_leaves_01');c=flat(c,.55,60);g=grey(c);gr=sm(.0,.04,c[...,1]-c[...,0]*.9);s=g[...,None]*C(1.25,1.0,.72);c=mix(s,c*C(.95,1.05,.8),gr);return c,n,np.clip(r,.75,1)
def field():
    c,n,r=poly('coast_sand_01');g=grey(flat(c,.8,40));g=g/g.mean();y,x=np.mgrid[0:N,0:N]/N;w=noise(2.6,131,lo=1,hi=20)*.012;f=np.sin((x+w)*2*np.pi*8);cl=noise(1.3,132,lo=12,hi=160);h=f*.9+cl*.35;c=(.125*(1+.22*f+.11*cl)*(.6+.4*g))[...,None]*C(1.18,.98,.76);return c,nrm(gaussian_filter(h,1,mode='wrap'),.75)+n*.4,np.full((N,N),.96)
def rock():
    c,n,r=poly('rock_face_03');c=flat(c,.4,80);return mix(c,grey(c)[...,None]*C(1.1,1.0,.86),.62)*1.25,n*1.2,np.clip(r,.7,1)
def roof():
    c,n,r=poly('plaster_grey_04');g=grey(flat(c,.3,80));g=g/g.mean();a,b,_=cells(9,141,warp=.05);cr=sm(.006,.0015,b-a);d=sm(-.6,1.6,noise(2.6,142,lo=1,hi=18));fine=noise(.9,143,lo=20,hi=250*K);c=(.30*g*(1+.05*fine))[...,None]*C(1,.96,.88);c=mix(c,C(.42,.355,.265)*(1+.06*fine[...,None]),d*.55);c=c*(1-.4*gaussian_filter(cr,.6))[...,None];return c,n*.8+nrm(gaussian_filter(-cr*2.,.7,mode='wrap'),.3),np.full((N,N),.93)
def marble():
    c,n,r=acg('Marble012');g=grey(c);g=g/g.mean();y,x=np.mgrid[0:N,0:N]/N;fx,fy=(x*4)%1,(y*4)%1;d=np.minimum(np.minimum(fx,1-fx),np.minimum(fy,1-fy))/4;m=sm(.0008,.0022,d);c=(.66*(1+.35*(g-1)))[...,None]*C(1,.985,.95);c=mix(C(.40,.38,.35)*np.ones((N,N,1),np.float32),c,m);return c,nrm(gaussian_filter(m,.6,mode='wrap'),.5),np.full((N,N),.32)
def ctile():  # glazed tile of domes and minarets: eight-pointed stars in blue, white and gold
    y,x=np.mgrid[0:N,0:N]/N*4;fx=(x%1)-.5;fy=(y%1)-.5;a=np.abs(fx);b=np.abs(fy);st=np.minimum(np.maximum(a,b),(a+b)*.7071);idd=(np.floor(x)+np.floor(y))%2;e=(np.minimum(np.minimum(x%.25,.25-x%.25),np.minimum(y%.25,.25-y%.25)));c=np.where((st<.30)[...,None],C(.02,.20,.42),C(.02,.42,.50));c=np.where(((st>.30)&(st<.345))[...,None],C(.72,.70,.62),c);c=np.where((st<.16)[...,None],C(.60,.42,.10),c);c=np.where((st<.10)[...,None],C(.70,.70,.66),c);c=np.where(((a+b>.86))[...,None],C(.70,.70,.66),c);m=sm(.002,.010,e);c=c*(1+.05*noise(1.2,151,lo=4,hi=60)[...,None]);c=mix(C(.35,.34,.31)*np.ones((N,N,1)),c,m*.8+.2);return c,nrm(gaussian_filter(m,.8,mode='wrap'),.35),np.full((N,N),.22)
def cloth():
    c,n,r=acg('Fabric019');g=grey(c);g=g/g.mean();return (g*.62)[...,None]*C(1,1,1),n,np.full((N,N),.95)
def planks():  # wooden boards and trunks
    c,n,r=acg('Wood048');c=np.rot90(c).copy();g=grey(c);g=g/g.mean();return mix(c,(g*.42)[...,None]*C(1.1,.96,.78),.35),np.stack([-np.rot90(n)[...,1],np.rot90(n)[...,0]],-1),np.full((N,N),.62)
def bark():  # Poly Haven bark_brown_02, from the leaves folder of ez-tree
    d=os.environ.get('BARK');f=lambda n,m='RGB':np.asarray(Image.open(d+'/oak_'+n+'_1k.jpg').convert(m).resize((N,N),Image.LANCZOS)).astype(np.float32)/255
    return lin(f('color')),f('normal')[...,:2]*2-1,f('roughness','L')
# ── what a bazaar is made of ──
def fruit():  # a heap of round fruit seen from above; the colour comes from the thing that wears it
    nx,ny=8,10;r=R(161);i,j=np.meshgrid(np.arange(nx),np.arange(ny));p=np.stack([(i+.5*(j%2)+.25)/nx,(j+.5)/ny],-1).reshape(-1,2)+r.normal(size=(nx*ny,2))*.008;p%=1;q=len(p);z0=r.normal(size=q)*.010;rad=.075*(1+.05*r.normal(size=q));t=cKDTree(p,boxsize=1)
    y,x=np.mgrid[0:N,0:N]/N;P=np.stack([x,y],-1).reshape(-1,2);d,k=t.query(P,k=7);h=z0[k]+np.sqrt(np.clip(rad[k]**2-d**2,0,None));h=np.where(d<rad[k],h,-1);b=h.argmax(1);a=np.arange(len(P));w=k[a,b];H=np.clip(h[a,b],0,None);e=P-p[w];e-=np.round(e);n=np.stack([e[:,0],-e[:,1]],-1)/rad[w][:,None];n=np.where((h[a,b]>0)[:,None],n,0).reshape(N,N,2);H=H.reshape(N,N);w=w.reshape(N,N)
    tone=(.88+.2*r.random(q))[w];tint=np.stack([1+.015*r.normal(size=q),1+.03*r.normal(size=q),1+.04*r.normal(size=q)],-1)[w];ao=sm(.012,.058,H);c=(.62*tone*(.16+.84*ao)*(1+.03*noise(1.4,162,lo=8,hi=120)))[...,None]*tint
    st=r.random((q,2))*.8-.4;ex=(e/rad[:,None][w.ravel()]).reshape(N,N,2);ds=np.hypot(ex[...,0]-st[w][...,0],ex[...,1]-st[w][...,1]);on=(r.random(q)<.55)[w];c=c*(1-.62*on*sm(.13,.05,ds))[...,None];return c,n*.93,np.clip(.34+.05*noise(1.5,163,lo=8,hi=80)+.4*(1-ao),.2,.95)
def leafy():  # herbs, lettuce and greens in bunches
    r=R(171);S=N;Cc=np.zeros((S,S,3),np.float32)+C(.012,.022,.008);Hh=np.full((S,S),-1.,np.float32);Nn=np.zeros((S,S,2),np.float32);kinds=[(C(.045,.16,.028),.050,.42),(C(.085,.24,.035),.070,.55),(C(.030,.115,.030),.042,.36),(C(.16,.34,.06),.085,.62),(C(.055,.19,.05),.035,.5)]
    bn=[(r.random(),r.random(),r.integers(5),r.random()*6.28) for _ in range(74)]
    for m in range(9000):
        bx_,by_,k,ba=bn[r.integers(len(bn))];col,ln,wd=kinds[k];a=r.random()*6.28;ra=.085*np.sqrt(r.random());cx,cy=bx_+np.cos(a)*ra,by_+np.sin(a)*ra;an=a+r.normal()*.7;L_=ln*(.7+.6*r.random())*S/.8*.8;W_=L_*wd*(.8+.4*r.random());z=r.random()+.4*(1-ra/.085);rr=int(L_*.6)+2;X=np.arange(-rr,rr+1);u,v=np.meshgrid(X,X);cu=u*np.cos(an)+v*np.sin(an);cv=-u*np.sin(an)+v*np.cos(an);t=cu/L_+.5;hw=W_*.5*np.clip(np.sin(np.pi*np.clip(t,0,1))**.75,0,1)*(1+.10*np.sin(t*40));M=(t>0)&(t<1)&(np.abs(cv)<hw);iy=(int(cy*S)+v)%S;ix=(int(cx*S)+u)%S;M&=z>Hh[iy,ix];s=cv/np.maximum(hw,1);rib=np.exp(-(cv/1.1)**2);vein=.5+.5*np.sin((t*13+np.abs(s)*3.)*6.28);lit=(.62+.5*z)*(1-.18*np.abs(s))*(.93+.07*vein)*(.85+.3*r.random());cc=col*lit[...,None];cc=mix(cc,np.broadcast_to(C(.30,.42,.16),cc.shape),rib*.45);Hh[iy[M],ix[M]]=z;Cc[iy[M],ix[M]]=cc[M];tl=np.clip(s*.75,-1,1)+.25*np.sign(cv)*(1-rib);Nn[iy[M],ix[M],0]=(-np.sin(an)*tl)[M]*.6;Nn[iy[M],ix[M],1]=-(np.cos(an)*tl)[M]*.6
    return np.clip(Cc,0,1),np.clip(Nn,-.9,.9),np.full((N,N),.55)
PACK=[(.62,.03,.03),(.72,.36,.02),(.74,.58,.05),(.06,.36,.11),(.03,.16,.50),(.70,.70,.68),(.30,.05,.28),(.05,.42,.50),(.80,.20,.28),(.14,.07,.035),(.52,.30,.12),(.10,.10,.11)]
class Shelf:  # a picture of goods, painted four times finer: colour, height
    def __init__(s,W,seed,q=4):s.q=q;s.n=N*q;s.W=W;s.c=np.zeros((s.n,s.n,3),np.float32);s.h=np.zeros((s.n,s.n),np.float32);s.g=np.full((s.n,s.n),.55,np.float32);s.r=R(seed)
    def px(s,v):return int(round(v/s.W*s.n))
    def put(s,x,y,w,h,col,H=1.,gl=.45,mask=None,shade=None):  # x from the left, y up from below; col one colour or a picture
        a,b=s.px(x),s.px(x+w);c0,d=s.px(y),s.px(y+h);
        if b<=a or d<=c0:return
        ix=np.arange(a,b)%s.n;iy=(s.n-1-np.arange(c0,d))%s.n;u=(np.arange(b-a)+.5)/(b-a);v=(np.arange(d-c0)+.5)/(d-c0);U_,V_=np.meshgrid(u,v);M=np.ones_like(U_,bool) if mask is None else mask(U_,V_);sh=np.ones_like(U_) if shade is None else shade(U_,V_);cc=np.array(col,np.float32) if not callable(col) else col(U_,V_);cc=np.broadcast_to(cc,(d-c0,b-a,3))*sh[...,None];hh=H(U_,V_) if callable(H) else np.full_like(U_,H);G=np.ix_(iy,ix);s.c[G]=np.where(M[...,None],cc,s.c[G]);s.h[G]=np.where(M,hh,s.h[G]);s.g[G]=np.where(M,gl,s.g[G])
    def text(s,x,y,w,h,col,H=1.):  # lines that look like print from two metres away
        r=s.r;t=0
        while t<w-.004:
            q=min(.004+r.random()*.010,w-t);s.put(x+t,y+h*.12*r.random(),q,h*(.65+.35*r.random()),col,H);t+=q+.0025
    def label(s,x,y,w,h,base,H,gl=.4):
        r=s.r;k=r.integers(6);c1=np.array(PACK[r.integers(len(PACK))]);wh=np.array((.74,.73,.69));ink=wh if np.mean(base)<.3 else np.array(PACK[r.integers(5)])*.8
        if k==0:s.put(x,y+h*.30,w,h*.34,wh,H,gl);s.text(x+w*.12,y+h*.40,w*.76,h*.15,c1*.7,H)
        elif k==1:s.put(x+w*.14,y+h*.34,w*.72,h*.42,c1,H,gl,mask=lambda u,v:(u-.5)**2+(v-.5)**2<.25);s.text(x+w*.2,y+h*.48,w*.6,h*.13,wh,H);s.text(x+w*.2,y+h*.12,w*.6,h*.07,ink,H)
        elif k==2:
            for i in range(3):s.put(x,y+h*(.12+i*.1),w,h*.05,c1,H,gl)
            s.text(x+w*.1,y+h*.56,w*.8,h*.2,ink,H)
        elif k==3:s.put(x,y,w,h,lambda u,v:np.where((v>u*.6+.2)[...,None],c1,np.array(base)),H,gl);s.text(x+w*.1,y+h*.3,w*.8,h*.17,wh,H)
        elif k==4:s.put(x+w*.08,y+h*.08,w*.84,h*.84,wh,H,gl);s.put(x+w*.14,y+h*.14,w*.72,h*.40,c1,H,gl);s.text(x+w*.16,y+h*.64,w*.68,h*.16,np.array(base)*.8,H)
        else:s.put(x+w*.1,y+h*.15,w*.8,h*.3,lambda u,v:mix(np.broadcast_to(c1,u.shape+(3,)),np.array((.8,.7,.3)),(np.hypot(u-.5,v-.5)<.32)*.9),H,gl);s.text(x+w*.12,y+h*.6,w*.76,h*.2,ink,H)
    def box(s,x,y,w,h,base,H=1.):s.put(x,y,w,h,base,H,.45,shade=lambda u,v:(.90+.10*v)*(1-.35*sm(.03,.0,np.minimum(u,1-u))));s.label(x+w*.04,y+h*.03,w*.92,h*.94,base,H)
    def round(s,x,y,w,h,base,cap=None,neck=0,H=1.):
        sh=lambda u,v:.42+.70*np.sqrt(np.clip(1-(2*u-1)**2,0,1))**.8+.28*np.exp(-((u-.30)/.05)**2);dome=lambda u,v:H*(.4+.6*np.sqrt(np.clip(1-(2*u-1)**2,0,1)));bh=h*(1-neck)
        s.put(x,y,w,bh,base,dome,.28,shade=sh);k=s.r.integers(3);c1=np.array(PACK[s.r.integers(len(PACK))]);s.put(x,y+bh*.22,w,bh*.46,np.array((.72,.71,.66)) if k<2 else c1,dome,.45,shade=sh);s.put(x+w*.18,y+bh*.36,w*.64,bh*.16,c1*.7 if k<2 else (.75,.74,.7),dome,.45,shade=sh)
        if neck:s.put(x,y+bh,w,h*neck*.55,base,dome,.28,mask=lambda u,v:np.abs(u-.5)<.5-.33*v,shade=sh);s.put(x+w*.33,y+bh+h*neck*.5,w*.34,h*neck*.5,cap or (.65,.05,.05),dome,.4,shade=sh)
        elif cap:s.put(x,y+h*.86,w,h*.14,cap,dome,.35,shade=sh)
    def bag(s,x,y,w,h,base,H=1.):
        r=s.r;f=r.random()*6;s.put(x,y,w,h,base,lambda u,v:H*(.5+.5*np.sin(np.pi*u)**.5*np.sin(np.pi*np.clip(v,.02,.98))**.4),.3,mask=lambda u,v:np.abs(u-.5)<.5-.05*np.sin(v*9+f)-.06*sm(.85,1,v),shade=lambda u,v:(.62+.45*np.sin(np.pi*u)**.6)*(1+.10*np.sin(u*17+v*7+f)));s.label(x+w*.14,y+h*.16,w*.72,h*.62,base,H,.3)
    def done(s,k=.9):
        q=s.q;f=lambda a:a.reshape(N,q,N,q,-1).mean((1,3)).squeeze();c=f(s.c);H=f(s.h);return np.clip(c,0,1),nrm(gaussian_filter(H,.8,mode='wrap')*2.2,k),np.clip(f(s.g),.05,1)
def goods():  # four full shelves of a grocery, 40 cm each
    s=Shelf(1.6,181);r=s.r;s.put(0,0,1.6,1.6,(.10,.095,.085),0.,.9)
    for k in range(4):
        y=k*.4;s.put(0,y+.24,1.6,.16,(.045,.042,.038),0.,.9,shade=lambda u,v:1-.6*v);s.put(0,y,1.6,.035,(.44,.44,.42),1.3,.5,shade=lambda u,v:.75+.35*v);
        for i in range(8):
            if r.random()<.75:s.put(i*.2+.06,y+.006,.055,.024,(.78,.74,.30) if r.random()<.5 else (.75,.75,.72),1.32,.6);s.text(i*.2+.066,y+.011,.042,.012,(.06,.05,.05),1.32)
        x=0.
        while x<1.56:
            base=np.array(PACK[r.integers(len(PACK))])*(.75+.4*r.random());m=r.random();n=r.integers(2,6);Y=y+.035
            if k==0:kind=('bag','bottle','bag','box')[int(m*4)];w,h=(.17+.05*r.random(),.25+.06*r.random()) if kind=='bag' else (.10+.03*r.random(),.27+.05*r.random());n=min(n,3)
            elif k==1:kind=('can','can','jar','bottle')[int(m*4)];w,h=(.072+.02*r.random(),.11+.05*r.random()) if kind!='bottle' else (.07,.25+.05*r.random())
            elif k==2:kind=('box','box','box','jar')[int(m*4)];w,h=(.10+.09*r.random(),.17+.12*r.random()) if kind=='box' else (.085,.15)
            else:kind=('bag','box','bottle','bag')[int(m*4)];w,h=(.12+.05*r.random(),.17+.06*r.random()) if kind=='bag' else (.065+.05*r.random(),.16+.1*r.random())
            st=r.bit_generator.state
            for i in range(n):
                if x+w>1.598:break
                r.bit_generator.state=st;a=dict(H=1.);ww=w*.95
                for z in range(2 if kind in('can',) and h<.15 else 1):
                    r.bit_generator.state=st;yy=Y+z*h
                    if kind=='box':s.box(x,yy,ww,h,base)
                    elif kind=='bag':s.bag(x,yy,ww,h,base)
                    elif kind=='can':s.round(x,yy,ww,h,(.55,.55,.54) if m<.12 else base)
                    elif kind=='jar':s.round(x,yy,ww,h,base*.6+np.array((.12,.08,.04)),cap=(.62,.52,.20))
                    else:s.round(x,yy,ww,h,base,neck=.30)
                x+=w
            r.bit_generator.state=st;r.random(9);x+=.004+.012*r.random()
    return s.done()
def garment():  # clothes on a rail above, folded piles below
    s=Shelf(1.6,191);r=s.r;s.put(0,0,1.6,1.6,(.085,.08,.075),0.,.95);CL=[(.55,.06,.05),(.05,.10,.30),(.66,.64,.60),(.05,.05,.055),(.30,.22,.14),(.07,.26,.16),(.62,.45,.10),(.42,.12,.30),(.10,.30,.46),(.60,.32,.26),(.33,.34,.36),(.20,.05,.07),(.72,.58,.44)]
    for y,h in((0,.24),(.25,.24)):
        s.put(0,y,1.6,.022,(.42,.40,.36),1.3,.6);x=0.
        while x<1.57:
            w=min(.24+.05*r.random(),1.598-x);yy=y+.022;top=y+h-.03-.05*r.random()
            while yy<top:
                t=.016+.016*r.random();c=np.array(CL[r.integers(len(CL))])*(.7+.5*r.random());sl=(r.random()-.5)*.2;s.put(x+.006*r.random(),yy,w*.96,t,c,lambda u,v:.5+.5*np.sqrt(np.clip(1-(2*v-1)**2,0,1)),.95,shade=lambda u,v:(.45+.62*np.sqrt(np.clip(1-(2*v-1)**2,0,1)))*(1+.06*np.sin(u*9+sl*30)));
                if r.random()<.3:s.put(x+w*.62,yy+t*.2,.03,t*.5,(.74,.73,.70),1.1,.6)
                yy+=t
            x+=w+.006
    s.put(0,1.545,1.6,.022,(.50,.50,.50),1.4,.35,shade=lambda u,v:.5+.7*np.sin(np.pi*v));x=0.
    while x<1.56:
        front=r.random()<.13;w=min(.40+.06*r.random() if front else .035+.035*r.random(),1.598-x);L_=.62+.38*r.random() if not front else .66+.3*r.random();c=np.array(CL[r.integers(len(CL))])*(.7+.5*r.random());ph=r.random()*6;pt=r.integers(4);c2=np.array(CL[r.integers(len(CL))]);y1=1.53;L_=min(L_,.98)
        if front:
            col=lambda u,v:np.where((((u*9+v*14)%1<.32) if pt==1 else ((np.sin(u*40)*np.sin(v*60))>.55) if pt==2 else np.zeros_like(u,bool))[...,None],c2,c);s.put(x,y1-L_,w,L_,col,lambda u,v:.6+.35*np.sin(u*22+v*3+ph)*.4,.95,mask=lambda u,v:(np.abs(u-.5)<np.where(v>.80,.5-.62*(v-.80)/.20*.6,.36+.10*(1-v)))&~((v>.93)&(np.abs(u-.5)<.10)),shade=lambda u,v:.72+.26*np.sin(u*20+np.sin(v*5+ph)*1.2)*(.4+.6*(1-v))+.1);s.put(x+w/2-.002,y1-L_*.75,.004,L_*.62,c*.45,1.,.9)
        else:s.put(x,y1-L_,w,L_,c,lambda u,v:.5+.5*np.sin(np.pi*u),.95,mask=lambda u,v:np.abs(u-.5)<.5-.35*sm(.93,1.,v),shade=lambda u,v:(.42+.62*np.sin(np.pi*np.clip(u,.02,.98))**.7)*(1+.10*np.sin(v*11+ph+u*4)))
        s.put(x+w/2-.003,y1-.005,.006,.03,(.45,.45,.46),1.3,.4);x+=w*(.98 if front else .9)
    return s.done(.8)
def tarp():  # plastic sheet: weave, folds from its packet, wrinkles
    y,x=np.mgrid[0:N,0:N]/N;w=noise(2.4,201,lo=2,hi=40);w2=noise(2.6,202,lo=4,hi=60);f=np.zeros((N,N))
    for k in range(6):
        for a in(x,y):
            d=np.abs((a-k/6+.5)%1-.5)+noise(3,210+k,lo=1,hi=6)*.0012;f+=np.exp(-(d/.0035)**2)*(1 if (k%2) else -.8)
    we=np.sin(x*N*np.pi*.5)*np.sin(y*N*np.pi*.5);h=.55*w+.22*w2+.55*f;c=.62*(1+.05*w)*(1-.12*np.abs(f))*(1+.03*we);d=sm(.6,2.2,noise(2.6,203,lo=1,hi=14));c=c*(1-.18*d);return c[...,None]*C(1,.995,.98),nrm(gaussian_filter(h,1.8,mode='wrap'),.9),np.clip(.46+.08*w2+.25*d,.25,.95)
L=[('asphalt',lambda:asphalt(1)),('oldasphalt',lambda:asphalt(2,True)),('plaster',plaster),('paint',paint),('block',block),('stone',stone),('ybrick',ybrick),('render',render),('paving',paving),('paver',paver),('tiles',tiles),('corr',corr),('metal',metal),('rust',rust),('wood',wood),('soil',soil),('gravel',gravel),('grass',grass),('weeds',weeds),('field',field),('rock',rock),('roof',roof),('marble',marble),('ctile',ctile),('cloth',cloth),('planks',planks),('bark',bark),('fruit',fruit),('leafy',leafy),('goods',goods),('garment',garment),('tarp',tarp)]
def make(i):
    c,n,r=L[i][1]();c=np.clip(srgb(np.clip(c,0,1)),0,1);n=np.clip(n,-.98,.98);r=np.clip(r,.04,1);a=np.concatenate([c,np.ones((N,N,1))],-1);b=np.stack([n[...,0]*.5+.5,n[...,1]*.5+.5,r,np.ones((N,N))],-1);return a[::-1].astype(np.float32),b[::-1].astype(np.float32)
def mips(a,col):
    o=[a];
    while o[-1].shape[0]>1:
        q=o[-1];q=lin(q) if col else q;q=(q[::2,::2]+q[1::2,::2]+q[::2,1::2]+q[1::2,1::2])/4;o.append(srgb(q) if col else q)
    return o
def enc(j):
    from astc_encoder import ASTCConfig,ASTCContext,ASTCImage,ASTCProfile,ASTCSwizzle,ASTCType
    i,k=j;a=make(i)[k];cfg=ASTCConfig(ASTCProfile.LDR_SRGB if k==0 else ASTCProfile.LDR,6,6,1,98 if N<1024 else 60);ctx=ASTCContext(cfg);sw=ASTCSwizzle.from_str('RGBA');out=[]
    for m in mips(a,k==0):
        d=(np.clip(m,0,1)*255+.5).astype(np.uint8);h,w=d.shape[:2];out.append(ctx.compress(ASTCImage(ASTCType.U8,w,h,1,d.tobytes()),sw))
    return out
if __name__=='__main__':
    if len(sys.argv)>1:
        pick=[i for i,q in enumerate(L) if len(sys.argv)<3 or q[0] in sys.argv[2:]]
        with ProcessPoolExecutor(4) as ex:M=list(ex.map(make,pick))
        S=230 if len(pick)>7 else 512;W=Image.new('RGB',(S*2*min(7,len(pick)),((len(pick)+6)//7)*S))
        for i,(a,b) in enumerate(M):
            n=np.dstack([b[...,0]*2-1,b[...,1]*2-1,np.zeros((N,N))]);n[...,2]=np.sqrt(np.clip(1-(n[...,:2]**2).sum(-1),.05,1));l=np.clip(n@(np.array([-.55,.55,.63])),0,1)*1.35+.25;c=lin(a[...,:3])*l[...,None];p=lambda q:Image.fromarray((np.clip(srgb(np.clip(q,0,1)),0,1)[::-1]*255).astype(np.uint8)).resize((S,S),Image.LANCZOS);x,y=i%7*S*2,i//7*S;W.paste(p(lin(a[...,:3])),(x,y));W.paste(p(c),(x+S,y));print(pick[i],L[pick[i]][0],'mean',np.round(lin(a[...,:3]).mean((0,1)),3))
        W.save(sys.argv[1],quality=90);sys.exit()
    O=os.environ['OUT'];os.makedirs(O,exist_ok=True);J=[(i,k) for k in(0,1) for i in range(len(L))];OLD={}
    if os.environ.get('KEEP') and os.path.exists(O+'/mat.bin'):  # layers that are packed already stay as they are
        q=open(O+'/mat.bin','rb').read();m=struct.unpack('<I',q[:4])[0];H=json.loads(q[4:4+m]);o=4+m
        for k in(0,1):
            z=H['size']
            for l in range(H['levels']):
                u=((z+5)//6)**2*16
                for nm in H['names']:OLD.setdefault((nm,k),[]).append(q[o:o+u]);o+=u
                z=max(1,z//2)
    for nm in os.environ.get('REDO','').split():OLD.pop((nm,0),0);OLD.pop((nm,1),0)  # REDO="plaster …" packs these again
    D=[j for j in J if (L[j[0]][0],j[1]) not in OLD]
    with ProcessPoolExecutor(4) as ex:NEW=dict(zip(D,ex.map(enc,D)));M=list(ex.map(make,range(len(L))))
    E_=[OLD.get((L[i][0],k)) or NEW[i,k] for i,k in J]
    n=len(L);lv=len(E_[0]);body=b''.join(b''.join(E_[k*n+i][m] for i in range(n)) for k in(0,1) for m in range(lv));h=json.dumps(dict(n=n,size=N,levels=lv,block=6,names=[q[0] for q in L])).encode();h+=b' '*(-len(h)%4);open(O+'/mat.bin','wb').write(struct.pack('<I',len(h))+h+body)
    for k,f in((0,'a'),(1,'n')):
        s=256;W=np.zeros((s*((n+6)//7),s*7,3),np.uint8)
        for i in range(n):W[i//7*s:i//7*s+s,i%7*s:i%7*s+s]=(np.clip(mips(M[i][k],k==0)[2],0,1)[...,:3]*255+.5).astype(np.uint8)
        Image.fromarray(W).save(O+f'/{f}.webp',quality=82 if k==0 else 88,method=6)
    print(n,'layers',len(body)//1024,'KB')
