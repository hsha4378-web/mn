"""Surface materials of the town as two texture arrays: colour, and normal.xy + roughness.
ASSETS=<package folder of com.mavrodiev.asset-library> BARK=<ez-tree/src/lib/assets/bark> OUT=<www/mat> python3 tools/mats.py [preview.jpg]
Scans are CC0 (Poly Haven, ambientCG); blocks, stone facing, bricks, pavers, corrugated sheet, render and asphalt are made here."""
import numpy as np,os,sys,struct,json
from PIL import Image
from scipy.spatial import cKDTree
from scipy.ndimage import gaussian_filter,map_coordinates
from concurrent.futures import ProcessPoolExecutor
A=os.environ['ASSETS']+'/Textures/';N=512;R=np.random.default_rng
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
    return np.stack([(np.roll(h,1,1)-np.roll(h,-1,1))*k,-(np.roll(h,1,0)-np.roll(h,-1,0))*k],-1)  # row 0 is the top, y points up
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
    c,n,r=poly('plaster_grey_04');c=flat(c,.55,70);return c,n*1.1,np.clip(r,.6,1)
def paint():
    c,n,r=acg('PaintedPlaster004');g=grey(c);g=g/g.mean();g=1+(g-1)*.42;m=noise(2.4,31,lo=1,hi=40);g=g*(1+.022*m);return (g*.62)[...,None]*C(1,1,1),n*.8,np.clip(r if r is not None else np.full((N,N),.85),.55,1)
def bricks(W,H,rows,cols,mort,seed,shift=.5,round_=.0015):
    # running bond over a tile of W×H metres → id, distance to the joint, local coordinates
    y,x=np.mgrid[0:N,0:N]/N;x=x*W;y=y*H;w=noise(3,seed,lo=2,hi=24)*.0008;x=x+w;y=y+noise(3,seed+1,lo=2,hi=24)*.0008;bh=H/rows;bw=W/cols;j=np.floor(y/bh).astype(int);xs=x+(j%2)*shift*bw;i=np.floor(xs/bw).astype(int)%cols;fx=xs%bw;fy=y%bh;dx=np.minimum(fx,bw-fx);dy=np.minimum(fy,bh-fy);d=np.minimum(dx,dy)-mort/2;return (j%rows)*cols+i,d,fx/bw,fy/bh
def block():
    W=2.;idd,d,fx,fy=bricks(W,W,10,5,.012,41);r=R(43);t=r.random(50);k=r.random(50);base,_,_=poly('plaster_grey_04');base=grey(flat(base,.8,40));base=base/base.mean();det=noise(1.2,45,lo=20,hi=250);pit=sm(1.6,2.6,noise(.6,47,lo=30,hi=250));ed=d+noise(1.6,49,lo=8,hi=120)*.0011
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
    rk,_,_=poly('rock_face_03');g=grey(rk);g=g/gaussian_filter(g,10,mode='wrap');g=np.clip(g,.4,1.8);fine=noise(1.1,65,lo=16,hi=250);mid=noise(1.8,66,lo=5,hi=60);r=R(67);t=r.random((k,3));base=[C(.56,.47,.34),C(.62,.54,.42),C(.50,.40,.27),C(.60,.50,.39),C(.52,.45,.36),C(.63,.57,.48)];B=np.stack([base[int(v*6)%6]*(.86+.28*w) for v,w in t[:,:2]]);ed=d-.006+fine*.0009;m=sm(.0,.006,ed);dome=sm(.0,.045,ed)
    c=B[idd]*(.80+.20*g+.055*mid+.05*fine)[...,None];mo=C(.40,.37,.32)*(1+.06*fine[...,None]);c=mix(mo,c,m)*(1-.16*(1-dome))[...,None];h=m*1.2+dome*1.4+((g-1)*1.3+mid*.42+fine*.16)*m;return c,nrm(gaussian_filter(h,.7,mode='wrap'),.42),.86+.05*np.clip(fine,-1,1)
def ybrick():
    W=1.5;idd,d,fx,fy=bricks(W,W,20,6,.011,71);r=R(73);t=r.random((120,3));fine=noise(1.0,75,lo=20,hi=250);mid=noise(2.,76,lo=3,hi=40);ed=d+noise(1.4,77,lo=10,hi=120)*.0009;m=sm(.0,.003,ed);base=np.stack([mix(C(.56,.43,.26),C(.64,.53,.36),np.float32(a))*(.84+.3*b) if e>.12 else C(.50,.33,.19)*(.8+.4*b) for a,b,e in t]);c=base[idd]*(1+.07*fine+.05*mid)[...,None];mc=C(.42,.39,.34)*(1+.07*fine[...,None]);c=mix(mc,c,m);h=m*1.1+fine*.14;return c,nrm(gaussian_filter(h,.6,mode='wrap'),.6),np.full((N,N),.9)
def render():  # sprayed cement
    a=noise(.9,81,lo=22,hi=130);b=noise(1.2,82,lo=60,hi=250);h=np.maximum(sm(-.1,1.5,a),sm(.6,2.,b)*.6);big=noise(2.2,83,lo=1,hi=14);g=.34*(1+.05*big)*(.80+.30*h);return g[...,None]*C(1,.97,.9),nrm(gaussian_filter(h,.8,mode='wrap'),1.5),np.full((N,N),.96)
def paving():
    c,n,r=poly('concrete_pavement_02');c=flat(c,.5,80);return mix(c,(grey(c)*1.02)[...,None]*C(1,.99,.95),.55),n,np.clip(r,.55,1)
def paver():  # herringbone 20×10 cm
    W=1.6;y,x=np.mgrid[0:N,0:N]/N*W;w=noise(3,91,lo=2,hi=16)*.0011;x=x+w;y=y+w[::-1];u=x/.1;v=y/.1;i=np.floor(u).astype(int);j=np.floor(v).astype(int);k=(i-j)%4;hor=k<2;fx=u-i;fy=v-j;X=np.where(hor,fx+k,fx);Y=np.where(hor,fy,fy+(3-k));LX=np.where(hor,2,1);LY=np.where(hor,1,2);d=np.minimum(np.minimum(X,LX-X),np.minimum(Y,LY-Y))*.1-.0022;ax=np.where(hor,i-k,i)%16;ay=np.where(hor,j,j-(3-k))%16;idd=ax*16+ay
    r=R(93);t=r.random((256,2));fine=noise(.9,95,lo=20,hi=250);m=sm(.0,.0035,d);dm=sm(0,.012,d);c=(.27*(.86+.28*t[idd,0])*(1+.08*fine))[...,None]*C(1,.97,.92);c=mix(C(.17,.145,.11)*(1+.1*fine[...,None]),c,m);h=m*.9+dm*.9+fine*.1;return c,nrm(gaussian_filter(h,.6,mode='wrap'),.55),np.full((N,N),.9)
def tiles():
    c,n,r=poly('large_floor_tiles_02');g=grey(flat(c,.6,60));g=g/g.mean();return (g*.40)[...,None]*C(1,.95,.86),n,np.clip(r*.9,.3,1)
def corr():
    y,x=np.mgrid[0:N,0:N]/N;ph=x*16;f=ph-np.floor(ph);h=sm(.12,.32,f)-sm(.62,.82,f);st=noise(2.,101,lo=1,hi=60);st=gaussian_filter(st,[14,0],mode='wrap');st/=st.std();g=.55*(1+.03*st)*(.93+.07*h);sc=np.zeros((N,N));
    for yy in(.25,.75):sc=np.maximum(sc,sm(.0065,.004,np.hypot((f-.47)/16,(y-yy))))
    g=g*(1-.45*sc);return g[...,None]*C(1,1,1),nrm(gaussian_filter(h,1.,mode='wrap')*3,1.3),np.clip(.42+.06*st,.25,.8)
def metal():
    c,n,r=acg('Metal041A');g=grey(c);g=g/g.mean();sp=noise(1.1,111,lo=8,hi=160);b=noise(2.4,112,lo=1,hi=20);ch=sm(2.2,2.9,sp+.5*b);sc=gaussian_filter(R(113).random((N,N))**40,[7,.5],mode='wrap');sc=np.clip(sc/sc.max()*1.4,0,1);col=(.62*(1+.5*(g-1))*(1+.02*b)*(1-.12*sc))[...,None]*C(1,1,1);col=mix(col,C(.20,.095,.045)*(1+.15*sp[...,None]*.3),ch*.8);return col,n*.6+nrm(gaussian_filter(-ch,.7,mode='wrap'),.35),np.clip(.42+.08*b*.5+.4*ch,.2,1)
def rust():
    a=noise(1.6,121,lo=2,hi=250);b=noise(2.4,122,lo=1,hi=18);t=sm(-1.2,1.3,a*.6+b*.7);c=mix(C(.12,.055,.028),C(.33,.15,.062),t);c=mix(c,C(.21,.20,.19),sm(1.1,1.8,b-.3*a)*.7);c=c*(1+.10*noise(.7,123,lo=30,hi=250)[...,None]);return c,nrm(gaussian_filter(a,.7,mode='wrap'),.18),np.full((N,N),.88)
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
    c,n,r=poly('plaster_grey_04');g=grey(flat(c,.3,80));g=g/g.mean();a,b,_=cells(9,141,warp=.05);cr=sm(.006,.0015,b-a);d=sm(-.6,1.6,noise(2.6,142,lo=1,hi=18));fine=noise(.9,143,lo=20,hi=250);c=(.30*g*(1+.05*fine))[...,None]*C(1,.96,.88);c=mix(c,C(.42,.355,.265)*(1+.06*fine[...,None]),d*.55);c=c*(1-.4*gaussian_filter(cr,.6))[...,None];return c,n*.8+nrm(gaussian_filter(-cr*2.,.7,mode='wrap'),.3),np.full((N,N),.93)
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
L=[('asphalt',lambda:asphalt(1)),('oldasphalt',lambda:asphalt(2,True)),('plaster',plaster),('paint',paint),('block',block),('stone',stone),('ybrick',ybrick),('render',render),('paving',paving),('paver',paver),('tiles',tiles),('corr',corr),('metal',metal),('rust',rust),('wood',wood),('soil',soil),('gravel',gravel),('grass',grass),('weeds',weeds),('field',field),('rock',rock),('roof',roof),('marble',marble),('ctile',ctile),('cloth',cloth),('planks',planks),('bark',bark)]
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
        with ProcessPoolExecutor(4) as ex:M=list(ex.map(make,range(len(L))))
        S=230;W=Image.new('RGB',(S*2*7,((len(L)+6)//7)*S))
        for i,(a,b) in enumerate(M):
            n=np.dstack([b[...,0]*2-1,b[...,1]*2-1,np.zeros((N,N))]);n[...,2]=np.sqrt(np.clip(1-(n[...,:2]**2).sum(-1),.05,1));l=np.clip(n@(np.array([-.55,.55,.63])),0,1)*1.35+.25;c=lin(a[...,:3])*l[...,None];p=lambda q:Image.fromarray((np.clip(srgb(np.clip(q,0,1)),0,1)[::-1]*255).astype(np.uint8)).resize((S,S),Image.LANCZOS);x,y=i%7*S*2,i//7*S;W.paste(p(lin(a[...,:3])),(x,y));W.paste(p(c),(x+S,y));print(i,L[i][0],'mean',np.round(lin(a[...,:3]).mean((0,1)),3))
        W.save(sys.argv[1],quality=90);sys.exit()
    O=os.environ['OUT'];os.makedirs(O,exist_ok=True);J=[(i,k) for k in(0,1) for i in range(len(L))]
    with ProcessPoolExecutor(4) as ex:E_=list(ex.map(enc,J));M=list(ex.map(make,range(len(L))))
    n=len(L);lv=len(E_[0]);body=b''.join(b''.join(E_[k*n+i][m] for i in range(n)) for k in(0,1) for m in range(lv));h=json.dumps(dict(n=n,size=N,levels=lv,block=6,names=[q[0] for q in L])).encode();h+=b' '*(-len(h)%4);open(O+'/mat.bin','wb').write(struct.pack('<I',len(h))+h+body)
    for k,f in((0,'a'),(1,'n')):
        s=256;W=np.zeros((s*4,s*7,3),np.uint8)
        for i in range(n):W[i//7*s:i//7*s+s,i%7*s:i%7*s+s]=(np.clip(mips(M[i][k],k==0)[1],0,1)[...,:3]*255+.5).astype(np.uint8)
        Image.fromarray(W).save(O+f'/{f}.webp',quality=82 if k==0 else 88,method=6)
    print(n,'layers',len(body)//1024,'KB')
