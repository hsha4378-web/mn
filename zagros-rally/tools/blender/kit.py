"""The pieces the town is furnished with, modelled in Blender and written as one GLB (pip install bpy numpy).
   python kit.py <out.glb> [names…]
   x right, y up, z towards the street, metres. Every piece has two levels: name.0 with bevelled edges for close by, name.1 for further away.
   Vertices: POSITION, NORMAL, _U metres along the face, _C tint and layer of the texture arrays, _X kind/dirt/seed/colour of the instance, _O baked occlusion."""
import bpy,bmesh,sys,math,json,struct,re,os
import numpy as np
from mathutils import Vector,Matrix
from mathutils.bvhtree import BVHTree
sin,cos,pi,tau=math.sin,math.cos,math.pi,math.tau
SRC=open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../app/src/main/assets/www/js/mats.js')).read()
ML={k:int(v) for k,v in re.findall(r'(\w+):(\d+)',re.search(r'ML=\{(.*?)\}',SRC).group(1))}
AV=json.loads(re.sub(r'(?<![\d])\.','0.',re.search(r'const AV=(\[\[.*?\]\])',SRC,re.S).group(1)))
def M(l,c=None,k=0,d=0.,s=.4,i=0.):
    a=AV[ML[l]] if c else (1,1,1);e=lambda v:round(255*math.sqrt(min(max(v,0),2)/2));q=c or(1,1,1)
    return tuple(e(q[j]/a[j]) for j in range(3))+(ML[l],k,round(min(max(d,0),1)*255),int(s*255.9)&255,round(i*255))
I=lambda l='metal',k=0,d=0.:M(l,(1,1,1) if 0 else None,k,d,.3,1)
GREY=M('metal',(.34,.35,.36));DARK=M('metal',(.05,.052,.055));WHITE=M('paint',(.68,.67,.63));GALV=M('metal',(.52,.53,.54),0,.15);STEEL=M('metal',(.55,.56,.57),5)
WOOD=M('planks',(.34,.21,.11));BLACK=M('paint',(.022,.022,.024));CEM=M('plaster',(.36,.34,.3),0,.4);GOLD=M('metal',(.70,.50,.16),5);RUST=M('rust');RUB=M('cloth',(.03,.03,.032));BRASS=M('metal',(.62,.46,.16),5)
LV=0;P=[]
def add(bm,m,bev=0,seg=1,uv=None,ang=50):
    if bev and LV==0:
        E=[e for e in bm.edges if len(e.link_faces)==2 and e.calc_face_angle(0)>.6]
        bmesh.ops.bevel(bm,geom=E,offset=bev,segments=seg,profile=.6,affect='EDGES',clamp_overlap=True)
    bm.normal_update();P.append(dict(f=[[tuple(v.co) for v in f.verts] for f in bm.faces],m=m,uv=uv,ang=ang));bm.free()
def bmf(v,f):
    bm=bmesh.new();V=[bm.verts.new(p) for p in v]
    for q in f:bm.faces.new([V[i] for i in q])
    return bm
def closed(v,f,m,bev=0,seg=1,uv=None,ang=50):
    bm=bmf(v,f);bmesh.ops.recalc_face_normals(bm,faces=bm.faces);add(bm,m,bev,seg,uv,ang)
def box(x,y,z,w,h,d,m,bev=.004,rx=0,ry=0,rz=0,seg=1):
    """middle and size"""
    R=Matrix.Rotation(ry,3,'Y')@Matrix.Rotation(rx,3,'X')@Matrix.Rotation(rz,3,'Z');v=[]
    for a in(-1,1):
        for b in(-1,1):
            for c in(-1,1):q=R@Vector((a*w/2,b*h/2,c*d/2));v.append((x+q.x,y+q.y,z+q.z))
    closed(v,[(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)],m,min(bev,w*.3,h*.3,d*.3),seg)
def basis(d):
    d=Vector(d).normalized();u=(Vector((0,1,0)) if abs(d.y)<.9 else Vector((1,0,0))).cross(d).normalized();return d,u,d.cross(u)
def tube(pts,r,m,n=8,cap=True,rr=None):
    """round bar along points; rr = radius at every point"""
    if LV:n=max(3,min(n,8)//2+(1 if n>6 else 0))
    pts=[Vector(p) for p in pts]
    if LV and len(pts)>7:pts=pts[::2]+([pts[-1]] if len(pts)%2==0 else []);rr=None
    v=[];f=[];U=None;K=len(pts)
    for i,p in enumerate(pts):
        d=(pts[min(i+1,K-1)]-pts[max(i-1,0)]).normalized()
        if U is None:_,U,W=basis(d)
        else:U=(U-d*U.dot(d)).normalized();W=d.cross(U)
        q=rr[i] if rr else r
        for k in range(n):a=k/n*tau;v.append(tuple(p+U*cos(a)*q+W*sin(a)*q))
    for i in range(K-1):
        for k in range(n):f.append((i*n+k,i*n+(k+1)%n,(i+1)*n+(k+1)%n,(i+1)*n+k))
    if cap:f+=[tuple(range(n))[::-1],tuple(range((K-1)*n,K*n))]
    closed(v,f,m,ang=70 if n>5 else 100)
def bar(a,b,r,m,n=6):tube([a,b],r,m,n)
def lathe(p,m,x=0,y=0,z=0,n=24,ax='y',ang=40,R=None,dirc=1):
    """profile [radius,height]; closed when it starts and ends at 0"""
    if LV:n=max(6,n//2)
    v=[];f=[];K=len(p)
    for r,h in p:
        for k in range(n):
            a=k/n*tau;q=(sin(a)*r,h,cos(a)*r) if ax=='y' else (sin(a)*r,cos(a)*r,h) if ax=='z' else (h,sin(a)*r,cos(a)*r)
            q=Vector(q)
            if R is not None:q=R@q
            v.append((x+q.x,y+q.y,z+q.z))
    for i in range(K-1):
        for k in range(n):f.append((i*n+k,i*n+(k+1)%n,(i+1)*n+(k+1)%n,(i+1)*n+k))
    bm=bmf(v,f);bmesh.ops.remove_doubles(bm,verts=bm.verts,dist=1e-5)
    B=[e for e in bm.edges if e.is_boundary]
    if B:bmesh.ops.holes_fill(bm,edges=B,sides=0)
    bmesh.ops.dissolve_degenerate(bm,edges=bm.edges,dist=1e-6);bmesh.ops.recalc_face_normals(bm,faces=bm.faces);add(bm,m,ang=ang)
def cyl(x,y,z,r,h,m,n=16,ax='y',c=.004):lathe([(0,0),(r-c,0),(r,c),(r,h-c),(r-c,h),(0,h)] if LV==0 else [(0,0),(r,0),(r,h),(0,h)],m,x,y,z,n,ax)
def ring(x,y,z,R,r,m,n=20,k=5,ax='z',a0=0,a1=tau):
    full=a1-a0>6.2
    if LV:n=max(6,n//2)
    q=[]
    for i in range(n+1):
        a=a0+(a1-a0)*i/n;q.append((x+cos(a)*R,y+sin(a)*R,z) if ax=='z' else(x+cos(a)*R,y,z+sin(a)*R) if ax=='y' else(x,y+cos(a)*R,z+sin(a)*R))
    tube(q,r,m,k,cap=not full)
def sheet(g,m,two=True,ang=60,uv=None):
    """grid of points, drawn on both sides"""
    h=len(g);w=len(g[0]);v=[p for r in g for p in r];f=[(j*w+i,j*w+i+1,(j+1)*w+i+1,(j+1)*w+i) for j in range(h-1) for i in range(w-1)]
    add(bmf(v,f),m,ang=ang,uv=uv)
    if two:add(bmf(v,[q[::-1] for q in f]),m,ang=ang,uv=uv)
def raised(x0,y0,x1,y1,z,m,s=1,h=.018,b=.05):
    """a pressed panel: a frame groove and a raised field; s = looks to +z or −z"""
    L=[(0,0),(.012,-.008 if LV==0 else 0),(.024,0),(b,h)] if LV==0 else [(0,0),(b,h)];v=[];f=[]
    for i,e in L:v+=[(x0+i,y0+i,z+s*e),(x1-i,y0+i,z+s*e),(x1-i,y1-i,z+s*e),(x0+i,y1-i,z+s*e)]
    for j in range(len(L)-1):
        for k in range(4):f.append((j*4+k,j*4+(k+1)%4,(j+1)*4+(k+1)%4,(j+1)*4+k))
    j=(len(L)-1)*4;f.append((j,j+1,j+2,j+3));add(bmf(v,f if s>0 else [q[::-1] for q in f]),m,ang=20)
def frame(x0,y0,x1,y1,z,b,d,m,bev=.005):
    w=x1-x0;h=y1-y0;box(x0+b/2,(y0+y1)/2,z,b,h,d,m,bev);box(x1-b/2,(y0+y1)/2,z,b,h,d,m,bev);box((x0+x1)/2,y0+b/2,z,w-2*b,b,d,m,bev);box((x0+x1)/2,y1-b/2,z,w-2*b,b,d,m,bev)
def scroll(cx,cy,z,r,m,a0=0,turns=1.25,s=1,t=.008,R0=.18):
    n=18 if LV==0 else 7;q=[]
    for i in range(n+1):
        k=i/n;a=a0+s*k*turns*tau;R=r*(1-(1-R0)*k);q.append((cx+cos(a)*R,cy+sin(a)*R,z))
    tube(q,t,m,5 if LV==0 else 3,cap=LV==0)
def bolt(x,y,z,r,m,s=1):lathe([(r,0),(r*.9,r*.45),(r*.5,r*.7),(0,r*.75)] if s>0 else [(r,0),(r*.9,-r*.45),(r*.5,-r*.7),(0,-r*.75)],m,x,y,z,6,'z',ang=80)
D=lambda:LV==0
rnd=lambda i,j=0:(sin(i*127.1+j*311.7)*43758.5453)%1
K={}
def kit(cast=0,wall=0):
    def f(fn):K[fn.__name__]=(fn,wall);return fn
    return f
# ── openings ──
def grille(x0,x1,y0,y1,z,n,m,r=.0075,hs=(0,.33,.67,1)):
    for i in range(n):
        x=x0+(x1-x0)*i/(n-1);tube([(x,y0,z),(x,y1,z)],r,m,6)
    for h in hs:box((x0+x1)/2,y0+.03+(y1-y0-.06)*h,z,x1-x0+.05,.028,.009,m,.002)
    if D():
        for x in(x0-.015,x1+.015):
            for h in hs:y=y0+.03+(y1-y0-.06)*h;box(x,y,z-.045,.03,.028,.09,m,.002);bolt(x,y,z+.004,.007,GALV)
def sashes(t):
    frame(-.75,-.7,.75,.7,.012,.05,.075,t);frame(-.70,-.65,.70,.65,.02,.018,.03,t,.003)
    box(0,.36,.018,1.4,.05,.05,t);box(0,.345,.05,1.4,.008,.012,RUB,.001)
    for x,z in((-.345,.008),(.345,.034)):
        frame(x-.365,-.655,x+.365,.34,z,.047,.026,t,.004)
        if D():frame(x-.32,-.61,x+.32,.295,z,.006,.028,RUB,0)
    if D():
        box(.03,-.1,.052,.022,.13,.012,DARK,.003);box(-.05,-.1,.03,.02,.12,.012,DARK,.003)
        for x in(-.5,.5):box(x,-.668,.055,.05,.008,.006,BLACK,.001)
@kit(wall=1)
def win():
    sashes(I());g=GREY;grille(-.715,.715,-.69,.69,.112,12,g)
@kit(wall=1)
def win2():
    sashes(I());g=WHITE;grille(-.72,.72,-.69,.69,.112,9,g,.008,(0,.5,1))
    for i in range(4):
        for y in(-.345,.345):
            x=-.54+i*.36
            for s in(-1,1):scroll(x+s*.0,y+s*.1,.12,.085,g,pi/2*s-pi/2,1.2,s,.0065)
            if D():box(x,y,.12,.035,.035,.014,g,.004,rz=pi/4)
@kit(wall=1)
def vent():
    t=I();frame(-.35,-.4,.35,.4,.02,.045,.075,t);gl=M('paint',(.42,.50,.53),6,.1)
    for i in range(6):box(0,-.29+i*.116,.035,.60,.125,.007,gl,.002,rx=-.62)
    for x in(-.297,.297):
        box(x,0,.035,.014,.7,.03,GALV,.002)
        if D():
            for i in range(6):box(x*.985,-.29+i*.116,.035,.012,.08,.018,DARK,.002,rx=-.62)
    if D():box(.31,-.12,.075,.012,.10,.01,GREY,.002)
    for i in range(5):bar((-.24+i*.12,-.4,.1),(-.24+i*.12,.4,.1),.006,GREY,5)
    for y in(-.3,.3):box(0,y,.1,.68,.02,.007,GREY,.001)
def handle(x,z,s=1):
    q=[(x,.92,z),(x,.92,z+s*.05),(x,.94,z+s*.065),(x,1.24,z+s*.065),(x,1.26,z+s*.05),(x,1.26,z)];tube(q,.011,STEEL,8)
    if D():box(x,1.09,z+s*.002,.04,.42,.006,STEEL,.002);lathe([(0,0),(.012,0),(.012,.012),(0,.014)],BRASS,x,.86,z,12,'z')
@kit(wall=1)
def door():
    t=I();t2=I('metal',0,.2);frame(-.62,.0,.62,2.31,.02,.05,.09,t2);box(0,2.33,.05,1.36,.05,.14,WHITE);box(0,-.0,.12,1.3,.035,.3,M('marble',(.42,.40,.36),0,.3),.006)
    for s in(-1,1):
        x=s*.285;frame(x-.283,.03,x+.283,2.26,.035,.06,.045,t);box(x,.68,.035,.45,.055,.045,t);box(x,1.075,.035,.45,.07,.045,t)
        raised(x-.215,.10,x+.215,.645,.02,t,h=.022);raised(x-.215,.715,x+.215,1.03,.02,t,h=.022)
        box(x,1.65,.018,.44,1.08,.008,M('paint',(.55,.55,.5),1,0,.31+s*.2),0)
        g=BRASS
        for i in(-1,0,1):tube([(x+i*.105,1.11,.055),(x+i*.105,2.2,.055)],.007,g,6)
        for y in(1.38,1.92):
            for q in(-1,1):scroll(x+q*.055,y+.06,.057,.052,g,pi if q>0 else 0,1.15,-q,.006);scroll(x+q*.055,y-.06,.057,.052,g,pi if q>0 else 0,1.15,q,.006)
        if D():
            lathe([(0,-.03),(.022,-.02),(.03,0),(.022,.02),(0,.03)],g,x,1.65,.058,12)
            for y in(.3,1.2,2.0):cyl(s*.572,y,.062,.012,.09,STEEL,10)
    handle(.055,.058);box(-.004,1.14,.06,.022,2.2,.012,t,.003)
@kit(wall=1)
def door2():
    t=I('planks');d=M('planks',(.2,.11,.05),0,0,.3,.6);frame(-.62,0,.62,2.31,.02,.07,.10,d,.008);frame(-.685,0,.685,2.38,.055,.07,.03,d,.01);box(0,2.40,.07,1.46,.05,.09,d,.012)
    box(0,1.13,.02,1.10,2.2,.035,t,.003);box(0,-.0,.12,1.3,.035,.3,M('marble',(.42,.40,.36),0,.3),.006)
    for x0,x1,y0,y1 in((-.46,-.05,.16,.86),(.05,.46,.16,.86),(-.46,-.05,.98,1.52),(.05,.46,.98,1.52),(-.46,.46,1.64,2.12)):
        frame(x0,y0,x1,y1,.045,.035,.022,d,.008);raised(x0+.035,y0+.035,x1-.035,y1-.035,.039,t,h=.018,b=.06)
    lathe([(0,0),(.032,0),(.032,.006),(.012,.01),(.012,.035),(.03,.048),(.034,.062),(.026,.078),(0,.083)],GOLD,.49,1.05,.038,16,'z')
    if D():box(.49,.93,.04,.03,.09,.005,GOLD,.002);lathe([(0,0),(.012,0),(.012,.01),(0,.012)],GOLD,0,1.58,.038,12,'z')
    for y in(.3,1.15,2.0):cyl(-.55,y,.045,.011,.1,GOLD,8)
def leaf_(s,kind):
    x=s*.82;t=I('metal',0,.15);w=.78
    for S in(1,-1):
        z=S*.032;frame(x-w,.03,x+w,2.085,z,.062,.04,t,.006)
        if kind!=3:
            box(x,.68,z,2*w-.12,.05,.036,t);box(x,1.50,z,2*w-.12,.05,.036,t)
        if kind==1:
            for u in(-.36,.36):raised(x+u-.33,.12,x+u+.33,.63,S*.018,t,S,.022,.07)
            g=BRASS;q=[(x-.42,1.09,z+S*.02),(x,1.42,z+S*.02),(x+.42,1.09,z+S*.02),(x,.76,z+S*.02),(x-.42,1.09,z+S*.02)]
            for a,b in zip(q,q[1:]):bar(a,b,.012,g,6)
            for q_ in(-1,1):
                for p in(-1,1):scroll(x+q_*.11,1.09+p*.10,z+S*.02,.095,g,(0 if q_<0 else pi),1.2,p*q_*-1,.009)
            lathe([(.075,0),(.07,S*.01),(.045,S*.014),(.04,S*.03),(.022,S*.045),(0,S*.05)],g,x,1.09,z+S*.012,16,'z')
            for u in(-.56,.56):lathe([(.04,0),(.036,S*.012),(.018,S*.028),(0,S*.03)],g,x+u,1.09,z-S*.012,12,'z')
            for i in range(9):
                X=x-.64+i*.16;bar((X,1.53,z),(X,2.03,z),.0085,g if i%2 else t,6)
                if D() and i%2:lathe([(0,-.045),(.018,-.02),(.022,0),(.018,.02),(0,.045)],g,X,1.78,z,8)
            box(x,1.78,z,2*w-.12,.022,.012,g,.003)
        if kind==2:
            for i in range(4):raised(x-.70+i*.35+.02,.12,x-.70+i*.35+.33,.64,S*.018,t,S,.018,.06);raised(x-.70+i*.35+.02,.72,x-.70+i*.35+.33,1.46,S*.018,t,S,.018,.06)
            for i in range(5):
                X=x-.56+i*.28
                for q in(-1,1):scroll(X+q*.062,1.73,z+S*.012,.06,t,pi if q>0 else 0,1.2,-q,.008)
            box(x,1.61,z,2*w-.12,.02,.014,t,.003);box(x,1.85,z,2*w-.12,.02,.014,t,.003)
            for i in range(5):raised(x-.70+i*.285,1.88,x-.70+i*.285+.26,2.01,S*.018,t,S,.012,.03)
        if kind==3:
            """folded sheet: the ribs are part of the metal"""
            g=[];n=11
            for y in(.092,2.022):
                r=[]
                for i in range(n):
                    X=x-.718+i*1.436/n;q=1.436/n
                    for u,e in((0,0),(.30,0),(.40,1),(.72,1),(.82,0)):r.append((X+u*q,y,S*(.02+e*.02)))
                r.append((x+.718,y,S*.02));g.append(r if S>0 else r[::-1])
            sheet(g,t,False,30);bar((x-.7,.12,S*.056),(x+.7,1.99,S*.056),.017,t,6);bar((x-.7,1.05,S*.054),(x+.7,1.05,S*.054),.017,t,6)
    if kind==2:
        for i in range(9):
            X=x-.68+i*.17;h=2.40+.07*cos((i-4)*.6);bar((X,2.08,0),(X,h,0),.011,t,6);lathe([(.011,0),(.018,.006),(.011,.018),(.026,.045),(.018,.085),(0,.145)],GOLD,X,h,0,8);lathe([(.01,-.015),(.02,0),(.01,.015)],GOLD,X,h-.08,0,8)
        box(x,2.25,0,2*w,.022,.014,t,.003);box(x,2.17,0,2*w,.022,.014,t,.003)
    for y in(.32,1.78):
        cyl(s*1.625,y,0,.022,.14,DARK,10)
        if D():box(s*1.56,y+.07,.055,.13,.05,.008,DARK,.002)
def gfit():
    for S in(1,-1):
        z=S*.056;tube([(.10,.93,z),(.10,.95,z+S*.05),(.10,1.2,z+S*.05),(.10,1.22,z)],.013,STEEL,8);ring(-.13,1.04,z+S*.02,.05,.009,BRASS,16,6);box(-.13,1.10,z,.07,.07,.012,BRASS,.004)
        if D():box(.10,.78,z,.09,.13,.018,DARK,.004);lathe([(0,0),(.013,0),(.013,S*.012),(0,S*.014)],BRASS,.10,.79,z+S*.009,10,'z')
    bar((-.03,.02,.06),(-.03,.42,.06),.011,GREY,6);box(0,1.05,0,.045,2.04,.075,I('metal',0,.15),.006)
def gg(kind,L):
    for s in L:leaf_(s,kind)
    if len(L)>1:gfit()
@kit()
def gate():gg(1,(-1,1))
@kit()
def gate2():gg(2,(-1,1))
@kit()
def gate3():
    gg(3,(-1,1))
    for S in(1,-1):frame(.32,.09,1.14,1.90,S*.062,.04,.03,DARK)
@kit()
def leaf():gg(1,(1,))
@kit()
def leaf2():gg(2,(1,))
@kit()
def leaf3():gg(3,(1,))
@kit(wall=1)
def shut():
    """a closed roller shutter 3 × 2.6 m; z = 0 is where it runs"""
    t=I('metal',0,.35);n=28;h=2.44/n;g=[]
    for i in range(n):
        y=.10+i*h
        for v,e in(((0,0),(.10,.009),(.45,.014),(.82,.009),(.92,0)) if D() else ((0,0),(.45,.012))):g.append([(-1.47,y+v*h,e),(-.5,y+v*h,e),(.5,y+v*h,e),(1.47,y+v*h,e)])
    g.append([(-1.47,2.54,0),(-.5,2.54,0),(.5,2.54,0),(1.47,2.54,0)]);sheet(g,t,False,55)
    for x in(-1.475,1.475):
        box(x,1.29,.02,.012,2.58,.10,GALV,.002);box(x-(.022 if x>0 else -.022),1.29,.065,.055,2.58,.008,GALV,.002)
    box(0,.06,.012,2.93,.10,.045,GALV,.006);box(0,.012,.012,2.93,.022,.03,RUB,.003)
    for x in(-.55,.55):
        tube([(x-.07,.12,.034),(x-.07,.12,.075),(x+.07,.12,.075),(x+.07,.12,.034)],.007,STEEL,6)
    for x in(-1.30,1.30):
        box(x,.09,.045,.10,.05,.02,GREY,.003);box(x,.045,.062,.05,.045,.022,BRASS,.005);ring(x,.07,.062,.017,.0045,STEEL,10,5,a0=0,a1=pi)
    if D():lathe([(0,0),(.022,0),(.022,.008),(0,.01)],BRASS,0,.95,.026,14,'z');box(0,1.0,.026,.16,.05,.006,GREY,.002)
@kit(wall=1)
def ac():
    c=I('paint');box(0,0,.24,.84,.56,.30,c,.016,seg=2);z=.392
    lathe([(.262,0),(.262,.012),(.238,.014),(.232,-.03)] ,c,-.12,0,z-.002,28,'z');lathe([(0,0),(.232,0)][::1]+[(.232,.004),(0,.004)],BLACK,-.12,0,z-.004,24,'z')
    for i in range(3):
        a=i*tau/3;g=[]
        for r in(.04,.12,.205):g.append([(-.12+cos(a+q*1.0)*r,sin(a+q*1.0)*r,z+.004+q*.012) for q in(0,.45,.9)])
        sheet(g,M('paint',(.10,.105,.11)),True)
    for i in range(7 if D() else 4):ring(-.12,0,z+.022,.045+i*(.031 if D() else .062),.0028 if D() else .005,GREY,28 if D() else 20,4)
    for i in range(6):a=i*pi/6;bar((-.12+cos(a)*.245,sin(a)*.245,z+.018),(-.12-cos(a)*.245,-sin(a)*.245,z+.018),.003,GREY,4)
    lathe([(.04,0),(.04,.008),(0,.012)],c,-.12,0,z+.018,14,'z')
    if D():
        for i in range(14):box(.28,-.2+i*.030,z-.001,.20,.012,.008,c,.002,rx=.5)
        for i in range(9):box(-.421,-.19+i*.045,.24,.006,.02,.22,BLACK,.0)
        box(.30,.235,z,.10,.03,.003,M('paint',(.10,.22,.5)),.001)
    box(.432,-.10,.23,.03,.26,.15,c,.006)
    for y in(-.05,-.14):tube([(.43,y,.24),(.475,y,.24),(.50,y-.03,.2),(.50,y-.10,.06),(.50,-1.7,.035)],.017,M('cloth',(.60,.60,.57),0,.2),8)
    tube([(.05,-.28,.2),(.05,-.36,.18),(.08,-.42,.05),(.10,-1.3,.03)],.009,M('paint',(.55,.56,.55)),6)
    for x in(-.3,.3):
        box(x,-.30,.21,.04,.036,.42,GREY,.004);box(x,-.42,.012,.04,.28,.024,GREY,.004);bar((x,-.54,.02),(x,-.31,.36),.013,GREY,5)
        for q in(.12,.36):cyl(x,-.285,q,.02,.012,RUB,8)
# ── roofs and yards ──
@kit()
def cooler():
    c=I('metal',0,.2)
    for x in(-.44,.44):
        for z in(-.36,.36):box(x,.31,z,.04,.62,.04,GREY,.004);box(x,.012,z,.09,.02,.09,GREY,.004)
    for z in(-.36,.36):box(0,.22,z,.86,.03,.02,GREY,.003)
    box(0,.68,0,1.02,.17,.88,c,.012);box(0,1.57,0,1.02,.10,.88,c,.012);box(0,1.645,0,1.08,.045,.94,c,.014)
    for x in(-.49,.49):
        for z in(-.42,.42):box(x,1.12,z,.05,.82,.05,c,.006)
    for s in(-1,1):
        box(s*.455,1.12,0,.01,.80,.80,M('cloth',(.20,.16,.10),0,.4),0)
        for i in range(13 if D() else 7):q=.80/(13 if D() else 7);box(s*.492,.74+(i+.5)*q,0,.052,.007 if D() else .02,.80,c,.001,rz=s*-.75)
    box(0,1.12,.405,.92,.80,.01,BLACK,0)
    for i in range(15 if D() else 8):q=.90/(15 if D() else 8);box(-.45+(i+.5)*q,1.12,.428,.007 if D() else .016,.80,.032,c,.001)
    for y in(.95,1.29):box(0,y,.443,.92,.012,.012,c,.002)
    box(-.05,1.12,-.47,.60,.56,.10,c,.01);box(-.05,1.12,-.62,.50,.46,.28,M('metal',(.42,.43,.44),0,.2),.02)
    tube([(.5,.72,.3),(.60,.72,.3),(.64,.66,.32),(.65,.02,.34)],.011,M('paint',(.05,.12,.3)),6)
    if D():box(.30,1.57,.447,.16,.05,.008,DARK,.002);[cyl(.26+i*.08,1.57,.45,.014,.02,WHITE,10,'z') for i in(0,1)]
@kit()
def tankC():
    fr=M('metal',(.17,.115,.085),0,.6)
    for x in(-.54,.54):
        for z in(-.54,.54):box(x,.34,z,.05,.68,.05,fr,.004);box(x,.008,z,.13,.016,.13,fr,.003)
    for s in(-.54,.54):
        box(0,.665,s,1.24,.05,.05,fr,.004);box(s,.665,0,.05,.05,1.24,fr,.004);bar((-.54,.12,s),(.54,.60,s),.014,fr,5);bar((s,.12,-.54),(s,.60,.54),.014,fr,5)
    t=I('metal',0,.45);N=5 if D() else 3
    for k in range(4):
        R=Matrix.Rotation(k*pi/2,3,'Y');g=[];H=1.12
        rows=[(0,0),(.03,.0)]
        for i in range(N):
            a=.05+i*(.2 if D() else .36);rows+=[(a,0),(a+.035,.018),(a+.10,.018),(a+.135,0)]
        rows+=[(1.09,0),(1.12,0)]
        for y,e in rows:
            r=[]
            for x,f in((-.60,0),(-.54,0),(-.50,1),(0,1.25),(.50,1),(.54,0),(.60,0)):q=R@Vector((x,.70+y,.60+e*f));r.append(tuple(q))
            g.append(r)
        sheet(g,t,False,32)
    box(0,1.822,0,1.24,.016,1.24,t,.004);box(0,.70,0,1.2,.02,1.2,t,0)
    if D():
        for k in range(4):
            R=Matrix.Rotation(k*pi/2,3,'Y');a=R@Vector((.602,1.26,.602));box(a.x,a.y,a.z,.022,1.12,.022,t,.004)
    lathe([(.27,0),(.27,.05),(.25,.05),(.25,.055),(.285,.055),(.285,.085),(.2,.11),(0,.12)],t,.22,1.83,.22,24);tube([(.16,1.945,.22),(.16,1.975,.22),(.28,1.975,.22),(.28,1.945,.22)],.007,GREY,6)
    tube([(.62,.84,.3),(.72,.84,.3),(.74,.82,.3),(.74,.05,.3),(.76,.03,.3),(1.15,.03,.3)],.016,GALV,8);tube([(-.3,1.70,-.61),(-.3,1.70,-.68),(-.3,1.66,-.70),(-.3,.0,-.71)],.013,GREY,8)
    if D():cyl(.655,.84,.3,.026,.03,GALV,6,'x');lathe([(0,0),(.02,0),(.02,.03),(0,.03)],BRASS,.74,.56,.3,8);box(.74,.60,.33,.012,.012,.08,M('paint',(.55,.04,.03)),.003)
@kit()
def tankR():
    fr=M('metal',(.17,.115,.085),0,.6)
    for i in range(4):a=i*pi/2+pi/4;box(cos(a)*.5,.27,sin(a)*.5,.045,.54,.045,fr,.004);box(cos(a)*.5,.008,sin(a)*.5,.12,.016,.12,fr,.003)
    for i in range(4):a=i*pi/2+pi/4;b=a+pi/2;bar((cos(a)*.5,.28,sin(a)*.5),(cos(b)*.5,.28,sin(b)*.5),.013,fr,5)
    lathe([(0,.54),(.64,.54),(.64,.585),(0,.585)],fr,n=24);t=I('paint',0,.2);p=[(0,.59),(.57,.59),(.60,.61),(.612,.65)]
    for i in range(4):
        y=.72+i*.235;p+=[(.612,y),(.606,y+.012),(.590,y+.022),(.590,y+.05),(.606,y+.06),(.612,y+.072)]
    p+=[(.612,1.60),(.600,1.66),(.565,1.71),(.48,1.775),(.36,1.83),(.28,1.855),(.27,1.86),(.27,1.90)];lathe(p+[(0,1.90)],t,n=36,ang=50)
    lathe([(.30,1.90),(.305,1.91),(.305,1.955),(.29,1.97),(.10,1.985),(0,1.985)],t,n=30)
    if D():
        for i in range(20):a=i/20*tau;box(cos(a)*.305,1.932,sin(a)*.305,.012,.045,.02,t,.003,ry=-a)
        for i in range(8):a=i/8*tau;tube([(cos(a)*.585,1.695,sin(a)*.585),(cos(a)*.47,1.795,sin(a)*.47),(cos(a)*.33,1.855,sin(a)*.33)],.012,t,6)
    cyl(.60,.70,0,.035,.05,DARK,10,'x');tube([(.62,.70,0),(.73,.70,0),(.75,.68,0),(.75,.03,0),(1.1,.03,.1)],.016,GALV,8)
    if D():lathe([(0,0),(.02,0),(.02,.03),(0,.03)],BRASS,.75,.45,0,8);box(.75,.49,.03,.012,.012,.08,M('paint',(.55,.04,.03)),.003)
@kit()
def dish():
    t=I('metal',0,.2);e=.62;C,S=cos(e),sin(e)
    def Q(r,a,o=0):x=cos(a)*r*.52;y=sin(a)*r*.58;z=r*r*.13-o;return(x,1.12+y*C+z*S,.05+z*C-y*S)
    n=32 if D() else 14;rs=(.001,.25,.5,.75,.97,1) if D() else(.001,.5,1)
    g=[[Q(r,-i/n*tau) for i in range(n+1)] for r in rs];sheet(g,t,False,70);sheet([r[::-1] for r in [[Q(r,-i/n*tau,.004) for i in range(n+1)] for r in rs]],M('metal',(.36,.36,.37),0,.3),False,70)
    tube([Q(1,i/n*tau) for i in range(n+1)],.009,t,6,cap=False)
    tube([(0,0,-.05),(0,.98,-.05),(0,1.05,-.045)],.026,GREY,12)
    for a in(0,2.1,4.2):bar((sin(a)*.36,.01,cos(a)*.36),(0,.42,-.05),.013,GREY,6);box(sin(a)*.36,.008,cos(a)*.36,.09,.016,.09,GREY,.003)
    box(0,1.05,-.045,.11,.20,.09,GREY,.006,rx=-e)
    if D():
        for i in range(6):a=i*pi/3;tube([Q(.12,a,.02),Q(.55,a,.016),Q(.93,a,.01)],.008,GREY,5)
        for x in(-.062,.062):bolt(x,1.06,-.04,.012,GALV)
    f=(0,1.12+.60*S,.05+.60*C);tube([Q(1,-pi/2),(f[0],f[1]-.10*S-.04,f[2]-.05),f],.011,GREY,6);bar(Q(.95,-.35),f,.005,GREY,4);bar(Q(.95,pi+.35),f,.005,GREY,4)
    d=Vector((0,-S,-C));R=Vector((0,1,0)).rotation_difference(d).to_matrix();lathe([(0,-.07),(.022,-.07),(.022,-.01),(.034,0),(.034,.035),(.03,.04),(0,.04)],WHITE,*f,16,R=R);tube([(f[0],f[1]+.05,f[2]+.04),(.05,f[1]-.25,f[2]-.1),(.03,.95,-.02),(.03,.1,-.02),(.3,.02,-.4)],.005,BLACK,5)
@kit()
def panel():
    a=.52;C,S=cos(a),sin(a);q=lambda x,y,e=0:(x,.35+y*S+e*C,.75-y*C+e*S);R=dict(rx=-(pi/2-a)+0)
    B=lambda x,y,e,w,h,d,m,b=.003:box(*q(x,y,e),w,h,d,m,b,rx=-(pi/2-a))
    B(0,.85,0,1.04,1.70,.012,M('metal',(.010,.016,.05),5),0)
    for x in(-.53,.53):B(x,.85,-.008,.03,1.74,.04,GALV)
    for y in(0,1.70):B(0,y,-.008,1.06,.03,.04,GALV)
    if D():
        for i in range(1,6):B(-.52+i*.1733,.85,.0065,.005,1.68,.002,M('metal',(.30,.32,.36)),0)
        for i in range(1,10):B(0,i*.17,.0065,1.02,.005,.002,M('metal',(.30,.32,.36)),0)
        B(0,1.45,-.03,.16,.12,.04,BLACK)
    else:
        for i in range(1,6):B(0,i*.283,.0065,1.02,.008,.002,GALV,0)
    for x in(-.4,.4):bar((x,0,-.6),q(x,1.5,-.03),.018,GREY,6);bar((x,0,.72),q(x,.06,-.03),.018,GREY,6);bar((x,.02,-.6),(x,.02,.72),.016,GREY,6)
    bar((-.45,.05,-.6),(.45,.05,-.6),.014,GREY,5)
@kit()
def mast():
    tube([(0,0,0),(0,3.3,0)],.021,GREY,10);box(0,.012,0,.16,.02,.16,GREY,.003);tube([(-.56,3.2,0),(.62,3.2,0)],.011,GALV,6)
    for i in range(9):bar((-.52+i*.135,3.2,-.44+i*.025),(-.52+i*.135,3.2,.44-i*.025),.0055,GALV,5)
    tube([(-.2,2.7,0),(.38,2.7,0)],.009,GALV,6)
    for i in range(5):bar((-.17+i*.12,2.7,-.2),(-.17+i*.12,2.7,.2),.005,GALV,5)
    if D():box(.05,3.17,.0,.06,.05,.07,BLACK,.006);box(0,3.2,0,.05,.05,.05,GALV,.004);box(0,2.7,0,.05,.05,.05,GALV,.004)
    tube([(.05,3.15,.02),(.03,2.6,.03),(.027,.2,.02),(.3,.02,.2)],.005,BLACK,5)
    for a in(0,2.1,4.2):bar((0,2.4,0),(sin(a)*.95,.05,cos(a)*.95),.0035,DARK,3)
@kit(wall=1)
def lampW():
    box(0,.0,.012,.09,.16,.024,DARK,.006);tube([(0,.03,.02),(0,.07,.06),(0,.075,.10),(0,.05,.14),(0,.02,.14)],.011,DARK,8)
    lathe([(0,.045),(.03,.04),(.085,-.005),(.09,-.015),(.08,-.012),(.0,.01)],DARK,0,0,.14,18);lathe([(.0,-.13),(.03,-.122),(.052,-.09),(.056,-.05),(.045,-.012),(.0,-.01)],M('paint',(1,.88,.66),2),0,0,.14,14)
    if D():
        for i in range(6):a=i*pi/3;tube([(cos(a)*.066,-.01,.14+sin(a)*.066),(cos(a)*.068,-.08,.14+sin(a)*.068),(cos(a)*.03,-.14,.14+sin(a)*.03)],.003,DARK,4)
        ring(0,-.06,.14,.068,.003,DARK,16,4,'y')
# ── street ──
@kit()
def bench():
    c=M('metal',(.035,.038,.04),0,.1)
    for s in(-.66,.66):
        tube([(s,.02,.26),(s,.12,.215),(s,.30,.205),(s,.41,.215),(s,.435,.15),(s,.42,-.12),(s,.50,-.19),(s,.90,-.30)],.021,c,8);tube([(s,.02,-.28),(s,.2,-.21),(s,.42,-.12)],.021,c,8)
        tube([(s,.43,.19),(s,.60,.22),(s,.655,.18),(s,.65,-.10),(s,.60,-.21)],.017,c,8);scroll(s,.0,0,0,c) if 0 else None
        for z in(.26,-.28):box(s,.012,z,.09,.02,.09,c,.004)
        if D():ring(s,.27,.03,.10,.010,c,20,6,'x')
    bar((-.66,.20,-.01),(.66,.20,-.01),.014,c,6)
    for i in range(5):box(0,.462+.004*abs(i-2),.18-i*.082,1.62,.034,.068,WOOD,.007,seg=2)
    for i in range(4):box(0,.575+i*.095,-.185-i*.027,1.62,.078,.03,WOOD,.007,rx=-.27,seg=2)
    if D():
        for s in(-.66,.66):
            for i in range(5):lathe([(.008,0),(.006,.004),(0,.005)],STEEL,s,.479+.004*abs(i-2),.18-i*.082,8)
@kit()
def bin():
    t=M('paint',(.03,.20,.09),0,.3);lathe([(0,.04),(.20,.04),(.205,.05),(.235,.70),(.25,.715),(.25,.74),(.235,.75),(.225,.74),(.2,.1),(0,.1)],t,n=28);lathe([(.255,.75),(.26,.765),(.24,.80),(.16,.87),(.05,.90),(0,.902)],t,n=28)
    for y in(.22,.46):lathe([(.219+(y-.22)*.045,y),(.228+(y-.22)*.045,y+.006),(.23+(y-.22)*.045,y+.024),(.221+(y-.22)*.045,y+.03)],t,n=28)
    box(0,.62,.235,.22,.10,.025,BLACK,.008,rx=-.05);lathe([(0,0),(.16,0),(.17,.04),(0,.04)],DARK,n=20)
    if D():box(0,.36,.226,.14,.14,.004,WHITE,.001,rx=-.045)
@kit()
def bollard():
    w=M('paint',(.65,.63,.58),0,.3);r=M('paint',(.55,.05,.04),0,.2);lathe([(0,0),(.14,0),(.14,.03),(.10,.045),(.09,.06),(.09,.80),(.10,.81),(.10,.83),(.09,.84),(.075,.885),(.04,.91),(0,.915)],w,n=24)
    for y in(.30,.62):lathe([(.0915,y),(.0925,y+.004),(.0925,y+.116),(.0915,y+.12)],r,n=24)
@kit()
def jersey():
    t=M('plaster',(.44,.43,.40),0,.5,.3);p=[(.30,0),(.30,.08),(.18,.28),(.105,.80),(.085,.82),(-.085,.82),(-.105,.80),(-.18,.28),(-.30,.08),(-.30,0)];v=[(s*.99,y,z) for s in(-1,1) for z,y in p];n=len(p)
    closed(v,[tuple(range(n)),tuple(range(2*n-1,n-1,-1))]+[(i,(i+1)%n,n+(i+1)%n,n+i) for i in range(n)],t,.012)
    for x in(-.5,.5):
        tube([(x-.06,.81,0),(x-.06,.87,0),(x+.06,.87,0),(x+.06,.81,0)],.008,RUST,6)
        if D():box(x,.02,.0,.26,.075,.61,BLACK,.0)
    y=M('paint',(.66,.42,.03),0,.55,.6)
    for s in(-1,1):
        for i in range(5):
            x=-.8+i*.4;q=[(x-.10,.60),(x+.10,.60),(x+.20,.74),(x,.74)];f=lambda Y:.105+(.80-Y)/.52*.075+.0025;v=[(a*s,b,s*f(b)) for a,b in q];add(bmf(v,[(0,1,2,3)]),y)
@kit()
def cone():
    o=M('paint',(.72,.16,.02),0,.25);w=M('paint',(.72,.72,.70),0,.2);box(0,.018,0,.38,.036,.38,BLACK,.01,seg=2);lathe([(.155,.036),(.14,.05),(.135,.06),(.095,.30),(.055,.55),(.035,.69),(.03,.70),(.022,.695),(0,.69)],o,n=28)
    for a,b in((.26,.40),(.49,.57)):
        r=lambda y:.135+(.055-.135)*(y-.06)/.49;lathe([(r(a)+.0015,a),(r(b)+.0015,b),(r(b)-.001,b+.001)],w,n=28)
@kit()
def mh():
    c=M('metal',(.10,.098,.095),0,.5);lathe([(.38,-.02),(.38,.012),(.345,.014),(.343,.004),(.332,.004),(.33,.014),(0,.014)],c,n=36)
    if D():
        for i in range(-4,5):
            for j in range(-4,5):
                if i*i+j*j<17:box(i*.066,.017,j*.066,.040,.007,.014,c,.0015,ry=(pi/4 if(i+j)%2 else -pi/4))
        for x in(-.27,.27):box(x,.0148,0,.05,.002,.022,BLACK,0)
@kit()
def skip():
    t=I('metal',0,.45);b=((-.52,.16,-.38),(.52,.16,-.38),(.52,.16,.38),(-.52,.16,.38));u=((-.66,1.12,-.48),(.66,1.12,-.48),(.66,1.12,.52),(-.66,1.12,.52));closed(list(b)+list(u),[(0,1,2,3),(4,7,6,5),(0,4,5,1),(1,5,6,2),(2,6,7,3),(3,7,4,0)],t,.015)
    for i in range(4):tube([u[i],u[(i+1)%4]],.026,t,8)
    g=[]
    for k in range(11):a=k/10*2.75;g.append([(x,1.135+sin(a)*.36,.02+cos(a)*.51) for x in(-.675,-.2,.2,.675)])
    sheet(g[::-1],t,True,60)
    for s in(-1,1):
        v=[(s*.665,1.12,.02)]+[(s*.665,1.13+sin(k/10*2.75)*.355,.02+cos(k/10*2.75)*.505) for k in range(11)];f=[(0,i,i+1) for i in range(1,11)];bm=bmf(v,f);add(bm,t);add(bmf(v,[q[::-1] for q in f]),t)
        lathe([(.03,0),(.03,s*.07),(.024,s*.08),(0,s*.08)],GREY,s*.62,.96,.02,12,'x');lathe([(0,0),(.05,0),(.05,s*.02),(0,s*.02)],GREY,s*.66,1.13,.02,14,'x')
        for z in(-.3,.3):
            lathe([(0,-.03),(.07,-.03),(.085,-.022),(.085,.022),(.07,.03),(0,.03)],RUB,s*.44,.086,z,18,'x');lathe([(0,-.033),(.035,-.033),(.035,.033),(0,.033)],GREY,s*.44,.086,z,10,'x')
            for q in(-.042,.042):box(s*.44+q,.13,z,.008,.10,.05,GREY,.002)
            box(s*.44,.17,z,.12,.014,.12,GREY,.002)
    for x in(-.36,-.12,.12,.36):
        q=lambda y,o:(x*(1+(y-.16)*.28),y,.38+(y-.16)*.146+o);tube([q(.2,.008),q(1.08,.008)],.02,t,6)
    tube([(-.3,1.33,.44),(-.3,1.36,.50),(.3,1.36,.50),(.3,1.33,.44)],.013,BLACK,6)
    if D():box(0,.66,.475,.34,.20,.004,WHITE,.001,rx=-.145)
@kit()
def trafo():
    c=M('plaster',(.42,.41,.38),0,.4)
    for x in(-1.1,1.1):lathe([(0,0),(.16,0),(.145,.4),(.10,7.6),(.085,7.64),(0,7.65)],c,x,0,0,16)
    for z in(-.35,.35):box(0,3.17,z,2.6,.14,.07,GREY,.006);box(0,3.10,z-.05*(1 if z>0 else -1),2.6,.012,.1,GREY,.003)
    for x in(-1.1,1.1):box(x,3.17,0,.05,.1,.9,GREY,.004)
    t=M('metal',(.33,.37,.35),0,.35);box(0,3.78,0,1.15,1.05,.62,t,.02);box(0,4.32,0,1.24,.05,.72,t,.01)
    for s in(-1,1):
        for i in range(11):box(-.50+i*.1,3.78,s*.42,.014 if D() else .03,.84,.20,t,.003)
        bar((-.52,4.12,s*.50),(.52,4.12,s*.50),.022,t,8);bar((-.52,3.44,s*.50),(.52,3.44,s*.50),.022,t,8)
    lathe([(0,0),(.14,0),(.15,.01),(.15,.69),(.14,.70),(0,.70)],t,-.35,4.58,-.18,20,'x');bar((-.1,4.32,-.18),(-.1,4.45,-.18),.02,t,8)
    por=M('paint',(.25,.09,.04))
    def ins(x,y,z,k=4,r=.06):
        p=[(0,0),(r*.5,0)]
        for i in range(k):p+=[(r*.5,i*.05+.01),(r,i*.05+.022),(r*.95,i*.05+.03),(r*.5,i*.05+.045)]
        lathe(p+[(r*.4,k*.05+.03),(0,k*.05+.03)],por,x,y,z,16)
    for x in(-.35,0,.35):
        ins(x,4.34,.15,6);lathe([(0,0),(.012,0),(.012,.07),(0,.07)],BRASS,x,4.66,.15,8);tube([(x,4.72,.15),(x*1.2,5.3,.22),(x*2.1,6.2,.06),(x*2.4,6.66,.02)],.009,BLACK,6);ins(x*.8,4.34,-.0,2,.045)
    for y in(6.6,7.2):box(0,y,.0,2.55,.10,.09,GREY,.005)
    for x in(-.85,0,.85):ins(x,6.66,0,3);ins(x,7.26,0,3);box(x,6.35,.09,.05,.34,.05,por,.008,rx=.25)
    box(1.1,1.5,.24,.46,.62,.22,M('metal',(.45,.46,.45),0,.35),.012);box(1.1,1.5,.352,.40,.56,.01,M('metal',(.48,.49,.48),0,.3),.004);tube([(1.1,1.8,.2),(1.1,3.0,.16),(.8,3.3,.2)],.03,GREY,8);box(1.24,1.5,.362,.02,.09,.02,DARK,.003)
    if D():
        v=[(1.03,1.58,.359),(1.17,1.58,.359),(1.10,1.70,.359)];add(bmf(v,[(0,1,2)]),M('paint',(.70,.52,.03)));box(.25,3.9,.315,.22,.14,.006,STEEL,.001)
@kit()
def blocks():
    t=M('plaster',(.33,.32,.30),0,.25,.3)
    for y in range(4):
        for i in range(4):
            for j in range(2):
                if y==3 and i>1:continue
                x=-.63+i*.42+rnd(y*9+i,j)*.02;z=-.12+j*.23+rnd(i,y)*.02;Y=y*.205
                if LV:box(x,Y+.1,z,.4,.2,.2,t,0);continue
                box(x,Y+.0125,z,.4,.025,.2,t,.004)
                for q in(-.0875,.0875):box(x,Y+.10,z+q,.4,.2,.025,t,.004)
                for q in(-.187,0,.187):box(x+q,Y+.1,z,.026,.2,.17,t,.002)
@kit()
def tyre():
    def T_(x,y,z,R=None):
        p=[(.19,.045),(.185,.03),(.20,.012),(.25,.0),(.295,.006),(.318,.028),(.325,.05),(.325,.082),(.319,.084),(.319,.090),(.325,.092),(.325,.112),(.319,.114),(.319,.12),(.325,.122),(.325,.15),(.318,.172),(.295,.194),(.25,.20),(.20,.188),(.185,.17),(.19,.155),(.27,.14),(.30,.10),(.27,.06),(.19,.045)] if D() else [(.19,.04),(.2,.01),(.29,.0),(.325,.04),(.325,.16),(.29,.2),(.2,.19),(.19,.16),(.27,.1),(.19,.04)]
        n=30;q=[]
        lathe(p,RUB,x,y,z,n,R=R,ang=55)
    for x,z,n in((0,0,4),(.72,.1,2)):
        for i in range(n):T_(x+rnd(i)*.04,i*.2,z)
    T_(-.62,.325,.30,Matrix.Rotation(-.2,3,'Z')@Matrix.Rotation(pi/2,3,'Z'))
@kit()
def gas():
    t=I('paint',0,.35);lathe([(0,.03),(.10,.03),(.135,.045),(.152,.08),(.155,.12),(.155,.265),(.158,.27),(.158,.28),(.155,.285),(.155,.42),(.148,.465),(.12,.505),(.07,.53),(.035,.54),(0,.54)],t,n=28,ang=60);lathe([(.115,0),(.125,0),(.125,.05),(.115,.05)],t,n=24)
    for i in range(3):
        a=i*tau/3;box(cos(a)*.098,.58,sin(a)*.098,.008,.13,.035,t,.002,ry=-a)
    ring(0,.645,0,.10,.009,t,24,6,'y');lathe([(0,0),(.022,0),(.022,.03),(.014,.034),(.014,.07),(0,.07)],BRASS,0,.535,0,12);lathe([(0,0),(.03,0),(.032,.006),(.03,.014),(0,.014)],M('paint',(.5,.03,.03)),0,.605,0,12);cyl(.012,.562,0,.011,.035,BRASS,8,'x')
@kit()
def chair():
    t=I('paint',0,.1)
    for x in(-1,1):
        tube([(x*.255,0,.245),(x*.225,.41,.205),(x*.232,.60,.20),(x*.236,.655,.17)],.018,t,8);tube([(x*.255,0,-.27),(x*.215,.41,-.205),(x*.21,.62,-.235),(x*.195,.88,-.30)],.018,t,8);g=[]
        for i in range(6):k=i/5;z=.20-.43*k;y=.655+.012*sin(k*pi);g.append([(x*.212,y,z),(x*.236,y+.012,z),(x*.262,y,z)][::1 if x>0 else -1])
        sheet(g,t)
    g=[];n=7
    for j in range(n):
        z=.22-.44*j/(n-1);g.append([(x,.425-.022*cos(x/.23*pi/2)*sin(j/(n-1)*pi)-(.03 if j==0 else 0),z) for x in(-.225,-.12,0,.12,.225)])
    sheet(g,t,True,70)
    for i in range(6):
        x=-.165+i*.066;g=[[(x-.021,.44+k*.105,-.205-.024*k-.012*cos(x*5)),(x+.021,.44+k*.105,-.205-.024*k-.012*cos(x*5))] for k in range(5)];sheet(g,t)
    tube([(-.195,.88,-.30),(-.10,.905,-.325),(.10,.905,-.325),(.195,.88,-.30)],.02,t,8)
@kit()
def table():
    t=I('paint',0,.1);lathe([(0,.70),(.43,.70),(.45,.705),(.455,.72),(.445,.732),(.43,.728),(0,.726)],t,n=36);lathe([(.40,.665),(.41,.665),(.41,.70),(.40,.70)],t,n=30)
    for i in range(4):a=i*pi/2+pi/4;tube([(cos(a)*.40,0,sin(a)*.40),(cos(a)*.33,.40,sin(a)*.33),(cos(a)*.31,.70,sin(a)*.31)],.021,t,8)
    ring(0,.30,0,.345,.010,t,24,5,'y');s=STEEL;lathe([(0,0),(.06,0),(.075,.02),(.08,.05),(.07,.085),(.045,.10),(.042,.105),(.05,.11),(.03,.12),(.01,.125),(.012,.14),(0,.145)],s,.08,.728,.05,20);tube([(.15,.75,.05),(.19,.78,.05),(.205,.83,.05)],.008,s,6);tube([(.01,.81,.05),(-.03,.82,.05),(-.035,.77,.05),(.005,.745,.05)],.006,BLACK,6)
    for a,b in((-.16,.10),(-.05,-.17)):lathe([(0,0),(.05,0),(.055,.008),(.02,.006),(0,.006)],WHITE,a,.728,b,18);lathe([(.018,.008),(.022,.03),(.017,.045),(.024,.075),(.021,.075),(0,.06)],M('paint',(.45,.14,.03)),a,.728,b,14)
@kit()
def pot():
    c=M('plaster',(.46,.22,.12),0,.3);lathe([(0,0),(.135,0),(.14,.01),(.185,.27),(.19,.275),(.21,.28),(.215,.29),(.215,.34),(.205,.35),(.19,.345),(.18,.31),(0,.31)],c,n=26);lathe([(0,.312),(.182,.312)],M('soil'),n=16)
    N=46 if D() else 20
    for i in range(N):
        a=i*2.4;r=.04+.30*rnd(i,2);y=.36+.46*rnd(i,3);x=cos(a)*r;z=sin(a)*r;s=.065 if D() else .085;t=M('grass',(.07+.09*rnd(i,4),.21+.16*rnd(i,5),.04));cx,cz=x*.35,z*.35;U=Vector((-sin(a),0,cos(a)));O=Vector((x-cx,y-.31,z-cz));A=Vector((cx,.31,cz))
        if D():tube([tuple(A),tuple(A+O*.55+Vector((0,.03,0)))],.004,M('grass',(.10,.16,.05)),3)
        g=[]
        for k,w in((.42,.1),(.62,.9),(.82,1),(1.02,.55),(1.16,.02)):q=A+O*k+Vector((0,.05*sin(k*2.4)-.05*k*k,0));g.append([tuple(q-U*s*w),tuple(q-Vector((0,.012*w,0))),tuple(q+U*s*w)])
        sheet(g if D() else g[::2],t,True,80)
        if i%5==0:
            q=A+O*1.05+Vector((0,.05,0));f=M('paint',((.65,.06,.10),(.70,.45,.05),(.62,.30,.50),(.68,.66,.60))[i//5%4])
            for k in range(5 if D() else 3):
                b=k*tau/(5 if D() else 3);e=Vector((cos(b),.45,sin(b)))*.045;w=Vector((-sin(b),0,cos(b)))*.024;sheet([[tuple(q),tuple(q)],[tuple(q+e*.6-w),tuple(q+e*.6+w)],[tuple(q+e*1.1-w*.5),tuple(q+e*1.1+w*.5)]],f,True,80)
@kit()
def gen():
    y=M('metal',(.55,.42,.08),0,.4);box(0,.1,0,3.4,.2,1.6,CEM,.02);box(0,.27,0,3.1,.12,1.1,DARK,.01);box(0,1.12,0,3.0,1.58,1.26,y,.03,seg=2)
    for s in(1,-1):
        z=s*.632
        for x0,x1 in((-1.38,-.72),(-.66,0),(.06,.72),(.78,1.38)):
            frame(x0,.42,x1,1.80,z,.03,.012,y,.003)
            if x0<-.1:
                box((x0+x1)/2,1.05,z+s*.001,x1-x0-.16,.72,.004,BLACK,0)
                for i in range(14 if D() else 7):h=.72/(14 if D() else 7);box((x0+x1)/2,.69+(i+.5)*h,z+s*.014,x1-x0-.14,h*.85,.005,y,.001,rx=s*.6)
            box(x1-.09,1.15,z+s*.02,.03,.12,.02,DARK,.004)
            if D():[cyl(x0+.012,q,z+s*.012,.012,.08,DARK,8) for q in(.55,1.6)]
    tube([(1.1,1.9,.3),(1.1,2.62,.3),(1.13,2.74,.3),(1.22,2.82,.3),(1.34,2.84,.3)],.065,RUST,14);lathe([(0,0),(.13,0),(.13,.6),(0,.6)],RUST,1.1,1.95,.3,16)
    if D():box(.4,1.35,.645,.46,.30,.01,BLACK,.004);[lathe([(0,0),(.05,0),(.05,.01),(0,.012)],WHITE,.27+i*.13,1.39,.65,16,'z') for i in range(3)];lathe([(0,0),(.03,0),(.035,.015),(0,.022)],M('paint',(.6,.03,.02)),.4,1.27,.65,12,'z')
    for x in(-1.85,1.85):
        for z in(-.92,.92):box(x,1.45,z,.06,2.9,.06,GREY,.005)
    for z in(-.92,.92):box(0,2.87,z,3.9,.08,.05,GREY,.005)
    n=48 if D() else 1;g=[]
    for z in(-1.12,1.12):g.append([(-2.05+4.1*i/n,2.94+(.018 if i%2 else 0)+z*.03,z) for i in range(n+1)])
    sheet(g[::-1],M('metal' if D() else 'corr',(.42,.43,.44),0,.45),True,80)
# ── poles ──
POL=dict(s=M('metal',(.33,.345,.35),0,.35),tar=M('paint',(.022,.022,.024),0,.1),por=M('paint',(.19,.075,.035)))
@kit()
def pole():
    """stepped steel pole; kind 13 = the lamp that a few poles have lost, 14 = switch box that only some have"""
    s=POL['s'];lathe([(0,1.0),(.120,1.0),(.112,3.28),(.108,3.33),(.090,3.40),(.088,5.88),(.084,5.93),(.066,6.0),(.064,8.5),(.05,8.555),(.02,8.58),(0,8.585)],s,n=20,ang=40)
    lathe([(0,.1),(.124,.1),(.1235,1.03),(.121,1.05)],POL['tar'],n=20);closed([(-.27,-.1,-.27),(.27,-.1,-.27),(.27,-.1,.27),(-.27,-.1,.27),(-.22,.21,-.22),(.22,.21,-.22),(.22,.21,.22),(-.22,.21,.22)],[(0,1,2,3),(4,7,6,5),(0,4,5,1),(1,5,6,2),(2,6,7,3),(3,7,4,0)],CEM,.02)
    if D():
        for y in(3.37,5.96):lathe([(.112 if y<4 else .088,y-.045),(.118 if y<4 else .094,y-.03),(.112 if y<4 else .086,y-.012)],s,n=20)
    box(0,8.14,.085,1.5,.07,.012,s,.003);box(0,8.17,.058,1.5,.012,.06,s,.003)
    for q in(-1,1):box(q*.26,7.88,.088,.035,.68,.010,s,.002,rz=q*-.80)
    for y in(8.14,7.62):
        ring(0,y,0,.069,.007,GALV,16,5,'y',.2,pi*2+.2)
    for x in(-.66,-.24,.24,.66):
        lathe([(0,0),(.011,0),(.011,.09),(0,.09)],GALV,x,8.13,.066,8);lathe([(0,.0),(.030,.0),(.034,.008),(.05,.028),(.052,.04),(.034,.052),(.030,.066),(.046,.08),(.044,.095),(.028,.112),(.018,.118),(0,.12)],POL['por'],x,8.20,.066,16)
    # arm and lamp
    tube([(0,7.02,0),(-.10,7.14,0),(-.32,7.34,0),(-.62,7.50,0),(-.98,7.60,0),(-1.36,7.645,0)],.024,s,10)
    for y in(7.02,7.16):box(0,y,0,.15,.05,.15,s,.006)
    h=M('metal',(.42,.43,.44),0,.15);lampbody(-1.62,7.66,h,13,.62,.24,-1)
    b=M('metal',(.42,.44,.42),14,.35);box(0,2.36,-.23,.36,.54,.20,b,.01);box(0,2.36,-.334,.31,.48,.012,b,.004);box(0,2.65,-.24,.42,.025,.27,b,.005);box(.11,2.36,-.348,.02,.08,.016,M('metal',(.05,.05,.055),14),.003)
    tube([(.05,2.6,-.17),(.05,2.9,-.13),(.045,3.4,-.115),(.04,5.9,-.10),(.03,7.4,-.08),(.1,8.0,-.02)],.018,BLACK,6)
    if D():
        for y in(3.2,4.2,5.2,6.4):ring(0,y,-.03,.105,.004,GALV,14,4,'y')
        box(0,1.75,.119,.12,.17,.004,M('paint',(.62,.60,.10)),.001)
def lampbody(cx,cy,h,kind,L=.62,W=.24,dr=1):
    g=[];n=9
    for i in range(n):
        k=i/(n-1);x=cx+dr*(k-.5)*L;w=W*(.34+.66*min(1,k*2.4))*(1 if k<.9 else .86)/2;t=.05+.045*sin(min(1,k*1.4)*pi*.5)-.03*k;g.append((x,w,t))
    v=[]
    for x,w,t in g:v+=[(x,cy-.02,-w),(x,cy+t*.55,-w*.93),(x,cy+t,-w*.5),(x,cy+t*1.05,0),(x,cy+t,w*.5),(x,cy+t*.55,w*.93),(x,cy-.02,w)]
    f=[]
    for i in range(n-1):
        for j in range(7):f.append((i*7+j,i*7+(j+1)%7,(i+1)*7+(j+1)%7,(i+1)*7+j))
    f+=[tuple(range(7)),tuple(range((n-1)*7,n*7))[::-1]];closed(v,f,h,ang=50);q=cx+dr*.05*L;box(q,cy-.026,0,L*.62,.014,W*.74,M('paint',(.86,.84,.78),kind),.004)
    if D():frame3(q,cy-.024,L*.66,W*.82,h)
def frame3(x,y,w,d,m):
    for s in(-1,1):box(x,y-.004,s*(d/2-.006),w,.016,.012,m,.003);box(x+s*(w/2-.006),y-.004,0,.012,.016,d,m,.003)
@kit()
def lamp():
    """street light of the main road, arm towards +x"""
    s=M('metal',(.20,.22,.235),0,.25);lathe([(0,.40),(.13,.40),(.125,1.35),(.118,1.40),(.10,1.46),(.062,7.2),(.055,7.26),(0,7.27)],s,n=20);box(0,.18,0,.46,.40,.46,CEM,.025);box(0,.392,0,.34,.022,.34,s,.005)
    for a in range(4):
        q=a*pi/2+pi/4;cyl(cos(q)*.19,.40,sin(q)*.19,.014,.05,GALV,6)
        if D():box(cos(a*pi/2)*.135,.47,sin(a*pi/2)*.135,.07,.14,.010,s,.003,ry=-a*pi/2)
    tube([(0,7.1,0),(.02,7.32,0),(.10,7.52,0),(.28,7.68,0),(.55,7.77,0),(.95,7.81,0),(1.42,7.82,0)],.036,s,12);lampbody(1.80,7.83,M('metal',(.30,.32,.335),0,.15),15,.80,.30,1);box(0,.86,.122,.12,.36,.012,s,.004)
# ── facades ──
@kit(wall=1)
def meter():
    """electricity meter in its box, with the pipe that brings the cable from above"""
    b=M('metal',(.46,.47,.46),0,.4);box(0,0,.075,.34,.46,.15,b,.008);box(0,0,.153,.30,.42,.008,b,.003);box(0,.245,.08,.38,.02,.19,b,.004);box(-.02,.07,.158,.17,.15,.006,M('paint',(.08,.10,.11),6),.002);box(.12,-.05,.163,.018,.07,.014,DARK,.003)
    tube([(.06,.25,.05),(.06,.5,.03),(.06,1.55,.03),(.06,1.63,.05),(.06,1.65,.12)],.016,GREY,8);tube([(-.06,-.23,.05),(-.06,-.5,.03),(-.06,-1.2,.03)],.014,GREY,8)
    if D():
        for y in(.65,1.3):box(.06,y,.018,.075,.022,.035,GALV,.003)
        box(-.06,-.8,.018,.07,.022,.035,GALV,.003);box(-.02,.10,.163,.10,.03,.003,WHITE,0)
@kit(wall=1)
def dpipe():
    """rain pipe, 3 m, with hopper and shoe"""
    t=I('paint',0,.3);closed([(-.05,2.80,.01),(.05,2.80,.01),(.05,2.80,.11),(-.05,2.80,.11),(-.12,2.98,.0),(.12,2.98,.0),(.12,2.98,.18),(-.12,2.98,.18)],[(0,1,2,3),(4,7,6,5),(0,4,5,1),(1,5,6,2),(2,6,7,3),(3,7,4,0)],t,.008);tube([(0,2.82,.06),(0,.30,.06),(0,.20,.075),(0,.10,.17)],.042,t,14)
    for y in(.55,1.55,2.55):
        lathe([(.043,-.03),(.050,-.028),(.050,.028),(.043,.03)],t,0,y+.12,.06,14);ring(0,y,.06,.046,.007,GALV,14,5,'y');box(0,y,.012,.11,.03,.02,GALV,.003)
# ── writing ──
def smooth(p):
    """corners of a part with normals: faces weigh by their size, sharp edges stay"""
    out=[];key=lambda v:(round(v[0]*2e4),round(v[1]*2e4),round(v[2]*2e4));F=[];at={}
    for f in p['f']:
        a=np.array(f);n=np.zeros(3)
        for i in range(len(a)):n+=np.cross(a[i],a[(i+1)%len(a)])
        l=np.linalg.norm(n)
        if l<1e-12:continue
        F.append((a,n/l,l/2));k=len(F)-1
        for v in f:at.setdefault(key(v),[]).append(k)
    c=cos(math.radians(p['ang']))
    for a,n,A in F:
        N=[]
        for v in a:
            s=np.zeros(3)
            for k in set(at[key(v)]):
                if F[k][1]@n>c:s+=F[k][1]*F[k][2]
            l=np.linalg.norm(s);N.append(s/l if l>1e-12 else n)
        out.append((a,n,N))
    return out
def write(names,out):
    global LV,P
    js=dict(asset=dict(version='2.0',generator='Sirwan kit, Blender '+bpy.app.version_string),scene=0,scenes=[dict(nodes=[])],nodes=[],meshes=[],accessors=[],bufferViews=[],buffers=[{}],materials=[dict(name='town',extras='drawn with the texture arrays of mat/mat.bin: _C.a is the layer')]);B=bytearray()
    def acc(a,ct,ty,norm=False,tgt=34962,mm=False):
        while len(B)%4:B.append(0)
        js['bufferViews'].append(dict(buffer=0,byteOffset=len(B),byteLength=a.nbytes,target=tgt));B.extend(a.tobytes());d=dict(bufferView=len(js['bufferViews'])-1,componentType=ct,count=len(a) if a.ndim>1 else a.size,type=ty)
        if norm:d['normalized']=True
        if mm:d['min']=a.min(0).tolist();d['max']=a.max(0).tolist()
        js['accessors'].append(d);return len(js['accessors'])-1
    rng=np.random.default_rng(5);u=rng.random((40,2));RAY=[(math.sqrt(a)*cos(b*tau),math.sqrt(a)*sin(b*tau),math.sqrt(1-a)) for a,b in u]
    for nm in names:
        fn,wall=K[nm];info=[]
        for LV in(0,1):
            P=[];fn();parts=[(p,smooth(p)) for p in P];vs=[];fs=[]
            for p,q in parts:
                for a,n,N in q:o=len(vs);vs+=[tuple(v) for v in a];fs.append(tuple(range(o,o+len(a))))
            if wall:o=len(vs);vs+=[(-4,-4,-.004),(4,-4,-.004),(4,4,-.004),(-4,4,-.004)]
            else:o=len(vs);vs+=[(-6,-.004,6),(6,-.004,6),(6,-.004,-6),(-6,-.004,-6)]
            if nm!='mh':fs.append((o,o+1,o+2,o+3))
            T=BVHTree.FromPolygons(vs,fs);V={};D_=[];X=[];ao={}
            def occ(v,n,mid):
                k=(round(v[0]*500),round(v[1]*500),round(v[2]*500),round(n[0]*3),round(n[1]*3),round(n[2]*3))
                if k in ao:return ao[k]
                n_=Vector(n);p=Vector(v)+(Vector(mid)-Vector(v))*.04+n_*.003;_,a,b=basis(n_);s=0
                for x,y,z in RAY:
                    h=T.ray_cast(p,a*x+b*y+n_*z,.6)
                    if h[0] is not None:s+=1-h[3]/.6
                ao[k]=s/len(RAY);return ao[k]
            for p,q in parts:
                m=p['m']
                for a,n,N in q:
                    mid=a.mean(0);i=int(np.argmax(np.abs(n)));t=[]
                    for v,g in zip(a,N):
                        uv=(v[2]*(-1 if n[0]>0 else 1),v[1]) if i==0 else (v[0],-v[2]) if i==1 else (v[0]*(1 if n[2]>0 else -1),v[1])
                        if m[4]==1:uv=((v[0]-a[:,0].min())/max(1e-6,np.ptp(a[:,0])),(v[1]-a[:,1].min())/max(1e-6,np.ptp(a[:,1])))
                        g8=tuple(int(round(c*127)) for c in g);k=(round(v[0]*5e4),round(v[1]*5e4),round(v[2]*5e4),g8,m,i if m[4]!=1 else -1)
                        if k not in V:V[k]=len(D_);D_.append((*v,*uv,*g8,0,*m,int(min(1,occ(v,g,mid)*1.05)*255),0,0,0))
                        t.append(V[k])
                    for j in range(1,len(t)-1):X.append((t[0],t[j],t[j+1]))
            d=np.array(D_,dtype=np.float64);ix=np.array(X);bad=(ix[:,0]==ix[:,1])|(ix[:,1]==ix[:,2])|(ix[:,0]==ix[:,2]);ix=ix[~bad].ravel().astype('<u2');assert len(d)<65536
            pr=dict(attributes=dict(POSITION=acc(d[:,:3].astype('<f4'),5126,'VEC3',mm=True),NORMAL=acc(d[:,5:9].astype('i1'),5120,'VEC4',True),_U=acc(d[:,3:5].astype('<f4'),5126,'VEC2'),_C=acc(d[:,9:13].astype('u1'),5121,'VEC4',True),_X=acc(d[:,13:17].astype('u1'),5121,'VEC4',True),_O=acc(d[:,17:21].astype('u1'),5121,'VEC4',True)),indices=acc(ix,5123,'SCALAR',tgt=34963),material=0)
            js['meshes'].append(dict(name=f'{nm}.{LV}',primitives=[pr]));js['nodes'].append(dict(name=f'{nm}.{LV}',mesh=len(js['meshes'])-1));js['scenes'][0]['nodes'].append(len(js['nodes'])-1);info.append(len(ix)//3)
        print(nm,info,flush=True)
    # normals carry a padding byte: written as three bytes with a stride, as glTF asks
    for a in js['meshes']:
        i=a['primitives'][0]['attributes']['NORMAL'];q=js['accessors'][i];q['type']='VEC3';js['bufferViews'][q['bufferView']]['byteStride']=4
    while len(B)%4:B.append(0)
    js['buffers'][0]['byteLength']=len(B);j=json.dumps(js,separators=(',',':')).encode();j+=b' '*(-len(j)%4)
    open(out,'wb').write(struct.pack('<III',0x46546C67,2,28+len(j)+len(B))+struct.pack('<II',len(j),0x4E4F534A)+j+struct.pack('<II',len(B),0x004E4942)+B);print(len(B)//1024,'KB')
if __name__=='__main__':write(sys.argv[2:] or list(K),sys.argv[1])
