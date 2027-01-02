"""Men of the town from the Microsoft Rocketbox avatars (MIT, see www/people/rocketbox-LICENSE.txt), brought onto the game's own 24 bones so that every movement fits.
   Faces are changed: darker hair and brows, a warmer skin, moustache or stubble, nose and jaw of their own.
   python3 tools/men.py dump <Rocketbox>/Assets/Avatars/Adults <work>   (needs bpy)      then   python3 tools/men.py make <Rocketbox>/… <work> <out> [kind …]
   Needs numpy, scipy, pillow, astc-encoder-py and MESHOPT=<folder of meshoptimizer>."""
import numpy as np,sys,os,json,subprocess
HERE=os.path.dirname(os.path.abspath(__file__))
# kind: avatar, prefix of its pictures, hair (gain), skin (gain), moustache, stubble, beard colour, shapes of the face, hw = half width of the moustache in metres
T={'m1':dict(a='07',p='m013',hair=.55,skin=(.95,.87,.79),must=.75,beard=.42,col=(24,17,13),nose=.004,jaw=.02,hump=.0025),
 'm2':dict(a='14',p='m012',hair=.5,skin=(.90,.84,.75),must=.97,beard=.25,col=(26,20,16),nose=.005,jaw=.03,hump=.003,thick=1.25),
 'm3':dict(a='08',p='m014',hair=.5,skin=(.97,.89,.81),must=.35,beard=.38,col=(26,18,13),nose=.002,jaw=-.02,hump=.002),
 'm4':dict(a='03',p='m004',hair=.9,skin=(.90,.87,.80),must=.96,beard=.15,col=(120,114,106),nose=.005,jaw=.015,hump=.003,thick=1.3),
 'm5':dict(a='02',p='m003',hair=.6,skin=(.88,.80,.70),must=.8,beard=.75,col=(22,16,12),nose=.004,jaw=.02,hump=.0025,arm=.845)}
MAP={'Pelvis':0,'Spine':1,'Spine1':2,'Spine2':3,'Neck':4,'Head':5,'Clavicle':6,'UpperArm':7,'Forearm':8,'Hand':9,'Thigh':14,'Calf':15,'Foot':16,'Toe0':17}
PAR=[-1,0,1,2,3,4,3,6,7,8,3,10,11,12,0,14,15,16,0,18,19,20,9,13]
def dump(src,out):
    import bpy
    for t in T.values():
        n='Male_Adult_'+t['a'];bpy.ops.wm.read_factory_settings(use_empty=True);bpy.ops.import_scene.fbx(filepath=f'{src}/{n}/Export/{n}.fbx')
        arm=[o for o in bpy.data.objects if o.type=='ARMATURE'][0];M=arm.matrix_world;B={b.name:(list(M@b.head_local),list(M@b.tail_local),b.parent.name if b.parent else None) for b in arm.data.bones}
        me=max([o for o in bpy.data.objects if o.type=='MESH'],key=lambda o:len(o.data.vertices));d=me.data;X=me.matrix_world;P=np.array([X@v.co for v in d.vertices]);gn=[g.name for g in me.vertex_groups];W=np.zeros((len(P),len(gn)),'f4')
        for i,v in enumerate(d.vertices):
            for g in v.groups:W[i,g.group]=g.weight
        d.calc_loop_triangles();R=X.to_3x3();np.savez(f'{out}/{n}',P=P,W=W,gn=gn,T=np.array([t.loops[:] for t in d.loop_triangles]),tm=np.array([t.material_index for t in d.loop_triangles]),LV=np.array([l.vertex_index for l in d.loops]),LN=np.array([R@l.normal for l in d.loops]),UV=np.array([u.uv[:] for u in d.uv_layers[0].data]),mats=[m.name for m in d.materials],B=json.dumps(B))
def arc(a,b):
    a=a/np.linalg.norm(a);b=b/np.linalg.norm(b);v=np.cross(a,b);c=a@b;K=np.array([[0,-v[2],v[1]],[v[2],0,-v[0]],[-v[1],v[0],0]]);return np.eye(3)+K+K@K/(1+c)
def yaw(a,b):
    t=np.arctan2(b[0],b[2])-np.arctan2(a[0],a[2]);c,s=np.cos(t),np.sin(t);return np.array([[c,0,s],[0,1,0],[-s,0,c]])
G=lambda P:np.stack([P[:,0],P[:,2],-P[:,1]],1)
sm=lambda a,b,x:(lambda t:t*t*(3-2*t))(np.clip((x-a)/(b-a),0,1))
def bake(uv,tri,A,w,h):
    o=np.zeros((h,w,A.shape[1]),'f4');hit=np.zeros((h,w),bool);U=np.stack([uv[:,0]*w,(1-uv[:,1])*h],1)-.5
    for t in tri:
        p=U[t];x0,y0=np.maximum(np.floor(p.min(0)).astype(int),0);x1,y1=np.ceil(p.max(0)).astype(int);x1=min(x1,w-1);y1=min(y1,h-1);d=(p[1,0]-p[0,0])*(p[2,1]-p[0,1])-(p[2,0]-p[0,0])*(p[1,1]-p[0,1])
        if abs(d)<1e-9 or x1<x0 or y1<y0:continue
        X,Y=np.meshgrid(np.arange(x0,x1+1),np.arange(y0,y1+1));u=((X-p[0,0])*(p[2,1]-p[0,1])-(p[2,0]-p[0,0])*(Y-p[0,1]))/d;v=((p[1,0]-p[0,0])*(Y-p[0,1])-(X-p[0,0])*(p[1,1]-p[0,1]))/d;m=(u>=-.02)&(v>=-.02)&(u+v<=1.02);o[Y[m],X[m]]=np.stack([1-u-v,u,v],-1)[m]@A[t];hit[Y[m],X[m]]=True
    return o,hit
def astc(a,srgb,block):
    from astc_encoder import ASTCConfig,ASTCContext,ASTCImage,ASTCProfile,ASTCSwizzle,ASTCType
    X=ASTCContext(ASTCConfig(ASTCProfile.LDR_SRGB if srgb else ASTCProfile.LDR,block,block,1,60.));o=[];lin=np.where(a<=.04045,a/12.92,((a+.055)/1.055)**2.4) if srgb else a;lin=np.concatenate([lin[...,:3],a[...,3:]],2)
    while True:
        h,w=lin.shape[:2];q=np.concatenate([np.where(lin[...,:3]<=.0031308,lin[...,:3]*12.92,1.055*np.maximum(lin[...,:3],1e-9)**(1/2.4)-.055),lin[...,3:]],2) if srgb else lin;o.append((w,h,X.compress(ASTCImage(ASTCType.U8,w,h,1,(np.clip(q,0,1)*255+.5).astype('u1').tobytes()),ASTCSwizzle.from_str('RGBA'))))
        if min(w,h)<=4:return o
        s=lambda z:z.reshape(h//2,2,w//2,2,-1).mean((1,3));al=lin[...,3:];A=s(al);lin=np.concatenate([np.where(A>1e-4,s(lin[...,:3]*al)/np.maximum(A,1e-4),s(lin[...,:3])),A],2)
def make(k,src,work,out):
    from PIL import Image;from scipy import ndimage as nd
    t=T[k];n='Male_Adult_'+t['a'];z=np.load(f'{work}/{n}.npz');B=json.loads(str(z['B']));P=G(z['P']);LN=G(z['LN']);LV=z['LV'];UV=z['UV'];TR=z['T'];tm=z['tm'];gn=[str(g) for g in z['gn']];tex=f'{src}/{n}/Textures/{t["p"]}_';b=lambda s:G(np.array([B['Bip01 '+s][0]]))[0]
    a=open(HERE+'/men-bones.json').read();R=json.loads(a);RJ=np.array(R['j']);RE=np.array(R['e'])
    # weights onto 24 bones
    W=np.zeros((len(P),24))
    for i,g in enumerate(gn):
        q=g.replace('Bip01 ','');s=0
        if q[:2] in('L ','R '):s=q[0]=='R';q=q[2:]
        if q.startswith('Finger'):j=9 if q.startswith('Finger0') else 22
        else:j=MAP.get(q,5)
        if s:j={22:23}.get(j,j+4)
        W[:,j]+=z['W'][:,i]
    W/=W.sum(1,keepdims=True)
    J=np.zeros((24,3));names={v:q for q,v in MAP.items()}
    for j in range(24):
        if j<6:J[j]=b(names[j])
        else:
            s='L' if j in(6,7,8,9,14,15,16,17,22) else 'R';l=j if s=='L' else (22 if j==23 else j-4);J[j]=np.mean([b(f'{s} Finger{i}') for i in(1,2,3,4)],0) if l==22 else b(f'{s} {names[l]}')
    # the face of his own: nose, bridge, jaw (before he is bent into the pose)
    nose,lip,jaw,eye=b('MNose'),b('MUpperLip'),b('MBottomLip'),b('MMiddleEyebrow');hd=W[:,5]+W[:,4];bump=lambda c,r:np.exp(-(((P-c)/np.array(r))**2).sum(1))*hd
    D=np.zeros_like(P);f=bump(nose,(.016,.018,.03));D[:,2]+=f*t['nose'];D[:,1]-=f*t['nose']*.5;f=bump((nose+eye)/2+[0,.004,0],(.009,.014,.02));D[:,2]+=f*t['hump'];f=bump(jaw+[0,-.02,-.045],(.09,.045,.06));D[:,0]+=f*P[:,0]*t['jaw']*2.2;PO=P.copy();P=P+D
    # into the game's own standing pose: every bone looks where that of the game's first body looks
    Q=[None]*24;N=J.copy();M=[np.eye(3)]*24
    ch={6:7,7:8,8:9,9:22,10:11,11:12,12:13,13:23,14:15,15:16,18:19,19:20}
    for j in range(24):
        p=PAR[j];m=M[p] if p>=0 else np.eye(3)
        if p>=0:N[j]=N[p]+m@(J[j]-J[p])
        if j in ch and j not in(6,10):c=ch[j];m=arc(m@(J[c]-J[j]),RJ[c]-RJ[j])@m
        elif j in(16,20):m=yaw(J[j+1]-J[j],RJ[j+1]-RJ[j])
        M[j]=m
    V=np.zeros_like(P);ln=np.zeros_like(LN)
    for j in range(24):
        w=W[:,j:j+1];V+=w*((P-J[j])@M[j].T+N[j]);ln+=w[LV]*(LN@M[j].T)
    ln/=np.linalg.norm(ln,axis=1,keepdims=True)+1e-9;dy=V[:,1].min();V[:,1]-=dy;N[:,1]-=dy;E=N.copy()
    for j in range(24):
        c=[i for i in range(24) if PAR[i]==j and i not in(6,10,14,18)];E[j]=N[c[0]] if c else N[j]+(RE[j]-RJ[j])
    # pictures: body at the left, head at the right, the cards of the hair in an empty corner of the head
    S=1024;im=lambda f,s=(S,S),m='RGB':np.asarray(Image.open(tex+f+'.tga').convert(m).resize(s,Image.LANCZOS)).astype('f4')/255
    hc,bc,hn,bn=im('head_color'),im('body_color'),im('head_normal'),im('body_normal');lum=lambda c:c@np.array([.2126,.7152,.0722]);tri=LV[TR]
    hm=tm==1;pm,hit=bake(UV,TR[hm],np.concatenate([PO[LV],W[LV][:,5:6]],1),S,S);p=pm[...,:3];x=np.abs(p[...,0]);y=p[...,1];zz=p[...,2]
    rng=np.random.default_rng(3);no=nd.gaussian_filter(rng.standard_normal((S,S)),(3.2,.55));no/=no.std();fi=nd.gaussian_filter(rng.standard_normal((S,S)),.6);fi/=fi.std()
    face=hit&(zz>J[5][2]-.02);l=lum(hc);sat=hc[...,0]-hc[...,2];hair=hit*sm(.42,.24,nd.gaussian_filter(l,2))*(1-np.exp(-((x-.032)/.02)**2-((y-b('LEye')[1]-.0)/.014)**2)*(zz>.03)) if t['hair']<.8 else hit*0
    hc=hc*np.array(t['skin'])*(1-hair[...,None])+hc*t['hair']*hair[...,None]
    # brows darker
    br=np.exp(-((x-.034)/.026)**4-((y-b('LInnerEyebrow')[1]-.004)/.010)**2)*(zz>.05)*sm(.52,.3,l)*hit;hc*=1-.45*br[...,None]*(t['hair']<.8)
    u=.033*(1.08 if t.get('thick') else 1);th=t.get('thick',1);top=lip[1]+.0135*th-(x/u)**2*.006;bot=lip[1]+.0015-(x/u)**2*.010;ms=sm(-.002,.0025,top-y)*sm(-.002,.002,y-bot)*(1-sm(.85,1.12,x/u))*(zz>lip[2]-.035)*hit
    jl=lip[1]+.012+np.clip((lip[2]-zz)/.085,0,1)**1.3*.06;bd=sm(-.006,.012,jl-y)*sm(jaw[1]-.075,jaw[1]-.045,y)*sm(J[5][2]+.0,J[5][2]+.03,zz)*hit;lp=sm(.027,.021,x)*sm(-.001,.001,y-(jaw[1]-.008))*sm(.001,-.001,y-(lip[1]+.0035))*(zz>lip[2]-.02);bd=bd*(1-lp);ms=ms*(1-lp*.6)
    c=np.array(t['col'])/255*(1+.25*fi[...,None]);al=np.maximum(np.clip(ms*t['must']*(.85+.22*no),0,.96),np.clip(bd*t['beard']*(.62+.28*no+.2*fi),0,.92));hc=hc*(1-al[...,None])+np.clip(c,0,1)*al[...,None]
    # hands and arms in the tone of the face
    sk=(bc[...,0]>bc[...,2]*1.25)&(bc[...,0]>.45);yy,xx=np.mgrid[0:S,0:S]/S;sk&=(yy>t.get('arm',.72))&((xx<.27)|(xx>.73));bc=np.where(nd.gaussian_filter(sk.astype('f4'),1.5)[...,None]>.5,bc*np.array(t['skin'])*np.array([.97,.97,.97]),bc)
    cov=nd.binary_dilation(hit,iterations=6);hc=np.where(cov[...,None],hc,hc[tuple(nd.distance_transform_edt(~cov,return_distances=False,return_indices=True))]);ha=np.ones((S,S,1),'f4');cards=(tm==2)
    eyeR=(yy>.84)&(xx<.37);hc=np.where(eyeR[...,None]&hit[...,None],im('head_color'),hc)
    uv=UV.copy();ma=np.zeros(len(LV),int);ma[TR.ravel()]=np.repeat(tm,3)
    if cards.any():
        y0=int(np.ceil(np.nonzero(hit[:,400:].any(1))[0].max()))+10;x0=378;w,h=S-4-x0,S-4-y0;u0=UV[TR[cards]].reshape(-1,2);lo,hi=np.clip(u0.min(0)-.004,0,1),np.clip(u0.max(0)+.004,0,1);o=Image.open(tex+'opacity_color.tga').convert('RGBA');oW,oH=o.size;o=np.asarray(o.crop((int(lo[0]*oW),int((1-hi[1])*oH),int(hi[0]*oW),int((1-lo[1])*oH)))).astype('f4')/255;A=o[...,3:]
        rs=lambda q:np.stack([np.asarray(Image.fromarray(q[...,i]).resize((w,h),Image.BOX)) for i in range(q.shape[2])],2)
        a_=rs(A);cc=rs(o[...,:3]*A)/np.maximum(a_,1e-3);m=a_[...,0]>.1;cc=cc[tuple(nd.distance_transform_edt(~m,return_distances=False,return_indices=True))];hc[y0:y0+h,x0:x0+w]=cc*t['hair'];ha[y0:y0+h,x0:x0+w]=np.clip(a_*1.35,0,1);hn[y0:y0+h,x0:x0+w]=[.5,.5,1]
        k_=ma==2;q=(np.clip(uv[k_],lo,hi)-lo)/(hi-lo);uv[k_]=np.stack([(x0+q[:,0]*w)/S,1-(y0+(1-q[:,1])*h)/S],1);print(k,'cards',w,h)
    A=np.concatenate([np.concatenate([bc,np.ones((S,S,1))],2),np.concatenate([hc,ha],2)],1);ro=np.full((S,S),.86);ro2=np.where(hair>.3,.6,.56);ro[sk]=.6;Nn=np.concatenate([np.concatenate([bn[...,:2],ro[...,None]],2),np.concatenate([hn[...,:2],ro2[...,None]],2)],1)
    fu=np.stack([np.where(ma==0,uv[:,0]*.5,.5+uv[:,0]*.5),1-uv[:,1]],1);fu=np.clip(fu,0,1)
    # what may be dyed: 1 upper clothes, 2 trousers, 0 skin and shoes, 3 hair cards
    cu=np.clip((UV*[S,-S]+[0,S]).astype(int),0,S-1);isk=nd.maximum_filter(sk,5)[cu[:,1],cu[:,0]];w_=W[LV];ti=np.ones(len(LV),int);ti[(w_[:,[0,14,15,18,19]].sum(1)>.5)&((UV[:,0]<.31)|(UV[:,0]>.69))]=2;ti[w_[:,[16,17,20,21]].sum(1)>.5]=0;ti[(w_[:,[8,9,12,13,22,23]].sum(1)>.4)&isk]=0;ti[ma==1]=0;ti[ma==2]=3
    key=np.concatenate([LV[:,None],np.round(fu*65535).astype(int),np.round(ln*64).astype(int),ti[:,None]],1);_,fi_,inv=np.unique(key,axis=0,return_index=True,return_inverse=True);inv=inv.ravel();F=inv[TR];p_=V[LV[fi_]].astype('f4');n_=ln[fi_].astype('f4');uv_=fu[fi_].astype('f4');wt=W[LV[fi_]];ti=ti[fi_]
    by=bytearray();put=lambda a:(len(by),by.extend(a.tobytes()),by.extend(b'\0'*(-len(by)%4)))[0];H=dict(lod=[],tex={});q=np.argsort(-wt,1)[:,:4];w=np.take_along_axis(wt,q,1);w/=w.sum(1,keepdims=True);w8=np.floor(w*255+.5).astype(int);w8[:,0]+=255-w8.sum(1);lo=p_.min(0)-.01;sc=(p_.max(0)+.01-lo)/65535
    for i,(nt,er) in enumerate(((99999,.0001),(3400,.03),(1300,.3))):
        f=F if i<2 else F[tm!=2];f0=f'{work}/{k}_{i}';at=np.concatenate([n_,uv_,np.zeros((len(p_),3),'f4')],1).astype('f4')
        if i:
            open(f0+'.in','wb').write(np.array([len(p_),f.size],'u4').tobytes()+p_.tobytes()+at.tobytes()+f.astype('u4').tobytes()+np.zeros(len(p_),'u4').tobytes());r=subprocess.run(['node',HERE+'/lod.mjs',f0+'.in',f0+'.out',os.environ['MESHOPT'],str(nt),str(er)],capture_output=True,text=True);assert not r.returncode,r.stderr;d=np.frombuffer(open(f0+'.out','rb').read(),'u4');f=d[1:1+d[0]]
        f=f.ravel();v,ii=np.unique(f,return_inverse=True);ii=ii.ravel();first=np.full(len(v),-1);o=0
        for a_ in ii:
            if first[a_]<0:first[a_]=o;o+=1
        v=v[np.argsort(first)];ii=first[ii].astype('u2');H['lod'].append(dict(v=len(v),i=len(ii),p=put(np.concatenate([np.round((p_[v]-lo)/sc),np.zeros((len(v),1))],1).astype('u2')),n=put(np.concatenate([np.round(n_[v]*127),ti[v][:,None]],1).astype('i1')),uv=put(np.round(uv_[v]*65535).astype('u2')),b=put(q[v].astype('u1')),w=put(w8[v].astype('u1')),x=put(ii)))
    half=lambda z_:z_.reshape(S//2,2,S,2,-1).mean((1,3));Na=np.concatenate([half(Nn),np.ones((S//2,S,1))],2)
    for m,(a_,s,bl) in dict(a=(A,True,6),n=(Na,False,8)).items():H['tex'][m]=[[w_,h_,put(np.frombuffer(d,'u1')),len(d)] for w_,h_,d in astc(a_,s,bl)]
    L=lambda i:float((lambda c:lum(c).mean())(A[np.clip((uv_[ti==i][:,1]*S).astype(int),0,S-1),np.clip((uv_[ti==i][:,0]*2*S).astype(int),0,2*S-1),:3]));H.update(n=k,lo=lo.tolist(),sc=sc.tolist(),h=float(p_[:,1].max()-.02),j=np.round(N,4).tolist(),e=np.round(E,4).tolist(),lum=[L(1),L(2)],fine=1);h=json.dumps(H,separators=(',',':')).encode();h+=b' '*(-len(h)%4);os.makedirs(out,exist_ok=True);open(f'{out}/{k}.bin','wb').write(len(h).to_bytes(4,'little')+h+by)
    I=lambda a_,s:Image.fromarray((np.clip(a_,0,1)*255+.5).astype('u1')).resize(s,Image.LANCZOS);I(A,(1024,512)).save(f'{out}/{k}_a.webp',quality=82,method=6,exact=True);I(Nn,(1024,512)).save(f'{out}/{k}_n.webp',quality=80,method=6);I(A[...,:3],(2048,1024)).save(f'{work}/{k}.png');print(k,round(H['h'],2),[(l_['v'],l_['i']//3) for l_ in H['lod']],[round(v,2) for v in H['lum']],len(h)+len(by))
if __name__=='__main__':
    if sys.argv[1]=='dump':dump(*sys.argv[2:4])
    else:
        for k in sys.argv[5:] or T:make(k,*sys.argv[2:5])
