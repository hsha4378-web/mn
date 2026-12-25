# The picture that all plants are cut from: eight cells of 1024 pixels, 4 across and 2 down.
#   LEAVES=<ez-tree/src/lib/assets/leaves> OUT=<www/mat> python3 tools/plants.py [preview.png]
# Twigs of ash, aspen, oak and pine are from ez-tree (MIT), piled up here to clusters; grass, wild flowers and oleander are drawn.
# plant.bin: header length, JSON, then ASTC 6x6 levels; the first row of the picture is its lower edge. plant.webp: the same for devices without ASTC.
import sys,os,json,struct,math,random,numpy as np
from PIL import Image,ImageDraw,ImageFilter
L=os.environ['LEAVES'].rstrip('/')+'/';C=1024;S=2;K=C/512
lin=lambda a:np.where(a<=.04045,a/12.92,((a+.055)/1.055)**2.4);srgb=lambda a:np.where(a<=.0031308,a*12.92,1.055*np.clip(a,0,None)**(1/2.4)-.055)
def src(n,f=None):
    a=np.asarray(Image.open(L+n+'_color.png').convert('RGBA')).astype(np.float32)/255
    if f:a=np.dstack([np.clip(f(a[...,:3]),0,1),a[...,3]])
    return a
def pile(items,seed,size=C):
    """twigs one over the other: (picture, base x, base y from the bottom, turn, scale, brightness)"""
    N=size*S;O=np.zeros((N,N,4),np.float32)
    for a,bx,by,ang,sc,br in items:
        im=np.dstack([np.clip(a[...,:3]*br,0,1),a[...,3:]]);im[...,:3]*=im[...,3:];ch=[]
        k=1024/(N*sc);c,s=math.cos(ang),math.sin(ang)
        # output → twig: base at the middle of its lower edge
        M=(k*c,k*s,512-k*(c*bx*N+s*(N-by*N)),-k*s,k*c,1020-k*(-s*bx*N+c*(N-by*N)))
        for q in range(4):ch.append(np.asarray(Image.fromarray(im[...,q]).transform((N,N),Image.AFFINE,M,Image.BICUBIC)))
        t=np.clip(np.dstack(ch),0,1);O=t+O*(1-t[...,3:])
    return O
def fan(a,n,seed,sp=1.15,sc=(.72,.98),dark=.42,by=(.0,.12)):
    r=random.Random(seed);I=[]
    for i in range(n):
        t=i/(n-1);an=(-1 if i%2 else 1)*sp*(1-t*.75)*r.uniform(.45,1);I.append((a,.5+r.uniform(-.05,.05),r.uniform(*by),an,r.uniform(*sc)*(1-.12*abs(an)),dark+(1-dark)*t*r.uniform(.9,1.05)))
    return pile(I,seed)
class Draw:
    def __init__(s,w=C,h=C):s.w,s.h=w*S,h*S;s.im=Image.new('RGBA',(s.w,s.h),(0,0,0,0));s.d=ImageDraw.Draw(s.im)
    def col(s,c,k=1):return tuple(int(255*min(1,max(0,v*k))) for v in c)+(255,)
    def blade(s,x,y,ln,lean,curl,wd,c0,c1,n=9):
        """a leaf of grass from its foot"""
        wd*=K
        P=[];a=lean
        for i in range(n+1):
            t=i/n;P.append((x,y,wd*(1-t)**.75*(.55+.45*min(1,t*5)),t));x+=math.sin(a)*ln/n;y-=math.cos(a)*ln/n;a+=curl/n
        for (x0,y0,w0,t0),(x1,y1,w1,t1) in zip(P,P[1:]):
            c=[p+(q-p)*t0 for p,q in zip(c0,c1)];s.d.polygon([(x0-w0,y0),(x0+w0,y0),(x1+w1,y1),(x1-w1,y1)],fill=s.col(c));s.d.polygon([(x0-w0,y0),(x0-w0*.1,y0),(x1-w1*.1,y1),(x1-w1,y1)],fill=s.col(c,.74))
        return P[-1][:2]
    def leaf(s,x,y,a,ln,wd,c):
        """a pointed leaf with a pale rib"""
        A=[];B=[];ca,sa=math.sin(a),-math.cos(a)
        for i in range(9):
            t=i/8;w=wd*math.sin(math.pi*min(1,t*1.02))**.8;px,py=x+ca*ln*t,y+sa*ln*t;A.append((px-sa*w,py+ca*w));B.append((px+sa*w,py-ca*w))
        s.d.polygon(A+B[::-1],fill=s.col(c));s.d.polygon(A+[(x+ca*ln*t/8,y+sa*ln*t/8) for t in range(8,-1,-1)],fill=s.col(c,.78));s.d.line([(x,y),(x+ca*ln*.95,y+sa*ln*.95)],fill=s.col(c,1.35),width=max(1,int(wd*.16)))
    def bloom(s,x,y,r,c,n=5,mid=(.9,.75,.2),rot=0):
        for i in range(n):
            a=rot+i*2*math.pi/n;px,py=x+math.cos(a)*r*.55,y+math.sin(a)*r*.55;q=r*.52;s.d.ellipse([px-q,py-q,px+q,py+q],fill=s.col(c,.86+.14*math.cos(a*2+1)))
        q=r*.24;s.d.ellipse([x-q,y-q,x+q,y+q],fill=s.col(mid))
    def out(s):
        a=np.asarray(s.im).astype(np.float32)/255;a=a.copy();a[...,:3]*=a[...,3:];return a
def grass(seed,dry=0,w=C,h=C//2):
    r=random.Random(seed);D=Draw(w,h);n=118
    for i in range(n):
        t=i/n;x=D.w*(.5+r.gauss(0,.19));x=min(D.w*.86,max(D.w*.14,x));k=.52+.48*t;b=r.random()
        if dry*r.random()>.42:c0=(.30*k,.27*k,.12*k);c1=(.72*k,.62*k,.36*k)
        else:c0=(.10*k,.17*k,.05*k);c1=((.32+.16*b)*k,(.52+.1*b)*k,(.13+.05*b)*k)
        ln=D.h*r.uniform(.42,.93)*(1-.35*abs(x/D.w-.5)*2);e=D.blade(x,D.h+4,ln,r.gauss(0,.16)+(x/D.w-.5)*.75,r.gauss(0,.65),r.uniform(3.2,6.6),c0,c1)
        if dry and r.random()<.24:
            for q in range(9):D.leaf(e[0],e[1]+q*5*K,r.uniform(-.55,.55),17*K,2.6*K,(.74*k,.64*k,.38*k))
    return D.out()
def flowers(seed,w=C,h=C//2):
    r=random.Random(seed);D=Draw(w,h)
    for i in range(64):
        t=i/64;k=.5+.5*t;x=D.w*min(.9,max(.1,.5+r.gauss(0,.2)));D.blade(x,D.h+4,D.h*r.uniform(.25,.6),r.gauss(0,.3)+(x/D.w-.5)*.6,r.gauss(0,.6),r.uniform(3,6),(.10*k,.17*k,.05*k),(.27*k,.44*k,.12*k))
    for i in range(26):
        x=D.w*min(.88,max(.12,.5+r.gauss(0,.22)));e=D.blade(x,D.h+4,D.h*r.uniform(.45,.86),r.gauss(0,.18)+(x/D.w-.5)*.6,r.gauss(0,.3),2.4,(.10,.18,.06),(.24,.36,.12));q=r.random();R=r.uniform(15,22)*K
        if q<.42:D.bloom(*e,R*1.15,(.80,.10,.05),4,(.06,.05,.05),r.random()*3)
        elif q<.75:D.bloom(*e,R*.85,(.93,.92,.88),9,(.92,.70,.10),r.random()*3)
        else:
            for z in range(7):D.bloom(e[0]+r.gauss(0,9*K),e[1]+r.gauss(0,12*K),8*K,(.93,.80,.10),4,(.8,.6,.1))
    return D.out()
def oleander(seed):
    r=random.Random(seed);D=Draw();H=D.h
    for i in range(170):
        t=i/170;k=.40+.62*t;a=max(-.95,min(.95,r.gauss(0,.52)));d=H*r.uniform(.05,.78);x=D.w*.5+math.sin(a)*d*.62;y=H-math.cos(a)*d;D.leaf(x,y,a+r.gauss(0,.42),H*r.uniform(.14,.21),H*r.uniform(.013,.02),((.20+.07*r.random())*k,(.37+.1*r.random())*k,.13*k))
    for i in range(13):
        a=max(-.8,min(.8,r.gauss(0,.42)));d=H*r.uniform(.42,.84);x=D.w*.5+math.sin(a)*d*.62;y=H-math.cos(a)*d
        for z in range(7):D.bloom(x+r.gauss(0,H*.028),y+r.gauss(0,H*.024),H*r.uniform(.019,.027),(.90,.36+.14*r.random(),.52+.1*r.random()),5,(.95,.75,.7),r.random()*3)
    return D.out()
def bleed(a):
    """spread the colour of the leaves into the empty parts, so that edges get no dark rim"""
    P=[a]
    while P[-1].shape[0]>4 and P[-1].shape[1]>4:q=P[-1];P.append((q[::2,::2]+q[1::2,::2]+q[::2,1::2]+q[1::2,1::2])/4)
    B=P[-1];B=np.dstack([B[...,:3]/np.maximum(B[...,3:],1e-3),np.ones(B.shape[:2])])
    for q in P[-2::-1]:
        u=np.repeat(np.repeat(B,2,0),2,1);A=q[...,3:];c=q[...,:3]+u[...,:3]*(1-A);B=np.dstack([c/np.maximum(c*0+1,1e-6),np.ones(q.shape[:2])])
    return np.dstack([np.clip(B[...,:3],0,1),a[...,3]])
def half(a):return (a[::2,::2]+a[1::2,::2]+a[::2,1::2]+a[1::2,1::2])/4
def build():
    green=lambda c:np.stack([(c@[.3,.6,.1])**1.1*q for q in(.66,.90,.33)],-1);dusk=lambda c:c*[.66,.78,.80]
    ash,asp,oak,pine=src('ash',lambda c:c*[1.08,1.0,.9]),src('aspen',green),src('oak',lambda c:c*[.82,.86,.8]),src('pine')
    T=np.zeros((2*C*S,4*C*S,4),np.float32);put=lambda i,j,a:T.__setitem__((slice(j*C*S//2,j*C*S//2+a.shape[0]),slice(i*C*S,i*C*S+a.shape[1])),a)
    put(0,0,fan(ash,10,3,1.0,(.66,.88)));put(1,0,fan(asp,9,5,1.05,(.62,.84)));put(2,0,fan(oak,6,7,1.0,(.7,.92)));put(3,0,fan(pine,5,9,.95,(.75,.98),.5))
    put(0,2,grass(11));put(0,3,grass(12,1));put(1,2,flowers(13));put(1,3,grass(14,.45));put(2,2,pile([(src('pine',dusk),.5+x,.0+y,a,s,b) for x,y,a,s,b in[(-.05,.0,-.42,.62,.5),(.05,.0,.42,.62,.5),(0,.05,0,.95,.55),(-.04,.12,-.32,.62,.72),(.04,.12,.32,.62,.72),(0,.0,.1,.8,.9),(-.02,.3,-.16,.62,.95),(.02,.35,.16,.6,1.0)]],1));put(3,2,oleander(17))
    a=half(T);a=bleed(a);a[...,3]=np.clip(a[...,3]*1.15-.05,0,1);a[C+1:C+22,1:22]=1  # a solid spot that trunks point to when they cast a shadow
    return a
def levels(a):
    """smaller copies that keep as much leaf as the first"""
    P=[np.dstack([a[...,:3],a[...,3]])];q=np.dstack([lin(a[...,:3]),a[...,3]]);n=C//2;cov=[[(a[j*n:(j+1)*n,i*n:(i+1)*n,3]>.42).mean() for i in range(8)] for j in range(4)]
    while min(q.shape[:2])>1:
        q=half(q);n//=2;m=q.copy()
        if n>=4:
            for j in range(4):
                for i in range(8):
                    c=q[j*n:(j+1)*n,i*n:(i+1)*n,3];v=np.sort(c.ravel());t=v[min(len(v)-1,int(len(v)*(1-cov[j][i])))] if cov[j][i]>0 else 1;m[j*n:(j+1)*n,i*n:(i+1)*n,3]=np.clip(c*min(4,.42/max(t,.05)),0,1)
        P.append(np.dstack([srgb(m[...,:3]),m[...,3]]))
    return P
if __name__=='__main__':
    a=build()
    if len(sys.argv)>1:
        b=np.zeros_like(a[...,:3])+[.45,.55,.7];b=b*(1-a[...,3:])+a[...,:3]*a[...,3:];Image.fromarray((b*255).astype(np.uint8)).save(sys.argv[1]);print([round(float((a[j*256:(j+1)*256,i*512:(i+1)*512,3]>.42).mean()),2) for j in range(4) for i in range(4)]);sys.exit()
    from astc_encoder import ASTCConfig,ASTCContext,ASTCImage,ASTCProfile,ASTCSwizzle,ASTCType
    f=np.ascontiguousarray(a[::-1]);ctx=ASTCContext(ASTCConfig(ASTCProfile.LDR_SRGB,6,6,1,90));sw=ASTCSwizzle.from_str('RGBA');B=[];I=[]
    for m in levels(f):
        d=(np.clip(m,0,1)*255+.5).astype(np.uint8);h,w=d.shape[:2];x=ctx.compress(ASTCImage(ASTCType.U8,w,h,1,d.tobytes()),sw);I.append([w,h,sum(map(len,B)),len(x)]);B.append(x)
    h=json.dumps(dict(levels=I)).encode();h+=b' '*(-len(h)%4);O=os.environ['OUT'];open(O+'/plant.bin','wb').write(struct.pack('<I',len(h))+h+b''.join(B));Image.fromarray((np.clip(half(half(np.dstack([a[...,:3],a[...,3]]))),0,1)[::-1]*255).astype(np.uint8)).save(O+'/plant.webp',quality=86,method=6,exact=True);print('plant.bin',(4+len(h)+sum(map(len,B)))//1024,'KB','webp',os.path.getsize(O+'/plant.webp')//1024)
