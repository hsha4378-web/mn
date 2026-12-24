"""The weapons, scopes and the hands that hold them, modelled with Blender (pip install bpy scikit-image pillow).
   python arms.py <out.bin> [names…]   writes the parts; tools/blender/join.py puts them together, view.py makes pictures.
   x left, y up, z forwards, metres; the origin is the top of the pistol grip."""
import bpy,sys,math,json,struct,os,random
import numpy as np
from mathutils import Vector,Matrix
from mathutils.bvhtree import BVHTree
ST,PO,WD,AL,GN,SK,NL,RD,GL,BR=range(10)
COL={ST:(.105,.112,.125),PO:(.055,.056,.06),WD:(.31,.125,.045),AL:(.46,.47,.49),GN:(.15,.17,.10),SK:(1,1,1),NL:(1,1,1),RD:(1,.09,.03),GL:(.05,.09,.16),BR:(.72,.5,.2)}
O=[];CUR=['body']
def mk(v,f,m,bev=0,seg=2,smooth=35):
    me=bpy.data.meshes.new('m');me.from_pydata([tuple(p) for p in v],[],[tuple(q) for q in f]);me.validate()
    o=bpy.data.objects.new('o',me);bpy.context.collection.objects.link(o)
    bpy.context.view_layer.objects.active=o;o.select_set(True);bpy.ops.object.mode_set(mode='EDIT');bpy.ops.mesh.select_all(action='SELECT');bpy.ops.mesh.remove_doubles(threshold=1e-6);bpy.ops.mesh.normals_make_consistent(inside=False);bpy.ops.object.mode_set(mode='OBJECT');o.select_set(False)
    for i in(0,1):me.materials.append(bpy.data.materials.get('M%d'%i) or bpy.data.materials.new('M%d'%i))
    if bev:
        b=o.modifiers.new('b','BEVEL');b.width=bev;b.segments=seg;b.limit_method='ANGLE';b.angle_limit=math.radians(28);b.material=1;b.use_clamp_overlap=True
    o['m']=m;o['g']=CUR[0];o['s']=smooth;O.append(o);return o
def prof(p,w,m,bev=.0015,x=0,seg=2,wf=None):
    """a side view (z,y) with the width w; wf(z,y) gives another width at a point"""
    n=len(p);v=[]
    for s in(1,-1):
        for z,y in p:v.append((x+s*(wf(z,y) if wf else w)/2,y,z))
    f=[list(range(n)),list(range(2*n-1,n-1,-1))]+[[i,(i+1)%n,n+(i+1)%n,n+i] for i in range(n)]
    return mk(v,f,m,bev,seg)
def ext(p,z0,z1,m,bev=.001,k=1,seg=2):
    """a cross section (x,y) from z0 to z1; k scales the far end"""
    n=len(p);cx=sum(a[0] for a in p)/n;cy=sum(a[1] for a in p)/n;v=[(x,y,z0) for x,y in p]+[(cx+(x-cx)*k,cy+(y-cy)*k,z1) for x,y in p]
    return mk(v,[list(range(n)),list(range(2*n-1,n-1,-1))]+[[i,(i+1)%n,n+(i+1)%n,n+i] for i in range(n)],m,bev,seg)
def box(x0,x1,y0,y1,z0,z1,m,bev=.001,seg=2):return ext([(x0,y0),(x1,y0),(x1,y1),(x0,y1)],z0,z1,m,bev,1,seg)
def lathe(p,m,x=0,y=.045,n=28,ax='z',bore=0):
    """rings (z,r) about an axis; bore = radius of the hole at the far end"""
    p=list(p)
    if bore:p+=[(p[-1][0],bore),(p[-1][0]-.025,bore*.95)]
    v=[];f=[]
    for z,r in p:
        for i in range(n):
            a=i/n*math.tau;c,s=math.cos(a)*r,math.sin(a)*r;v.append((x+c,y+s,z) if ax=='z' else(z,y+c,x+s) if ax=='x' else(x+c,z,y+s))
    for j in range(len(p)-1):
        for i in range(n):f.append([j*n+i,j*n+(i+1)%n,(j+1)*n+(i+1)%n,(j+1)*n+i])
    f.append(list(range(n)));f.append(list(range((len(p)-1)*n,len(p)*n)))
    return mk(v,f,m,0)
def cyl(z0,z1,r,m,x=0,y=.045,n=24,c=.0012,**k):return lathe([(z0,r-c),(z0+c,r),(z1-c,r),(z1,r-c)],m,x,y,n,**k)
def pin(z,y,r,w,m=ST):return lathe([(-w/2-.0008,r*.7),(-w/2,r),(w/2,r),(w/2+.0008,r*.7)],m,z,y,12,'x')
def rib(p,w,t,m,bev=.0007,x=0):
    """a bent strip along (z,y) points"""
    L=[];R=[];P=[Vector(q) for q in p]
    for i,q in enumerate(P):
        a=P[min(i+1,len(P)-1)]-P[max(i-1,0)];a.normalize();n=Vector((-a.y,a.x))*t/2;L.append(tuple(q+n));R.append(tuple(q-n))
    v=[];n=len(P)
    for s in(1,-1):v+=[(x+s*w/2,b,a) for a,b in L]+[(x+s*w/2,b,a) for a,b in R]
    f=[]
    for i in range(n-1):f+=[[i,i+1,n+i+1,n+i],[2*n+i,3*n+i,3*n+i+1,2*n+i+1],[i,2*n+i,2*n+i+1,i+1],[n+i,n+i+1,3*n+i+1,3*n+i]]
    f+=[[0,n,3*n,2*n],[n-1,3*n-1,4*n-1,2*n-1]]
    return mk(v,f,m,bev,1)
def tube(p,r,m,n=10):
    """a rod through 3-D points"""
    P=[Vector(q) for q in p];v=[];f=[]
    for i,q in enumerate(P):
        a=(P[min(i+1,len(P)-1)]-P[max(i-1,0)]).normalized();u=a.cross(Vector((0,1,.01)) if abs(a.y)<.9 else Vector((1,0,0))).normalized();w=a.cross(u)
        for j in range(n):t=j/n*math.tau;v.append(tuple(q+(u*math.cos(t)+w*math.sin(t))*r))
    for i in range(len(P)-1):
        for j in range(n):f.append([i*n+j,i*n+(j+1)%n,(i+1)*n+(j+1)%n,(i+1)*n+j])
    f+=[list(range(n)),list(range((len(P)-1)*n,len(P)*n))];return mk(v,f,m)
def arc(cx,cy,r,a0,a1,n=8,ry=None):return[(cx+r*math.cos(math.radians(a0+(a1-a0)*i/n)),cy+(ry or r)*math.sin(math.radians(a0+(a1-a0)*i/n))) for i in range(n+1)]
def rr(w,y0,y1,r,n=4):
    """a rounded rectangle as a cross section"""
    h=w/2;return arc(h-r,y1-r,r,0,90,n)+arc(-h+r,y1-r,r,90,180,n)+arc(-h+r,y0+r,r,180,270,n)+arc(h-r,y0+r,r,270,360,n)
def curve(a,b,c,n=10):
    a,b,c=map(Vector,(a,b,c));return[tuple(a*(1-t)**2+b*2*t*(1-t)+c*t*t) for t in[i/n for i in range(n+1)]]
def grip(m,w=.03,front=.02,dz=0):
    p=[(-.022,.012),(front,.012),(.017,-.004),(.007,-.018),(.004,-.05),(-.006,-.085),(-.012,-.1),(-.03,-.105),(-.056,-.1),(-.056,-.092),(-.045,-.055),(-.031,-.02),(-.033,-.004)]
    prof([(z+dz,y) for z,y in p],w,m,.0085,seg=4)
    if m!=WD:
        for s in(1,-1):
            for i in range(7):y=-.03-i*.0085;prof([(y*.33-.022+dz,y),(y*.33+.008+dz,y),(y*.33+.007+dz,y-.004),(y*.33-.023+dz,y-.004)],.0014,m,.0005,s*w/2,1)
def guard(z0=.012,z1=.068,y=.01,d=.03):
    rib([(z0,y),(z0+.003,y-d*.75),(z0+.012,y-d),(z1-.012,y-d),(z1-.002,y-d*.7),(z1,y)],.011,.0026,ST)
    rib(curve((.044,y),(.036,y-.014),(.046,y-.024),6),.007,.0045,ST)
def sights(y,a,b,ta,tb,p=0):
    """notch at z a on ta, post at z b on tb; the line of sight is at y"""
    box(-.009,.009,ta,y-.012,a-.009,a+.009,ST,.0015);prof([(a-.005,y-.016),(a-.005,y-.012),(a+.005,y-.012),(a+.005,y-.016)],.036,ST,.001)
    for s in(1,-1):prof([(a-.0045,y-.013),(a-.0045,y),(a-.002,y+.0025),(a+.0045,y+.0025),(a+.0045,y-.013)],.0095,ST,.0012,s*.0132)
    L=b-a>.25;f=.0085 if L else .0055;g=.021 if L else .014
    box(-.011,.011,tb,y-.018,b-.011,b+.011,ST,.002);prof([(b-.006,y-.024),(b-.006,y-.017),(b+.006,y-.017),(b+.006,y-.024)],g*2+.006 if not p else .016,ST,.0015)
    ext([(-f/2,y-.02),(f/2,y-.02),(f/2,y),(-f/2,y)],b-.002,b+.002,ST,.0006);ext([(-f/2,y-.007),(f/2,y-.007),(f/2,y),(-f/2,y)],b-.0042,b-.002,RD,.0004)
    for s in(1,-1) if not p else():prof([(b-.008,y-.02),(b-.004,y+.012),(b+.004,y+.012),(b+.008,y-.02)],.0035,ST,.001,s*(g+.0005))
def rail(z0,z1,y,w=.021,m=ST,x=0,side=0):
    n=int((z1-z0)/.01)
    if side:
        s=side;box(min(x,x+s*.005),max(x,x+s*.005),y-w/2,y+w/2,z0,z1,m,.0008)
        for i in range(n):box(min(x+s*.004,x+s*.0085),max(x+s*.004,x+s*.0085),y-w/2,y+w/2,z0+i*.01,z0+i*.01+.0055,m,0)
    else:
        box(-w/2+.003,w/2-.003,y-.009,y-.003,z0,z1,m,.0006)
        for i in range(n):ext([(-w/2+.003,y-.005),(-w/2,y-.0028),(-w/2+.0025,y),(w/2-.0025,y),(w/2,y-.0028),(w/2-.003,y-.005)],z0+i*.01,z0+i*.01+.0055,m,0)
def glass(z,r,y,m=GL):lathe([(z,.0002),(z-.0012,r*.6),(z-.0016,r)][::-1],m,0,y,24)
def scope(z,y,L,ro,rt,re,mt=PO,base=None):
    """a telescopic sight: L long, ro/rt/re = radius in front, of the tube, at the eye"""
    a=z-L/2;b=z+L/2;lathe([(a,re-.003),(a,re),(a+.028,re),(a+.05,rt),(b-.07,rt),(b-.045,ro),(b-.002,ro),(b,ro-.0015),(b,ro-.004),(b-.008,ro-.004)],mt,0,y,32);glass(b-.007,ro-.004,y);glass(a-.0005,re-.003,y)
    lathe([(y+rt-.002,.0095),(y+rt+.012,.0095),(y+rt+.013,.0085)],mt,0,z,20,'y');lathe([(0,.0095),(rt+.012,.0095),(rt+.013,.0085)][0:],mt,z,y,20,'x')
    for i in range(12):t=i/12*math.tau;box(math.cos(t)*.0092-.0007,math.cos(t)*.0092+.0007,y+rt+.003,y+rt+.0115,z+math.sin(t)*.0092-.0007,z+math.sin(t)*.0092+.0007,mt,0)
    for q in(-.034,.034):cyl(z+q-.006,z+q+.006,rt+.0035,ST,0,y,24);box(-.009,.009,base or y-rt-.013,y-rt+.001,z+q-.006,z+q+.006,ST,.0012)
def mag(p,w,m,ribs=()):
    CUR[0]='mag';prof(p,w,m,.0025,seg=3)
    for q in ribs:rib(q,w+.0022,.0032,m,.0008)
    CUR[0]='body'
def screws(L,w,r=.0032):
    for z,y in L:pin(z,y,r,w)
G={}
def gun(k,**i):
    def d(f):G[k]=(f,i);return f
    return d
"""lw = where the left wrist is (hand 'l' under a fore-end: x, bottom of it, z); hand p = both on a pistol"""
@gun('ak',ir=[.108,.168,.485,.33],mz=.57,l=[.012,.245],sc=[.068])
def ak():
    prof([(-.062,.01),(-.062,.054),(.15,.054),(.15,.03),(.138,.008)],.031,ST,.002);screws([(-.045,.022),(-.045,.042),(.012,.016),(.05,.016),(.125,.022),(.14,.044),(.125,.044)],.0325)
    S=[(.0155,.05)]+arc(0,.058,.0155,0,180,12,.0165)+[(-.0155,.05)];ext(S,-.06,.148,ST,.0008);S2=[(.0166,.05)]+arc(0,.058,.0166,0,180,12,.0178)+[(-.0166,.05)]
    for z in(-.035,-.012,.011,.034,.057,.105):ext(S2,z,z+.0085,ST,.0012)
    box(-.0168,-.0145,.056,.066,.045,.1,PO,.0005);tube([(-.012,.062,.108),(-.03,.062,.108),(-.036,.062,.111)],.0042,ST)
    prof([(-.03,.05),(.06,.034),(.075,.03),(.076,.02),(.055,.026),(-.032,.042)],.002,ST,.0006,-.0172);prof([(-.02,.024),(-.02,.04),(.1,.04),(.1,.034),(-.012,.034)],.0008,PO,.0002,.0158)
    grip(PO);guard()
    m0=curve((.058,.012),(.066,-.085),(.142,-.165));m1=curve((.112,.012),(.118,-.063),(.188,-.132));mag(m0+m1[::-1],.0255,ST,[curve((.076,-.004),(.083,-.082),(.152,-.153)),curve((.097,-.004),(.104,-.072),(.176,-.138))]);CUR[0]='mag';rib([(.139,-.168),(.191,-.134)],.028,.006,ST);CUR[0]='body'
    box(-.0145,.0145,.036,.082,.148,.19,ST,.003);prof([(.15,.08),(.15,.094),(.176,.094),(.188,.08)],.014,ST,.0015)
    for z0,z1 in((.186,.318),):
        ext([(-.0215,.03),(-.022,.05),(.022,.05),(.0215,.03),(.0165,.014),(.009,.0085),(-.009,.0085),(-.0165,.014)],z0,z1,WD,.0035,.93,3);ext([(-.019,.054)]+arc(0,.062,.0185,180,0,10,.022)+[(.019,.054)],z0+.004,z1-.012,WD,.002,.93)
    for s in(1,-1):
        for z in(.215,.245,.275):box(min(s*.0195,s*.0215),max(s*.0195,s*.0215),.036,.043,z,z+.02,PO,.0015)
    box(-.021,.021,.01,.055,.316,.327,ST,.002);cyl(.18,.38,.0085,ST,0,.075);cyl(.15,.55,.0078,ST);cyl(.5,.572,.0112,ST,bore=.0045);prof([(.562,.035),(.572,.043),(.58,.034)],.02,ST,.001)
    prof([(.36,.034),(.36,.084),(.392,.088),(.402,.056),(.402,.034)],.02,ST,.003);prof([(.465,.034),(.468,.06),(.474,.086),(.496,.086),(.505,.058),(.508,.034)],.019,ST,.003);cyl(.19,.5,.0025,AL,0,.026,10)
    prof([(-.058,.05),(-.058,.013),(-.09,.004),(-.14,-.012),(-.295,-.062),(-.3,.03),(-.1,.049)],.034,WD,.009,seg=4,wf=lambda z,y:.028 if z>-.07 else .037);prof([(-.294,-.065),(-.302,-.066),(-.308,.034),(-.299,.034)],.039,ST,.003);sights(.108,.168,.485,.088,.08)
@gun('m4',ir=[.108,-.02,.3,.27],mz=.53,l=[.018,.235],sc=[.03])
def m4():
    prof([(-.06,.02),(-.06,.058),(.13,.058),(.13,.026),(.108,.024),(.108,-.022),(.052,-.026),(.05,.01),(.012,.01),(-.03,.012)],.028,PO,.0022);ext(rr(.03,.034,.074,.008),-.052,.135,PO,.0008);rail(-.05,.135,.08,m=PO)
    box(-.0158,-.0142,.042,.056,.03,.09,ST,.001);box(-.0165,-.014,.036,.042,.028,.092,PO,.001);cyl(-.03,-.018,.0058,PO,-.017,.05);prof([(-.058,.066),(-.058,.074),(-.072,.074),(-.072,.066)],.034,PO,.0015);pin(-.02,.026,.0036,.0295);pin(.1,.03,.0036,.0295);prof([(.002,.026),(.022,.032),(.024,.028),(.004,.022)],.0025,ST,.0006,.0148)
    screws([(.03,.018)],.029);grip(PO,.029);guard()
    m0=curve((.056,-.01),(.058,-.08),(.078,-.145));m1=curve((.104,-.01),(.106,-.07),(.126,-.132));mag(m0+m1[::-1],.022,ST,[curve((.07,-.03),(.072,-.085),(.09,-.134)),curve((.09,-.03),(.092,-.08),(.11,-.13))]);CUR[0]='mag';rib([(.074,-.146),(.13,-.133)],.026,.007,PO);CUR[0]='body'
    ext([(math.cos(math.radians(22.5+45*i))*.0245,.046+math.sin(math.radians(22.5+45*i))*.0245) for i in range(8)],.135,.35,PO,.0016);rail(.14,.348,.08,m=PO);rail(.15,.34,.046,.018,PO,.022,1);rail(.15,.34,.046,.018,PO,-.022,-1)
    for s in(1,-1):
        for z in(.16,.2,.24,.28,.32):prof([(z-.012,.0285),(z-.008,.032),(z+.008,.032),(z+.012,.0285),(z+.008,.026),(z-.008,.026)],.003,ST,.0008,s*.0165)
    cyl(.34,.49,.0082,ST);cyl(.35,.375,.012,ST);lathe([(.485,.0105),(.49,.0112),(.53,.0112),(.532,.0104)],ST,bore=.0055)
    for i in range(5):a=math.radians(-20+55*i);box(math.cos(a)*.0105-.0012,math.cos(a)*.0105+.0012,.045+math.sin(a)*.0105-.0012,.045+math.sin(a)*.0105+.0012,.5,.524,PO,.0003)
    cyl(-.215,-.055,.0142,PO,0,.05);cyl(-.075,-.068,.017,ST,0,.05);prof([(-.15,.068),(-.15,.03),(-.17,.018),(-.235,-.05),(-.268,-.05),(-.272,.068),(-.262,.071)],.034,PO,.006,seg=3,wf=lambda z,y:.036 if y>.02 else .026);prof([(-.267,-.053),(-.278,-.05),(-.281,.066),(-.271,.07)],.037,PO,.003);prof([(-.18,.008),(-.188,.02),(-.25,.018),(-.25,-.03)],.0274,ST,.001);sights(.108,-.02,.3,.078,.078)
@gun('smg',ir=[.1,-.02,.2,.27],mz=.31,l=[.006,.175],sc=[.045])
def smg():
    ext(rr(.034,.018,.076,.012),-.09,.12,ST,.0008);ext(rr(.031,.06,.08,.009),-.088,.2,ST,.001);prof([(-.075,.022),(-.03,.008),(.062,.008),(.075,.022)],.03,PO,.002)
    for s in(1,-1):
        for y in(.034,.05):box(min(s*.0165,s*.0178),max(s*.0165,s*.0178),y,y+.004,-.08,.11,ST,.0008)
    box(-.018,-.016,.052,.066,.015,.06,PO,.0006);prof([(-.012,.02),(.008,.03),(.011,.026),(-.009,.016)],.003,AL,.0008,.0165);grip(PO);guard()
    box(-.0145,.0145,-.012,.03,.066,.112,ST,.0025);m0=curve((.07,-.004),(.068,-.075),(.105,-.15));m1=curve((.107,-.004),(.106,-.07),(.142,-.138));mag(m0+m1[::-1],.02,ST,[curve((.088,-.03),(.087,-.08),(.122,-.142))])
    ext([(-.0215,.03),(-.0215,.052),(-.013,.058),(.013,.058),(.0215,.052),(.0215,.03),(.014,.008),(-.014,.008)],.122,.225,PO,.004,.95,3)
    for i in range(6):ext([(-.0225,.03),(-.0222,.046),(.0222,.046),(.0225,.03),(.0145,.0068),(-.0145,.0068)],.135+i*.013,.141+i*.013,PO,.0015,1,1)
    cyl(.2,.3,.0078,ST);lathe([(.285,.0095),(.29,.0105),(.31,.0105),(.312,.0095)],ST,bore=.005);cyl(.2,.24,.009,ST,0,.071);tube([(.012,.071,.17),(.03,.076,.172)],.0045,ST);prof([(.19,.05),(.19,.084),(.212,.084),(.222,.05)],.022,ST,.003)
    for s in(1,-1):tube([(s*.0135,.05,-.08),(s*.0135,.048,-.235)],.0042,ST)
    prof([(-.088,.02),(-.088,.078),(-.1,.078),(-.1,.02)],.035,PO,.003);prof([(-.232,-.035),(-.236,.062),(-.246,.062),(-.25,-.03),(-.244,-.04)],.033,PO,.004);sights(.1,-.02,.2,.076,.08)
@gun('shot',ir=[.09,.07,.6,.31],mz=.65,l=[.004,.33],sc=[.03])
def shot():
    prof([(-.055,.012),(-.06,.05),(-.045,.066),(.14,.068),(.145,.012),(.02,.008)],.034,ST,.0035,seg=3);box(-.0178,-.016,.034,.054,.035,.1,PO,.001);box(-.0172,-.0162,.036,.042,.04,.094,AL,.0005);screws([(-.03,.026),(.02,.02),(.115,.022)],.035)
    cyl(.14,.65,.0112,ST,0,.052,bore=.0088);cyl(.14,.54,.0118,ST,0,.024);lathe([(.538,.0128),(.55,.0128),(.556,.01)],ST,0,.024);prof([(.5,.012),(.5,.066),(.512,.066),(.512,.012)],.018,ST,.003);prof([(.14,.063),(.6,.063),(.6,.067),(.14,.067)],.007,ST,.0006)
    ext([(-.021,.024),(-.019,.036),(-.0125,.04),(.0125,.04),(.019,.036),(.021,.024),(.015,.007),(.006,.003),(-.006,.003),(-.015,.007)],.25,.41,WD,.004,1,3)
    for i in range(9):ext([(-.0222,.024),(-.0198,.034),(.0198,.034),(.0222,.024),(.0158,.006),(.0065,.0018),(-.0065,.0018),(-.0158,.006)],.265+i*.0145,.2725+i*.0145,WD,.0015,1,1)
    grip(WD,.032);guard();prof([(-.055,.052),(-.034,.012),(-.036,-.012),(-.075,-.012),(-.13,-.018),(-.3,-.066),(-.306,.03),(-.12,.044)],.036,WD,.01,seg=4,wf=lambda z,y:.032 if z>-.06 else .04);prof([(-.299,-.069),(-.316,-.068),(-.322,.034),(-.305,.034)],.041,PO,.005)
    for i in range(5):cyl(-.028+i*.0,-.02,.0,ST) if 0 else None
    sights(.09,.07,.6,.066,.064)
def bip(z,y,s,l=.2,back=.0,m=ST):
    tube([(s*.01,y,z),(s*.045,y-l*.0-.006,z+l*.98)],.0045,m);tube([(s*.045,y-.006,z+l*.9),(s*.047,y-.006,z+l*1.05)],.0065,m)
@gun('bkc',ir=[.114,.03,.64,.29],mz=.8,l=[.006,.265],sc=[.06])
def bkc():
    prof([(-.09,.006),(-.09,.066),(.17,.066),(.17,.012),(.03,.006)],.04,ST,.003);ext(rr(.041,.058,.086,.009),-.085,.14,ST,.001);prof([(.02,.086),(.02,.092),(.13,.09),(.13,.085)],.03,ST,.002);screws([(-.07,.03),(-.02,.03),(.05,.03),(.15,.03)],.0415);box(-.022,-.0195,.05,.06,.06,.14,PO,.001)
    for i in range(5):lathe([(-.06+i*0,.0058),(-.058,.0062),(-.02,.0062)],BR,.07+i*.0145,.069-.004*i,10,'x') if i<4 else None
    grip(PO,.031);guard(.012,.07,.008);CUR[0]='mag';ext(rr(.1,-.115,-.008,.012),.078,.2,GN,.002)
    for z in(.1,.14,.178):ext(rr(.104,-.119,-.004,.014),z,z+.006,GN,.001)
    box(-.03,.03,-.012,.01,.09,.17,GN,.002);CUR[0]='body'
    cyl(.17,.74,.0102,ST);lathe([(.72,.0112),(.735,.0145),(.795,.0168),(.8,.016)],ST,bore=.008);cyl(.17,.56,.0108,ST,0,.02);prof([(.53,.01),(.53,.056),(.56,.058),(.565,.01)],.024,ST,.003);prof([(.62,.034),(.62,.09),(.655,.09),(.66,.034)],.02,ST,.003)
    ext([(-.021,.02),(-.018,.034),(.018,.034),(.021,.02),(.015,.004),(-.015,.004)],.205,.33,WD,.005,1,3)
    tube([(.0,.055,.36),(.014,.08,.36),(.02,.105,.3),(.02,.108,.26)],.005,ST);cyl(.215,.3,.0105,WD,.02,.108)
    for s in(1,-1):bip(.45,.012,s,.22)
    prof([(-.088,.05),(-.088,.016),(-.13,-.002),(-.31,-.05),(-.318,.04),(-.13,.056)],.036,WD,.009,seg=4);prof([(-.15,.012),(-.15,.03),(-.27,.018),(-.27,-.018)],.0365,PO,.002);prof([(-.31,-.053),(-.32,-.053),(-.328,.044),(-.316,.044)],.041,ST,.003);sights(.114,.03,.64,.09,.088)
@gun('svd',mz=.76,l=[.012,.29],ey=.105,sc=[-.1])
def svd():
    prof([(-.055,.01),(-.055,.054),(.17,.054),(.17,.014)],.032,ST,.002);ext([(.016,.05)]+arc(0,.056,.016,0,180,10,.0165)+[(-.016,.05)],-.052,.165,ST,.001);screws([(-.03,.02),(.03,.016),(.14,.03)],.0335);box(-.0172,-.0155,.054,.066,.05,.11,PO,.0006);tube([(-.012,.06,.115),(-.034,.06,.117)],.0042,ST);prof([(-.02,.05),(.05,.034),(.052,.026),(-.022,.042)],.002,ST,.0006,-.0175)
    grip(WD,.03);guard();m0=curve((.07,.0),(.073,-.04),(.085,-.07));m1=curve((.135,.0),(.137,-.035),(.147,-.062));mag(m0+m1[::-1],.026,ST,[[(.09,-.012),(.1,-.058)],[(.114,-.01),(.123,-.055)]])
    ext([(-.0225,.03),(-.022,.05),(-.016,.068),(-.007,.074),(.007,.074),(.016,.068),(.022,.05),(.0225,.03),(.016,.014),(.008,.009),(-.008,.009),(-.016,.014)],.185,.4,WD,.004,.88,3)
    for s in(1,-1):
        for i in range(5):box(min(s*.0185,s*.0222),max(s*.0185,s*.0222),.044,.052,.21+i*.036,.236+i*.036,PO,.002)
    box(-.02,.02,.012,.07,.168,.188,ST,.003);cyl(.17,.7,.0078,ST);prof([(.4,.034),(.4,.076),(.425,.076),(.435,.034)],.021,ST,.003);prof([(.6,.034),(.606,.082),(.622,.082),(.63,.034)],.014,ST,.003);lathe([(.69,.0105),(.7,.0115),(.755,.0115),(.76,.0105)],ST,bore=.0052)
    for i in range(5):a=math.radians(18+72*i);box(math.cos(a)*.0108-.0013,math.cos(a)*.0108+.0013,.045+math.sin(a)*.0108-.0013,.045+math.sin(a)*.0108+.0013,.706,.748,PO,.0003)
    prof([(-.05,.05),(-.03,.012),(-.034,-.012),(-.075,.022),(-.23,-.004),(-.245,-.05),(-.062,-.097),(-.056,-.108),(-.25,-.078),(-.33,-.078),(-.335,.022),(-.2,.045)],.033,WD,.007,seg=3);prof([(-.328,-.08),(-.34,-.08),(-.346,.026),(-.332,.026)],.038,ST,.003);ext([(-.017,.036)]+arc(0,.048,.018,180,0,8,.022)+[(.017,.036)],-.215,-.1,PO,.003);scope(.03,.105,.26,.0185,.0135,.0175,base=.072);prof([(-.015,.074),(-.015,.082),(.075,.082),(.075,.074)],.02,ST,.002);prof([(.0,.03),(.0,.078),(.06,.078),(.06,.03)],.004,ST,.0015,.0185)
@gun('sniper',mz=.9,l=[.004,.26],ey=.115,sc=[-.1])
def sniper():
    prof([(-.33,.034),(-.33,-.055),(-.31,-.062),(-.24,-.05),(-.2,-.028),(-.09,-.022),(-.056,-.102),(-.022,-.108),(-.004,-.05),(.004,-.012),(.02,.004),(.1,.004),(.17,.0),(.4,.012),(.41,.036),(.36,.044),(-.05,.044),(-.07,.02),(-.1,.034)],.04,GN,.008,seg=4,wf=lambda z,y:.046 if z>.05 else .036)
    prof([(-.328,-.066),(-.35,-.064),(-.352,.034),(-.328,.036)],.038,PO,.005);ext(rr(.032,.034,.05,.007),-.27,-.13,PO,.003);ext(rr(.031,.034,.07,.014,6),-.06,.17,ST,.0008);box(-.0165,-.0145,.046,.062,.02,.1,PO,.001);rail(-.05,.16,.078)
    lathe([(.16,.0155),(.24,.0135),(.8,.0098)],ST,0,.05,28);lathe([(.795,.0125),(.8,.0145),(.9,.0145),(.902,.0135)],ST,0,.05,bore=.0055)
    for s in(1,-1):
        for z in(.82,.845,.87):box(min(s*.012,s*.0155),max(s*.012,s*.0155),.044,.056,z,z+.013,PO,.001)
    tube([(-.012,.05,-.035),(-.034,.036,-.038),(-.05,.018,-.04)],.0045,ST);lathe([(-.062,.006),(-.056,.0098),(-.046,.0098),(-.042,.006)],PO,-.04,.014,16,'x');guard(.012,.068,.006,.028);mag([(.078,.01),(.082,-.045),(.148,-.04),(.145,.01)],.03,ST,[[(.1,-.005),(.103,-.036)],[(.125,-.005),(.127,-.036)]])
    for s in(1,-1):
        bip(.38,.006,s,.2)
        for i in range(4):prof([(.2+i*.045,.02),(.225+i*.045,.022),(.225+i*.045,.03),(.2+i*.045,.028)],.002,PO,.0008,s*.0232)
    screws([(-.02,.02),(.05,.018),(.16,.02)],.047,.004);scope(.05,.115,.3,.027,.0155,.021,base=.074)
@gun('pistol',ir=[.074,-.034,.118,.42],mz=.145,sc=[.03],p=1)
def pistol():
    S=[(-.0135,.03),(-.0138,.05),(-.0115,.059),(-.007,.0615),(.007,.0615),(.0115,.059),(.0138,.05),(.0135,.03)];ext(S,-.05,.138,ST,.0012);
    for i in range(7):
        ext([(x*1.035,.0325+(y-.0325)*1.0) for x,y in S[:3]+S[5:]],-.046+i*.0052,-.0435+i*.0052,ST,.0004,1,1)
    box(-.0145,-.0125,.046,.0605,.012,.05,AL,.0008);cyl(.12,.146,.0072,AL,0,.046,bore=.0046);cyl(.12,.1385,.0045,ST,0,.033)
    prof([(-.052,.03),(-.06,.022),(-.05,.012),(-.03,.008),(.08,.012),(.135,.014),(.136,.03)],.025,PO,.0025);rail(.082,.13,.0145,.018,PO);grip(PO,.029);prof([(-.024,-.098),(-.014,-.108),(-.05,-.112),(-.058,-.1)],.03,PO,.003);guard(.014,.074,.012,.032);prof([(-.052,.046),(-.066,.056),(-.062,.062),(-.05,.054)],.007,ST,.0015);prof([(-.005,.026),(.028,.03),(.03,.026),(-.003,.021)],.003,ST,.0008,.0132);screws([(.055,.02),(-.012,.018)],.026,.0024)
    sights(.074,-.034,.118,.06,.06,1)
@gun('rev',ir=[.08,-.03,.165,.42],mz=.18,sc=[.02],p=1)
def rev():
    prof([(-.045,.016),(-.05,.044),(-.036,.064),(.055,.066),(.055,.056),(-.01,.056),(-.01,.008),(.062,.006),(.06,-.0),(-.03,.0)],.018,AL,.003);prof([(.048,.064),(.048,.002),(.066,.012),(.066,.064)],.018,AL,.002);lathe([(-.008,.017),(-.005,.0205),(.03,.0205),(.047,.0185),(.049,.016)],AL,0,.032,36)
    for i in range(6):a=math.radians(30+60*i);lathe([(.012,.0002),(.018,.005),(.046,.0058),(.05,.0056)],PO,math.cos(a)*.0215,.032+math.sin(a)*.0215,12)
    cyl(.06,.18,.0092,AL,0,.05,bore=.0052);prof([(.06,.024),(.06,.044),(.178,.046),(.174,.032),(.16,.026)],.0135,AL,.003);cyl(.066,.15,.0038,ST,0,.033);prof([(.06,.058),(.06,.066),(.176,.066),(.178,.058)],.008,AL,.001);prof([(-.046,.044),(-.064,.056),(-.07,.068),(-.058,.068),(-.042,.058)],.008,ST,.002);grip(WD,.031);pin(-.02,-.03,.0045,.0325,BR);guard(.012,.066,.004,.03);screws([(-.03,.03),(-.025,.012)],.0186);sights(.08,-.03,.165,.064,.064,1)
@gun('rpg',ir=[.13,.06,.34,.3],mz=.72,l=[.028,.2])
def rpg():
    lathe([(-.56,.052),(-.55,.05),(-.5,.036),(-.46,.027),(-.2,.0245),(-.19,.0245),(.42,.0225),(.425,.026),(.445,.026)],GN,0,.062,36,bore=.021);lathe([(-.17,.027),(-.165,.031),(.13,.031),(.135,.027)],WD,0,.062,36)
    for z in(-.172,.128):cyl(z,z+.01,.0325,ST,0,.062,36)
    grip(WD,.03);prof([(-.03,.008),(-.03,.036),(.06,.036),(.06,.008)],.022,ST,.003);guard()
    prof([(.17,.04),(.225,.04),(.222,.0),(.215,-.055),(.19,-.06),(.182,.0)],.03,WD,.008,seg=4);cyl(.185,.215,.0265,ST,0,.062,36);prof([(.05,.085),(.05,.104),(.075,.104),(.08,.085)],.014,ST,.002);prof([(.33,.082),(.33,.104),(.35,.104),(.352,.082)],.014,ST,.002);sights(.13,.06,.34,.1,.1)
    CUR[0]='mag';lathe([(.44,.019),(.46,.0195),(.49,.03),(.52,.042),(.585,.043),(.6,.041),(.69,.012),(.695,.0085),(.715,.0085),(.72,.006)],GN,0,.062,36);cyl(.518,.524,.0436,BR,0,.062,36);cyl(.694,.717,.009,ST,0,.062);CUR[0]='body'
@gun('dot',part=1)
def dot():
    box(-.0125,.0125,-.03,.004,-.03,.03,PO,.002)
    ext([(-.0245,.0),(-.0265,.006),(-.0265,.05),(-.021,.0565),(.021,.0565),(.0265,.05),(.0265,.006),(.0245,.0),(.0205,.0045),(.0215,.0075),(.0215,.048),(.0185,.0515),(-.0185,.0515),(-.0215,.048),(-.0215,.0075),(-.0205,.0045)],-.012,.018,PO,.0008)
    box(-.0205,.0205,-.001,.0045,-.014,.022,PO,.001);lathe([(.026,.0065),(.03,.0068),(.034,.006)],PO,.004,.022,16,'x');box(.012,.022,.004,.008,-.02,-.012,ST,.001);pin(-.018,-.006,.004,.028);pin(.018,-.006,.004,.028)
@gun('x2',part=1)
def x2():scope(0,.03,.13,.021,.0165,.02);box(-.0125,.0125,-.03,.004,-.045,.045,PO,.002);pin(-.034,-.005,.005,.03);pin(.034,-.005,.005,.03)
@gun('x4',part=1)
def x4():scope(0,.03,.21,.0235,.0145,.02);box(-.0125,.0125,-.03,.006,-.05,.05,PO,.002);pin(-.034,-.005,.005,.03);pin(.034,-.005,.005,.03)
@gun('x8',part=1)
def x8():scope(0,.03,.3,.0285,.0155,.0215);box(-.0125,.0125,-.03,.006,-.055,.055,PO,.002);pin(-.034,-.005,.005,.03);pin(.034,-.005,.005,.03)

# ---- hands: capsules melted into one another
def hand(F,T,wr,palm,N):
    """F = four fingers of four joints, T = thumb, wr = [wrist, a little behind it], palm = extra capsules (a,b,ra,rb), N = side of the nails"""
    H=.00125;pts=[p for f in F+[T] for p in f]+wr;lo=np.min(pts,0)-.03;hi=np.max(pts,0)+.03;n=np.ceil((hi-lo)/H).astype(int);X,Y,Z=np.meshgrid(*[lo[i]+np.arange(n[i])*H for i in range(3)],indexing='ij')
    def cap(a,b,ra,rb):
        a=np.array(a,float);b=np.array(b,float);d=b-a;L=max(d@d,1e-9);t=np.clip(((X-a[0])*d[0]+(Y-a[1])*d[1]+(Z-a[2])*d[2])/L,0,1);return np.sqrt((X-a[0]-t*d[0])**2+(Y-a[1]-t*d[1])**2+(Z-a[2]-t*d[2])**2)-(ra+(rb-ra)*t)
    def su(a,b,k):
        h=np.clip(.5+.5*(b-a)/k,0,1);return b*(1-h)+a*h-k*h*(1-h)
    R=[(.0098,.0092,.0083,.0068),(.0101,.0095,.0085,.007),(.0098,.009,.0081,.0067),(.0088,.0079,.0071,.006)];D=None
    for i,f in enumerate(F):
        q=cap(wr[0],f[0],.0165,.0112);D=q if D is None else su(D,q,.014)
    for a,b,ra,rb in palm:D=su(D,cap(a,b,ra,rb),.014)
    D=su(D,cap(wr[0],wr[1],.0225,.0235),.016);B=[]
    for i,f in enumerate(F):
        q=None
        for j in range(3):c=cap(f[j],f[j+1],R[i][j],R[i][j+1]);q=c if q is None else su(q,c,.0035)
        for j in(1,2):q=su(q,cap(f[j],f[j],R[i][j]*1.05,R[i][j]*1.05),.003)
        B.append(q)
    tq=None
    for j,(ra,rb) in enumerate(((.0155,.0118),(.0118,.0104),(.0104,.0078))):c=cap(T[j],T[j+1],ra,rb);tq=c if tq is None else su(tq,c,.005)
    fg=None
    for q in B:fg=q if fg is None else su(fg,q,.0012)
    D=su(D,fg,.009);D=su(D,tq,.01)
    # nails, creases at the joints
    NA=[]
    for f,r in[(f,R[i][3]) for i,f in enumerate(F)]+[(T,.0084)]:
        a,b=np.array(f[2]),np.array(f[3]);d=(b-a)/np.linalg.norm(b-a);u=np.array(N(f),float);u-=d*(u@d);u/=np.linalg.norm(u);s=np.cross(d,u);c=b+u*(r*.80)-d*.0008;w=r*.74;l=.0068
        x=((X-c[0])*d[0]+(Y-c[1])*d[1]+(Z-c[2])*d[2]);y=((X-c[0])*s[0]+(Y-c[1])*s[1]+(Z-c[2])*s[2]);z=((X-c[0])*u[0]+(Y-c[1])*u[1]+(Z-c[2])*u[2])+y*y/(r*2.1);q=np.maximum(np.maximum(((np.abs(x)/l)**3+(np.abs(y)/w)**3)**(1/3)*w-w,np.abs(z)-.0014),-1);D=np.minimum(D,q*.9);NA.append((c,d,s,u,l,w,r))
    from skimage.measure import marching_cubes
    v,f,_,_=marching_cubes(D,0,spacing=(H,)*3);v+=lo;o=mk(v,f,SK);o['nails']=json.dumps([[list(map(float,q)) if hasattr(q,'__len__') else float(q) for q in n] for n in NA]);o['joints']=json.dumps([[list(map(float,p)) for p in f] for f in F+[T]])
    m=o.modifiers.new('s','LAPLACIANSMOOTH');m.iterations=1;m.lambda_factor=.00002;m=o.modifiers.new('d','DECIMATE');m.ratio=min(1,5200/len(f));return o
Z=lambda y:y*.31
@gun('hr',part=1,hand=1)
def hr():
    F=[[(-.0275,-.012,-.022),(-.0265,-.004,.018),(-.0185,-.0085,.041),(-.004,-.0125,.0535)]]
    for y,l in((-.0315,0),(-.0505,-.001),(-.068,-.004)):z=Z(y);F.append([(-.0275,y,z-.014),(-.0245,y-.002,z+.026+l),(.0015,y-.004,z+.0365+l),(.0235,y-.006,z+.0165+l)])
    hand(F,[(-.012,-.036,-.066),(.013,-.02,-.055),(.0265,-.006,-.027),(.0255,.0005,.0015)],[(-.013,-.05,-.098),(-.014,-.053,-.118)],[((-.018,-.066,-.078),(-.026,-.07,-.036),.0155,.0115),((-.012,-.045,-.08),(-.02,-.03,-.05),.017,.013)],lambda f:(-1,0,.2) if f[3][0]<0 and f[3][1]>-.02 and f[3][2]>.04 else((1,0,0) if f[3][0]>0 else(-1,0,0)))
@gun('hl',part=1,hand=1)
def hl():# x .0 = middle of the fore-end, y 0 = its bottom, half width .0225
    F=[]
    for z,k,s in((.037,.97,.006),(.0155,1.04,.004),(-.006,1,.0),(-.026,.86,-.004)):F.append([(.004,-.0125,z-.004),(-.026,-.0075,z+s*.4),(-.0325,.0185*k,z+s),(-.0295,.0385*k,z+s*1.1)])
    hand(F,[(.03,-.026,-.045),(.036,-.0065,-.017),(.0335,.0135,.0085),(.0305,.0225,.0335)],[(.032,-.043,-.072),(.037,-.052,-.09)],[((.03,-.038,-.066),(.01,-.018,-.032),.016,.0125),((.034,-.032,-.055),(.016,-.0165,.024),.0165,.012)],lambda f:(-1,.15,0) if f[3][0]<0 else(1,.3,0))
@gun('hp',part=1,hand=1)
def hp():# the left hand round the right one on a pistol
    F=[]
    for y,l in((-.036,.002),(-.0545,.002),(-.072,-.001),(-.088,-.006)):z=Z(y);F.append([(.0455,y+.002,z-.004),(.036,y-.002,z+.0405+l),(.004,y-.005,z+.054+l),(-.0245,y-.007,z+.0445+l)])
    hand(F,[(.036,-.046,-.058),(.041,-.024,-.032),(.0365,-.0045,-.002),(.0295,.0035,.0285)],[(.038,-.078,-.092),(.041,-.09,-.108)],[((.034,-.062,-.07),(.036,-.05,-.03),.0165,.013),((.036,-.085,-.08),(.042,-.088,-.034),.0145,.011)],lambda f:(1,.35,0) if f[3][0]>0 else(-.5,0,1))

def tris(o,rnd):
    dg=bpy.context.evaluated_depsgraph_get();e=o.evaluated_get(dg);me=e.to_mesh();me.shade_smooth() if hasattr(me,'shade_smooth') else None
    me=bpy.data.meshes.new_from_object(e)
    for p in me.polygons:p.use_smooth=True
    if o['m']not in(SK,):me.set_sharp_from_angle(angle=math.radians(o['s']))
    b=bpy.data.objects.new('t',me);bpy.context.collection.objects.link(b)
    if o['m']!=SK:w=b.modifiers.new('w','WEIGHTED_NORMAL');w.keep_sharp=True;w.weight=90;dg=bpy.context.evaluated_depsgraph_get();me=bpy.data.meshes.new_from_object(b.evaluated_get(dg))
    bpy.data.objects.remove(b);me.calc_loop_triangles();cn=me.corner_normals;out=[]
    for t in me.loop_triangles:out.append(([tuple(me.vertices[i].co) for i in t.vertices],[tuple(cn[l].vector) for l in t.loops],t.material_index))
    return out
def color(o,p,n,edge,na,jo):
    m=o['m'];c=np.array(COL[m],float)
    if m==SK:
        P=np.array(p);nn=np.array(n);k=np.array([1.,1.,1.])
        for J in jo:
            t=np.array(J[3]);d=np.linalg.norm(P-t);w=max(0,1-d/.014);k*=1-w*np.array([.0,.12,.10])
            for j in J[:3]:d=np.linalg.norm(P-np.array(j));w=max(0,1-d/.012);k*=1-w*np.array([.03,.10,.09])
        for c0,d,s,u,l,w,r in na:
            q=P-np.array(c0);x=q@np.array(d);y=q@np.array(s);z=q@np.array(u)
            e=((abs(x)/l)**3+(abs(y)/w)**3)**(1/3)
            if z>-.0035 and nn@np.array(u)>.1:
                if e<1.02:return np.array([1.06,1.02,1.0])*(1 if x<l*.72 else 1.12),NL
                if e<1.35:k*=.86
        return k*.86,SK
    if edge and m in(ST,PO,GN):c=c*1.55+.02
    elif edge and m in(WD,AL):c=c*1.12
    return c,m
def bake(k):
    global O
    bpy.ops.wm.read_factory_settings(use_empty=True);O.clear();CUR[0]='body';random.seed(4);G[k][0]();T=[]
    for o in O:
        na=json.loads(o['nails']) if 'nails' in o else [];jo=json.loads(o['joints']) if 'joints' in o else [];T+=[(a,n,e,o,na,jo) for a,n,e in tris(o,0)]
    V=[Vector(p) for t in T for p in t[0]];bv=BVHTree.FromPolygons(V,[(i*3,i*3+1,i*3+2) for i in range(len(T))],epsilon=0)
    rng=np.random.default_rng(3);D=rng.normal(size=(40,3));D/=np.linalg.norm(D,axis=1)[:,None];D=[Vector(d) for d in D];R=.03;out={};ca={}
    for a,n,e,o,na,jo in T:
        if (Vector(a[1])-Vector(a[0])).cross(Vector(a[2])-Vector(a[0])).length<2e-9:continue
        g=out.setdefault(o['g'],([],[],{}))
        for p,q in zip(a,n):
            key=(tuple(round(c*20000) for c in p),tuple(round(c*100) for c in q),o['m'],e);i=g[2].get(key)
            if i is None:
                q_=Vector(q);p_=Vector(p)+q_*.0006;h=0;c=0
                for d in D:
                    if d.dot(q_)<0:d=-d
                    w=d.dot(q_);c+=w;r=bv.ray_cast(p_,d,R)
                    if r[0] is not None:h+=w*(1-r[3]/R)**.6
                ao=max(.18,1-1.05*h/max(c,1e-6));col,m=color(o,p,q,e,na,jo);col=np.clip(col*(1 if m==RD else ao),0,1.27)
                i=g[2][key]=len(g[0]);g[0].append((p,q,col,m))
            g[1].append(i)
    return out
def write(www,ks):
    h={};B=bytearray()
    for k in ks:
        r=bake(k);h[k]={**G[k][1],'g':{}}
        for g,(v,ix,_) in r.items():
            o=len(B);
            for p,n,c,m in v:B+=struct.pack('<3h2x3bx4B',*[max(-32767,min(32767,round(a*30000))) for a in p],*[round(max(-1,min(1,a))*127) for a in n],*[min(255,round(max(0,a/1.27)**(1/2.2)*255)) for a in c],m*20)
            i=len(B);B+=struct.pack('<%dH'%len(ix),*ix);B+=b'\0'*(-len(B)%4);assert len(v)<65536;h[k]['g'][g]=[o,len(v),i,len(ix)]
        print(k,{g:(len(v[0]),len(v[1])//3) for g,v in r.items()},flush=True)
    j=json.dumps(h,separators=(',',':')).encode();j+=b' '*(-len(j)%4);open(www,'wb').write(struct.pack('<I',len(j))+j+B)
if __name__=='__main__':
    a=sys.argv[1:];ks=a[1:] or list(G);write(a[0],ks)
