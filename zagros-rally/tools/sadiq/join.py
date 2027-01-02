#!/usr/bin/env python3
"""Said Sadiq (سەیدسادق) and the land round it: the fourth part of the world, north and west of the other three, still in the metres of Sirwan (codes and numbers stay).
Made after tools/khurmal/join.py; the world grows to 24.5 x 28.7 km. Only this town's square of heights is kept in h.bin: what is left of the new land is filled from map/open.bin when the game starts (js/join.js, widen).

  python3 tools/city.py sadiq fetch                                      (CITY_TMP=<work>/city CITY_OUT=<work>/out)
  python3 tools/sadiq/join.py ground <work> N35E045.tif N35E046.tif      Copernicus GLO-30, met with the old ground at the seam
  python3 tools/city.py sadiq build
  LOOK_AT=-12288,-20480 python3 tools/halabja/look.py fetch <work>       the satellite picture of x -12288..-4096, z -16384..-8192
  python3 tools/sadiq/join.py far|roofs|look|put <work>, python3 tools/sadiq/town.py <work>, look, put, town.py, node tools/sadiq/levels.mjs
(c) DLR e.V. 2010-2014 and (c) Airbus Defence and Space GmbH 2014-2018, provided under COPERNICUS by the European Union and ESA; all rights reserved.
"""
import sys,os,json,re,math,numpy as np
from scipy import ndimage as ni
CMD,WK=sys.argv[1],os.path.abspath(sys.argv[2]);ROOT=os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
MAP=ROOT+'/app/src/main/assets/www/map/';OUT=MAP+'sadiq/'
C=16;X0,Z0,W,H=-12288,-16384,1536,1792                     # the world
CX,CZ,HF=-4096,-12288,8192                                     # middle and half side of the square of city.py
TX,TZ=-8192,-12288                                             # middle of the square of fields, trees and mountains round Said Sadiq
OX,OZ=-4096,-8192                                              # corner of the world as it was
SEA=477.4;KX=math.cos(math.radians(35.254))*111320;KZ=110850
new=lambda x,z:(z<-8192)|(x<-4096)                             # the part that has streets and houses of its own here
def old():                                                     # heights of the 16 x 20 km that are there: x -4096..12288, z -8192..12288
    rd=lambda d,h,w:np.cumsum(np.fromfile(MAP+d+'/h.bin','<i2').reshape(h,w).astype('i4'),1)
    k=rd('khurmal',1280,1024);q=rd('halabja',1024,768);q[:512,:512]=rd('sirwan',512,512);k[256:1280,:768]=q;return k*.05
def ground():
    import rasterio
    n=2*HF//C;x,z=np.meshgrid(CX-HF+(np.arange(n)+.5)*C,CZ-HF+(np.arange(n)+.5)*C)
    A=np.hstack([rasterio.open(f).read(1) for f in sys.argv[3:5]]).astype('f8');rc=[(36-(35.254-z/KZ))*3600,(45.94+x/KX-45)*3600]
    # the radar saw roofs and tree tops in the towns: there the ground is the low envelope, smoothed more
    wc=np.load(WK+'/city/wc.npy')[0];b=ni.uniform_filter(((wc==50)|(wc==10)).astype('f4'),25)[1::2,1::2];b=np.clip(ni.zoom(b,n/b.shape[0],order=1)*3,0,1)
    G=ni.gaussian_filter(ni.map_coordinates(A,rc,order=1),1.1)-SEA;L=ni.gaussian_filter(ni.map_coordinates(ni.percentile_filter(A,25,5),rc,order=1),2.6)-SEA;B=G*(1-b)+L*b
    r,c=(OZ-(CZ-HF))//C,(OX-(CX-HF))//C;O=old()[:n-r,:n-c];m=np.ones((n,n),bool);m[r:,c:]=False
    d=O-B[r:,c:];ed=np.r_[d[0],d[:,0]];print('at the seam, metres',np.percentile(abs(ed),[50,95,100]).round(1))
    F=np.zeros((n,n));F[r:,c:]=d;ds,ix=ni.distance_transform_edt(m,return_indices=True);e=ni.gaussian_filter(F[tuple(ix)],1.5);e=np.where(m,F[tuple(ix)]*np.exp(-ds/2)+e*(1-np.exp(-ds/2)),d.mean());B=B+e*np.exp(-(ds/9)**2);B[r:,c:]=O
    np.save(WK+'/city/ground.npy',B);print('ground',B.shape,B.min().round(),B.max().round(),'Said Sadiq',B[int((-11085-(CZ-HF))/C),int((-6681-(CX-HF))/C)].round(1))
def shifted():                                                 # map.json, roads.bin and houses.json of city.py in metres from the middle of Khurmal's square
    d=WK+'/sq/out/';os.makedirs(d,exist_ok=True);M=json.load(open(WK+'/out/map.json'));mv=lambda p:[[u+CX-TX,v+CZ-TZ] for u,v in p]
    R=np.fromfile(WK+'/out/roads.bin','<f4').reshape(-1,4);R[:,0]+=CX-TX;R[:,1]+=CZ-TZ;R.tofile(d+'roads.bin')
    M['nodes']=[[a+CX-TX,b+CZ-TZ,c] for a,b,c in M['nodes']]
    for k in('urban','orch','paths'):M['city'][k]=[mv(p) for p in M['city'][k]]
    for k in('parks','pitch'):M['city'][k]=[[n,mv(p)] for n,p in M['city'][k]]
    M['city']['home']=mv(M['city']['home']);M['x0']=M['z0']=-4096;M['W']=M['H']=512;json.dump(M,open(d+'map.json','w'))
    V=np.fromfile(WK+'/out/rivers.bin','<f4').reshape(-1,3);V[:,0]+=CX-TX;V[:,1]+=CZ-TZ;V.tofile(d+'rivers.bin')
    own=os.path.exists(OUT+'houses.json');HS=json.load(open(OUT+'houses.json' if own else WK+'/out/houses.json'));o=[]   # look is run again after town.py: no trees out of roofs
    for h in HS:
        h=(h+[0]*11)[:11];h[0]-=TX if own else TX-CX;h[1]-=TZ if own else TZ-CZ
        if abs(h[0])<4060 and abs(h[1])<4060:o.append(h)
    json.dump(o,open(d+'houses.json','w'))
def look():
    shifted()
    for f in('big.npy','air.npy'):
        if not os.path.exists(WK+'/sq/'+f) and os.path.exists(WK+'/'+f):os.symlink(WK+'/'+f,WK+'/sq/'+f)
    os.environ['LOOK_AT']=f'{TX-4096},{TZ-8192}';assert os.system(f'{sys.executable} {ROOT}/tools/halabja/look.py read {WK}/sq')==0
def roofs():
    """every pale roof, read from the satellite picture (<work>, <work>/e, <work>/w: three squares of 8 km): <work>/roofs.npy, one byte for .8 m, from x -12288, z -16384 on; and the outlines
    of what stands alone, <work>/outl.json. There is no public outline of the houses here"""
    import rasterio.features as rf;from shapely.geometry import shape;st=.8
    G=np.zeros((20480,20480),'u1')
    for d,a,b in(('',0,0),('/e',0,10240),('/w',10240,0)):
        A=np.load(WK+d+'/big.npy',mmap_mode='r');P=np.zeros((10240,10240,3),'u1')
        for k in range(0,20480,2048):P[k//2:k//2+1024]=np.asarray(A[k:k+2048]).reshape(1024,2,10240,2,3).mean((1,3))
        F=P.astype('f4');L=F.mean(2);k=201;s=ni.uniform_filter(L,k);v=np.sqrt(np.maximum(ni.uniform_filter(L*L,k)-s*s,1))
        m=(L>np.maximum(s+.55*v,138))&((F[...,0]-F[...,2])/(L+1)<.44)&(2*F[...,1]-F[...,0]-F[...,2]<34);G[a:a+10240,b:b+10240]=ni.binary_opening(m,iterations=2);print(d or '/',G[a:a+10240,b:b+10240].mean().round(3),flush=True);del F,L,s,v,P
    M=json.load(open(WK+'/out/map.json'));Q=np.fromfile(WK+'/out/roads.bin','<f4').reshape(-1,4);from PIL import Image,ImageDraw
    im=Image.new('L',(20480,20480));dr=ImageDraw.Draw(im);o=0
    for e in M['edges']:dr.line([((x+CX+12288)/st,(z+CZ+16384)/st) for x,z in Q[o:o+e[3],:2]],fill=1,width=int((2*e[4]+2.4)/st));o+=e[3]
    G[np.asarray(im)>0]=0;np.save(WK+'/roofs.npy',G);O=[]
    for g,_ in rf.shapes(ni.binary_opening(G,np.ones((5,5))).astype('u1'),mask=G>0,connectivity=4):
        p=shape(g);A_=p.area*st*st
        if not 55<A_<2200 or p.area/p.minimum_rotated_rectangle.area<.66:continue
        O.append([[round(x*st-12288,1),round(z*st-16384,1)] for x,z in p.simplify(1.2).exterior.coords[:-1]])
    json.dump(O,open(WK+'/outl.json','w'));print('outlines',len(O))
def put():
    import shutil
    from PIL import Image
    os.makedirs(OUT,exist_ok=True);o=WK+'/out/';n=2*HF//C;r0=(Z0-(CZ-HF))//C;Hs=n-r0;have=np.zeros((Hs,n),bool);have[(OZ-Z0)//C:,(OX-X0)//C:]=True
    q=np.cumsum(np.fromfile(o+'h.bin','<i2').reshape(n,n).astype('i4'),1)[r0:];q[have]=0;d=np.diff(np.c_[np.zeros(Hs,'i4'),q],axis=1);print('largest step',abs(d).max());assert abs(d).max()<32767;d.astype('<i2').tofile(OUT+'h.bin')
    cv=np.fromfile(o+'cover.bin','u1').reshape(n//2,n//2,3)[r0//2:].copy();cv[have[::2,::2]]=0;cv.tofile(OUT+'cover.bin')
    p=np.asarray(Image.open(o+'sat.jpg'))[r0*2:].copy();i=np.kron(have,np.ones((2,2),bool));i=ni.binary_erosion(i,iterations=6,border_value=1);p[i]=p[i].mean(0).astype('u1');Image.fromarray(p).save(OUT+'sat.jpg',quality=80)
    M=json.load(open(o+'map.json'));c=M['city'];mv=lambda p:[[round(a+CX,2),round(b+CZ,2)] for a,b in p];P=lambda L:[mv(p) for p in L];nm=lambda L:[[k,mv(p)] for k,p in L]
    R=np.fromfile(o+'roads.bin','<f4').reshape(-1,4)+np.array([CX,CZ,0,0],'<f4');RV=np.fromfile(o+'rivers.bin','<f4').reshape(-1,3)+np.array([CX,CZ,0],'<f4');N=[[round(a+CX,2),round(b+CZ,2),y] for a,b,y in M['nodes']]
    # ── the seam: every street of Khurmal's part that ends at its edge goes on in the new one that begins there
    K=json.load(open(MAP+'khurmal/map.json'));ends=[];dg={}
    for e in K['edges']:
        for a in e[:2]:dg[a]=dg.get(a,0)+1
    for a,v in enumerate(K['nodes']):
        if dg.get(a)==1 and (v[1]<-8175 or v[0]<-4080) and not any(math.dist(v[:2],N_)<1 for N_ in()):ends.append((a,v,next(e for e in K['edges'] if a in e[:2])))
    # ── the river of the town runs in a pit 5.5 m deep between concrete walls with a fence on them, from its source to the south end of the town (the player; canal.json: where the walls stand
    # in the satellite picture). Above the town the picture still shows open pools; there the channel keeps to the line of the map
    Bg=np.load(WK+'/city/ground.npy');hg=lambda x,z:ni.map_coordinates(Bg,[(np.asarray(z)-(CZ-HF))/C-.5,(np.asarray(x)-(CX-HF))/C-.5],order=1,mode='nearest')
    vi=np.cumsum([0]+[n for _,n in M['rivers']]);RL=[RV[vi[i]:vi[i+1]].astype(float) for i in range(len(M['rivers']))];nrst=lambda x,z,e:min(range(len(RL)),key=lambda i:math.dist(RL[i][e][:2],(x,z)))
    dn_=nrst(-5601.5,-12882.3,0);up_=nrst(-5567.6,-12978.6,-1);K_=np.array(json.load(open(ROOT+'/tools/sadiq/canal.json'))['p']);u=RL[up_];cut=int(np.argmin(abs(u[:,1]+14560)));top=u[cut:,:2]
    X=np.r_[np.c_[top,np.full(len(top),7.)],[[-5584,-12930,7.5]],K_];dd=np.r_[0,np.cumsum(np.hypot(*np.diff(X[:,:2],axis=0).T))];s_=np.arange(0,dd[-1],6.);X=np.c_[[np.interp(s_,dd,X[:,k]) for k in range(3)]].T;X=ni.gaussian_filter1d(X,1.5,axis=0,mode='nearest')
    T_=np.gradient(X[:,:2],axis=0);T_/=np.hypot(*T_.T)[:,None];nn_=np.c_[-T_[:,1],T_[:,0]];bank=np.minimum(hg(*(X[:,:2]+nn_*(X[:,2]+5)[:,None]).T),hg(*(X[:,:2]-nn_*(X[:,2]+5)[:,None]).T));bank=ni.gaussian_filter1d(bank,4,mode='nearest')
    dep=2.2+2.7*np.clip(s_/300,0,1);Hc=ni.gaussian_filter1d(np.minimum.accumulate(bank-dep),3,mode='nearest');print('channel km',round(s_[-1]/1000,1),'bank over the bed',np.percentile(bank-Hc+.6,[0,10,50,90,100]).round(1))
    rest=RL[dn_];k0=int(np.argmin(np.hypot(*(rest[:,:2]-X[-1,:2]).T)))+2;rest=rest[k0:].copy();rest[:,2]=np.minimum(rest[:,2],Hc[-1]);rest=np.r_[[[*X[-1,:2],Hc[-1]]],rest];new=[]
    for i,(w,_) in enumerate(M['rivers']):
        if i==up_:new.append(([w,cut+1],u[:cut+1]))
        elif i==dn_:new.append(([8.5,len(X),5.5,[round(float(v),1) for v in X[:,2]]],np.c_[X[:,:2],Hc]));new.append(([3.2,len(rest)],rest))
        elif math.dist(RL[i][0][:2],(-5601.5,-12882.3))+math.dist(RL[i][-1][:2],(-5567.6,-12978.6))<5:continue
        else:new.append(([w,len(RL[i])],RL[i]))
    M['rivers']=[a for a,_ in new];RV=np.concatenate([b for _,b in new]).astype('<f4')
    # streets that cross it stand on bridges; the ones along it keep off
    from shapely.geometry import LineString as LS_,Point as PT_
    from shapely import union_all as ua_
    ch=ua_([LS_(X[i:i+2,:2]).buffer(float(X[i:i+2,2].max())) for i in range(len(X)-1)]);line=LS_(X[:,:2]);o_=0;nb_=0;bad_=[]
    for e in M['edges']:
        q=R[o_:o_+e[3]]
        if e[3]>1 and ch.distance(LS_(q[:,:2]))<1:
            l=LS_(q[:,:2])
            if l.intersects(line):
                for p in q:
                    if ch.distance(PT_(p[:2]))<2.5:p[3]=1;nb_+=1
            else:
                for p in q:
                    c_=PT_(p[:2]);g_=ch.distance(c_)-e[4]-1.3
                    if g_<0:
                        s2=line.project(c_);a_=line.interpolate(s2);v_=np.array([p[0]-a_.x,p[1]-a_.y]);l_=np.hypot(*v_);j_=int(np.argmin(np.hypot(*(X[:,:2]-p[:2]).T)));need=X[j_,2]+e[4]+1.3;
                        if l_>1:p[:2]=np.array([a_.x,a_.y])+v_/l_*need;bad_.append(round(float(need-l_),1))
        o_+=e[3]
    nd_={}
    o_=0
    for e in M['edges']:                                       # the crossings follow the streets that were moved
        for a,k in((e[0],o_),(e[1],o_+e[3]-1)):nd_.setdefault(a,[]).append(k)
        o_+=e[3]
    for a,k in nd_.items():
        m_=R[k].mean(0);R[k,0]=m_[0];R[k,1]=m_[1];R[k,3]=R[k,3].max();N[a]=[round(float(m_[0]),2),round(float(m_[1]),2),N[a][2]]
    print('samples on bridges',nb_,'moved off the banks',len(bad_),'most',max(bad_ or [0]))
    # the player: the road from the roundabout of the bazaar to the great one between Sirwan and Khurmal has two sides all the way. Between the east end of the town and the highway the map
    # has one carriageway: it gets four lanes
    import heapq;G_={}
    for i,e in enumerate(M['edges']):
        if e[2]>2:
            for a,b in((e[0],e[1]),(e[1],e[0])):G_.setdefault(a,[]).append((b,i,e[3]))
    nr=lambda x,z,f:min((j for j in G_ if f(j)),key=lambda j:math.dist(N[j][:2],(x,z)));tr={a for e in M['edges'] if e[2]==4 for a in e[:2]};A_=nr(-5085,-10935,lambda j:1);D_={A_:(0,None,None)};H_=[(0,A_)];end=None
    while H_:
        d,a=heapq.heappop(H_)
        if d>D_[a][0]:continue
        if a in tr and N[a][1]>-10000:end=a;break
        for b,i,l in G_[a]:
            if d+l<D_.get(b,(1e9,))[0]:D_[b]=(d+l,a,i);heapq.heappush(H_,(d+l,b))
    n_=0
    while end is not None and D_[end][1] is not None:
        e=M['edges'][D_[end][2]]
        if e[2]==3 and not e[5]:e[2]=4;e[4]=8.2;n_+=e[3]
        end=D_[end][1]
    print('four lanes: samples',n_)
    dn={};first={};s0=0
    for i,e in enumerate(M['edges']):
        for a in e[:2]:dn[a]=dn.get(a,0)+1
        for a,s,r in((e[0],s0,1),(e[1],s0+e[3]-1,-1)):first.setdefault(a,(i,s,r,e[3]))
        s0+=e[3]
    links=[];used=set()
    for a,v,se in ends:
        b=[(math.dist(N[j][:2],v[:2]),j) for j in range(len(N)) if dn.get(j)==1 and j not in used];dist,j=min(b)
        if dist>30:print('ends at the seam',se[2],[round(t) for t in v],round(dist));continue
        i,s,r,m=first[j];he=M['edges'][i];used.add(j);out=se[1]==a
        if se[5] and he[5] and (he[0]==j)!=out:print('one way against one way',v);continue
        d=np.array([v[0]-R[s,0],v[1]-R[s,1],v[2]-R[s,2]]);k=min(13,m-1)
        for t_ in range(k):t=t_/k;R[s+r*t_,:3]+=d*(1-t*t*(3-2*t))
        N[j]=[round(float(t),2) for t in R[s,:3]];links.append([[v[0],v[1]],j,se[2],se[4],1 if se[5] else 0,1 if out else 0])
    print('streets joined',len(links),'of',len(ends),[l[:3] for l in links])
    np.round(R,3).astype('<f4').tofile(OUT+'roads.bin');RV.astype('<f4').tofile(OUT+'rivers.bin')
    # names without Latin letters; no private persons
    kn=lambda k:re.sub(r'\s+',' ',re.sub(r'\([^)]*[A-Za-z][^)]*\)|[A-Za-z][A-Za-z.\'’&]*','',k)).strip(' -–|:,/_.()')
    tw=[[kn(t[0]),round(t[1]+CX,1),round(t[2]+CZ,1),t[3],t[4],t[5],round(t[6]+CX,1),round(t[7]+CZ,1)] for t in M['towns']];tw=[t for t in tw if re.search(r'[\u0621-\u06d5]{2}',t[0]) and not re.search('پزیشکی ددان|ئاکار|مەهدی|دەنگی|مزگەوت$|پردی|دوو سایدی|یارمەتیدەر',t[0])]
    for t in tw:
        if t[0]=='زونكاو سيد صادق':t[0]='زۆنگاو'
        if t[0]=='سەیدسادق':t[4]=1900
    # where the town itself lies: wherever its lanes stand close
    from shapely import union_all;from shapely.geometry import LineString;o_=0;L_=[]
    for e in M['edges']:
        q=R[o_:o_+e[3],:2];o_+=e[3]
        if e[3]>1 and e[2]<4 and not(e[2]==1):L_.append(LineString(q))
    U_=union_all([l.buffer(34) for l in L_]).buffer(22).buffer(-48).simplify(26);UB=sorted((g for g in getattr(U_,'geoms',[U_]) if g.area>9000),key=lambda g:-g.area)[:60];UB=[[[round(a,1),round(b,1)] for a,b in g.exterior.coords[:-1]] for g in UB];print('built-up',len(UB),'corners',[len(u) for u in UB][:6])
    nt=0;sq=WK+'/sq/out/';sf=json.load(open(sq+'map.json'))['city'].get('sf','')
    for f in('ground.bin','trees.bin'):shutil.copy(sq+f,OUT+f)
    nt=os.path.getsize(OUT+'trees.bin')//2;shutil.copy(WK+'/far.bin',OUT+'far.bin')
    # the pond beside the highway: concrete, with a walk of red brick round it (the player; pond.json: shore and width of the walk as the picture shows them)
    pd=json.load(open(ROOT+'/tools/sadiq/pond.json'));pr_=np.array(pd['r']);yy=hg(*(pr_*1.).T);print('pond: natural ground',yy.min().round(1),np.median(yy).round(1),yy.max().round(1));M['lakes']=[l for l in M['lakes'] if math.dist(np.mean(mv(l['r']),0),pr_.mean(0))>60]
    LK_=[dict(h=l['h'],r=mv(l['r']),i=[mv(t) for t in l['i']],s=1) for l in M['lakes']]+[dict(h=round(pd['y']-1.1,2),r=pd['r'],i=[],s=1,c=dict(y=pd['y'],w=pd['w'],ring=pd['ring']))]
    J=dict(W=W,H=H,x0=X0,z0=Z0,sub=[0,0,n,Hs],x=TX,z=TZ,nt=nt,sf=sf,nodes=N,edges=M['edges'],links=links,rivers=M['rivers'],lakes=LK_,towns=tw,center=[-6645,-11110],home=UB[0],urban=UB,
        parks=nm(c['parks']),pitch=[],orch=P(c['orch']),paths=P(c['paths']),pylons=mv(c['pylons']),wires=c['wires'],cross=c['cross'],parking=[],mosque=[])
    json.dump(J,open(OUT+'map.json','w'),ensure_ascii=False,separators=(',',':'));print({k:os.path.getsize(OUT+k)//1024 for k in sorted(os.listdir(OUT))},'KB')
def far():                                                     # the ring of mountains as city.py makes it, seen from Khurmal
    os.environ['CITY_TMP']=WK+'/city';sys.argv=['city.py','sadiq','none'];sys.path.insert(0,ROOT+'/tools');import city
    e=np.load(WK+'/city/far.npz');ra=3700*(city.FAR*.98/3700)**(np.arange(30)/29);az=np.arange(256)/256*2*np.pi;fx,fz=np.sin(az)[:,None]*ra+TX-CX,-np.cos(az)[:,None]*ra+TZ-CZ;h=city.height(e,fx,fz)-SEA
    s2=np.load(WK+'/city/s2far.npy')/1e4;co=np.stack([ni.map_coordinates(ni.gaussian_filter(a,1),[(fz+city.FAR)/200-.5,(fx+city.FAR)/200-.5],order=1,mode='nearest') for a in s2],-1);co=(np.where(co<.0031308,co*12.92,1.055*np.clip(co,1e-6,1)**(1/2.4)-.055)*255).clip(0,255).astype('u1')
    B=np.load(WK+'/city/ground.npy');h[:,0]=ni.map_coordinates(B,[(fz[:,0]+HF)/C-.5,(fx[:,0]+HF)/C-.5],order=1,mode='nearest')-4;open(WK+'/far.bin','wb').write(h.astype('<i2').tobytes()+co.tobytes());print('mountains',h.min().round(),h.max().round())
if __name__=='__main__':dict(ground=ground,roofs=roofs,look=look,put=put,far=far)[CMD]()
