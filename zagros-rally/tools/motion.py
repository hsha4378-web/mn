"""Puts recorded human motion (CMU mocap, bvh) on the 24 bones of our people.   CMU=<folder with data/> python3 tools/motion.py sheet clip:from:to ... | build"""
import numpy as np,os,sys,json,glob
from mh import BONES,PARENT
SRC={'pelvis':'Hips','spine_01':'LowerBack','spine_02':'Spine','spine_03':'Spine1','neck_01':'Neck','head':'Head'}
for s,S in(('l','Left'),('r','Right')):SRC.update({'clavicle_'+s:S+'Shoulder','upperarm_'+s:S+'Arm','lowerarm_'+s:S+'ForeArm','hand_'+s:S+'Hand','thigh_'+s:S+'UpLeg','calf_'+s:S+'Leg','foot_'+s:S+'Foot','ball_'+s:S+'ToeBase','fing_'+s:S+'Hand'})
CH={'upperarm':'lowerarm','lowerarm':'hand','hand':'fing','thigh':'calf','calf':'foot'}
def euler(a,order):
    c,s=np.cos(a),np.sin(a);M=np.broadcast_to(np.eye(3),a.shape[:1]+(3,3)).copy()
    for k,x in enumerate(order):
        R=np.zeros(a.shape[:1]+(3,3));i='XYZ'.index(x);j,l=(i+1)%3,(i+2)%3;R[:,i,i]=1;R[:,j,j]=c[:,k];R[:,l,l]=c[:,k];R[:,j,l]=-s[:,k];R[:,l,j]=s[:,k];M=M@R
    return M
def bvh(path):
    J=[];st=[];L=open(path).read().split('\n');i=0
    while not L[i].startswith('MOTION'):
        p=L[i].split()
        if p:
            if p[0] in('ROOT','JOINT'):J.append(dict(n=p[1],p=st[-1] if st else -1,off=None,ch=[]));cur=len(J)-1
            elif p[0]=='End':cur=-9
            elif p[0]=='{':st.append(cur)
            elif p[0]=='}':st.pop()
            elif p[0]=='OFFSET' and st[-1]>=0:J[st[-1]]['off']=np.array([float(q) for q in p[1:4]])
            elif p[0]=='CHANNELS':J[st[-1]]['ch']=p[2:]
        i+=1
    n=int(L[i+1].split()[1]);ft=float(L[i+2].split()[2]);D=np.array([[float(q) for q in l.split()] for l in L[i+3:i+3+n] if l.strip()]);k=0;R=[];X=[]
    for j in J:
        c=j['ch'];d=D[:,k:k+len(c)];k+=len(c);r=[q for q in range(len(c)) if 'rot' in c[q]];M=euler(np.radians(d[:,r]),[c[q][0] for q in r]);off=np.broadcast_to(j['off'],(len(D),3))+(d[:,:3] if len(c)==6 else 0)
        if j['p']<0:R.append(M);X.append(off)
        else:P=R[j['p']];R.append(P@M);X.append(X[j['p']]+np.einsum('fij,fj->fi',P,off))
    return {j['n']:(R[a],X[a]) for a,j in enumerate(J)},ft
def arc(a,b):
    a=a/np.linalg.norm(a);b=b/np.linalg.norm(b);v=np.cross(a,b);c=a@b;K=np.array([[0,-v[2],v[1]],[v[2],0,-v[0]],[-v[1],v[0],0]]);return np.eye(3)+K+K@K/(1+c)
def find(n):return glob.glob(f"{os.environ['CMU']}/data/*/{n}.bvh")[0]
REST=None;KN={}
def rest():
    """joint positions of a grown man, metres, facing +z"""
    global REST
    if REST is None:
        import mh;V=mh.shape('male',{'young':.8,'old':.2});REST=mh.joints(V)*.1;K=lambda k:V[mh._r['joints'][k]].mean(0)
        for s in 'lr':a=K(f'pinky_01_{s}____head')-K(f'index_01_{s}____head');KN[s]=a/np.linalg.norm(a)
    return REST
def toq(M):
    """rotation matrices → quaternions x y z w"""
    m=M.reshape(-1,3,3);t=np.stack([1+m[:,0,0]-m[:,1,1]-m[:,2,2],1-m[:,0,0]+m[:,1,1]-m[:,2,2],1-m[:,0,0]-m[:,1,1]+m[:,2,2],1+m[:,0,0]+m[:,1,1]+m[:,2,2]],1);k=t.argmax(1);q=np.zeros((len(m),4))
    for i in range(4):
        s=k==i;a=m[s];T=np.sqrt(np.maximum(t[s,i],1e-12))*2
        if i==3:q[s]=np.stack([(a[:,2,1]-a[:,1,2])/T,(a[:,0,2]-a[:,2,0])/T,(a[:,1,0]-a[:,0,1])/T,T/4],1)
        elif i==0:q[s]=np.stack([T/4,(a[:,0,1]+a[:,1,0])/T,(a[:,0,2]+a[:,2,0])/T,(a[:,2,1]-a[:,1,2])/T],1)
        elif i==1:q[s]=np.stack([(a[:,0,1]+a[:,1,0])/T,T/4,(a[:,1,2]+a[:,2,1])/T,(a[:,0,2]-a[:,2,0])/T],1)
        else:q[s]=np.stack([(a[:,0,2]+a[:,2,0])/T,(a[:,1,2]+a[:,2,1])/T,T/4,(a[:,1,0]-a[:,0,1])/T],1)
    return q.reshape(M.shape[:-2]+(4,))
def tom(q):
    q=q/np.linalg.norm(q,axis=-1,keepdims=True);x,y,z,w=np.moveaxis(q,-1,0);return np.stack([1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w),2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w),2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)],-1).reshape(q.shape[:-1]+(3,3))
def retarget(name,step=4):
    """global rotations of our bones against the standing pose, and the hip path in leg lengths"""
    A,ft=bvh(find(name));J=rest();o=[];L=np.linalg.norm(A['LeftUpLeg'][1][0]-A['LeftLeg'][1][0])+np.linalg.norm(A['LeftLeg'][1][0]-A['LeftFoot'][1][0]);k=max(1,round(1/30/ft))
    for i,b in enumerate(BONES):
        R=A[SRC[b]][0];s=b[-2:];base=b[:-2];C=np.eye(3)
        if base in CH:a=J[BONES.index(CH[base]+s),0]-J[i,0];d=A[SRC[CH[base]+s] if CH[base]!='fing' else None][1][0]-A[SRC[b]][1][0] if CH[base]!='fing' else A[SRC[b]][1][0]-A[SRC['lowerarm'+s]][1][0];C=arc(a,d)
        elif base=='fing':C=o[BONES.index('hand'+s)][1]
        o.append((R@R[0].T,C))
    G=np.stack([r[1::k]@c for r,c in o],1);X=A['Hips'][1];h=X[0,1];lift=X[1::k,1]/L;lh=(X[0,1]-min(A['LeftFoot'][1][0,1],A['RightFoot'][1][0,1]))/L
    return G,np.stack([X[1::k,0]/L,(X[1::k,1]-X[0,1])/L,X[1::k,2]/L],1)
def pose(G,root,J,leg):
    """joint positions for drawing"""
    P=np.zeros((len(G),len(BONES),3));P[:,0]=J[0,0]+np.stack([root[:,0]*leg,root[:,1]*leg,root[:,2]*leg],1)
    for i in range(1,len(BONES)):p=PARENT[i];P[:,i]=P[:,p]+np.einsum('fij,j->fi',G[:,p],J[i,0]-J[p,0])
    return P
def sheet(L,out,n=12):
    from PIL import Image,ImageDraw
    W=150;Hh=170;im=Image.new('RGB',(W*n,(Hh+4)*len(L)),'#20242a');d=ImageDraw.Draw(im);J=rest();leg=J[BONES.index('thigh_l'),0,1]-J[BONES.index('foot_l'),0,1]
    for r,c in enumerate(L):
        q=c.split(':');G,X=retarget(q[0]);a=int(q[1]) if len(q)>1 else 0;b=int(q[2]) if len(q)>2 else len(G)-1;b=min(b,len(G)-1);f=np.linspace(a,b,n).astype(int);P=pose(G[f],X[f],J,leg);v=np.linalg.norm(X[b,[0,2]]-X[a,[0,2]])*leg/max((b-a)/30,.01);hd=X[min(a+20,b)]-X[a]
        for k in range(n):
            p=P[k]-np.array([P[k,0,0],0,P[k,0,2]]);x0=k*W+W/2;y0=r*(Hh+4)+Hh-12;yaw=.9;S=88;X2=lambda v:(x0+(v[0]*np.cos(yaw)+v[2]*np.sin(yaw))*S,y0-v[1]*S)
            for i in range(1,len(BONES)):
                e=p[i]+G[f[k],i]@(J[i,1]-J[i,0]);d.line([X2(p[PARENT[i]]),X2(p[i])],fill='#8fa' if BONES[i][-1]=='l' else '#fa8',width=2)
                if BONES[i][:4] in('head','ball','fing','hand'):d.line([X2(p[i]),X2(e)],fill='#fff',width=2)
        d.text((3,r*(Hh+4)+2),f'{c}  {len(G)}f  v={v:.2f}',fill='#ff0')
    im.save(out)
# ── the clips of the game: name:(recording, first, last frame at 30/s, kind, kept frames per second) ──
#   go = walking cycle on the spot, loop = standing or sitting without end, once = as recorded
CLIPS={'idle':('18_08',60,250,'loop',12),'look':('40_10',30,420,'loop',12),'arms':('111_28',300,470,'loop',12),
 'walk':('35_01',4,88,'go',30),'walk2':('16_15',12,112,'go',30),'walkw':('91_29',40,540,'go',30),'slow':('104_35',10,260,'go',24),
 'jog':('16_35',2,40,'go',30),'run':('09_01',2,36,'go',30),
 'jump':('16_05',22,62,'once',30),'leap':('127_25',14,40,'once',30),
 'talk':('19_08',70,330,'loop',15),'listen':('18_08',250,320,'loop',12),'phone':('80_25',100,205,'loop',12),
 'sit':('114_05',5,200,'loop',10),'chat':('22_21',2,96,'loop',15),'floor':('82_05',10,330,'loop',10),
 'wave':('111_37',2,70,'loop',20),'drink':('79_40',55,190,'once',15),'sweep':('79_55',48,120,'loop',20),
 'kick':('10_01',118,175,'once',30),'hop':('75_05',10,400,'once',24),'police':('13_26',60,640,'loop',12),
 'up':('140_01',30,150,'once',20),'upb':('140_03',30,190,'once',20)}
def slerp(a,b,t):
    d=(a*b).sum(-1,keepdims=True);b=np.where(d<0,-b,b);q=a+(b-a)*t;return q/np.linalg.norm(q,axis=-1,keepdims=True)
def turn(a):c,s=np.cos(a),np.sin(a);return np.array([[c,0,s],[0,1,0],[-s,0,c]])
def clip(n):
    src,a,b,kind,fps=CLIPS[n];G,X=retarget(src);b=min(b,len(G)-1);J=rest();leg=J[BONES.index('thigh_l'),0,1]-J[BONES.index('foot_l'),0,1];P=pose(G,X,J,leg);L=P-P[:,:1]*[1,0,1]
    f=G[:,0]@np.array([0,0,1.]);yaw=np.unwrap(np.arctan2(f[:,0],f[:,2]))
    if kind=='once':i,j=a,b;stride=0;F=np.arange(i,j+1)
    else:
        mn={'go':14,'loop':int((b-a)*.62)}[kind];best=(1e9,);H=np.stack([L[k]@turn(yaw[k]) for k in range(len(L))]);vel=np.gradient(H,axis=0)*4;q=5
        for i in range(max(a,q),b-mn,1 if kind=='go' else 3):
            js=np.arange(i+mn,min(b,i+48 if kind=='go' else b)+1)
            if not len(js):continue
            d=((H[js]-H[i])**2).sum((1,2))+((vel[js]-vel[i])**2).sum((1,2))
            if kind=='go':
                D=np.linalg.norm(P[js,0][:,[0,2]]-P[i,0,[0,2]],axis=1);path=np.array([np.linalg.norm(np.diff(P[i:k+1,0][:,[0,2]],axis=0),axis=1).sum() for k in js]);d=d+4*(1-D/np.maximum(path,1e-6))+.8*np.abs(yaw[js]-yaw[i])+(D<.6)*9
            k=d.argmin()
            if d[k]<best[0]:best=(d[k],i,int(js[k]))
        e,i,j=best;F=np.arange(i,j);print(n,src,'loop',i,j,'error %.3f'%e,end=' ')
    m=len(F);r=yaw[F].mean() if kind!='go' else np.arctan2(*(P[j,0,[0,2]]-P[i,0,[0,2]]));R=turn(-r);g=np.einsum('ab,fnbc->fnac',R,G[F]);x=X[F]@R.T;lo=BONES.index
    gq=np.stack([g[:,k] if PARENT[k]<0 else np.einsum('fba,fbc->fac',g[:,PARENT[k]],g[:,k]) for k in range(len(BONES))],1);q4=toq(gq)
    for k in range(1,m):q4[k]=np.where((q4[k]*q4[k-1]).sum(-1,keepdims=True)<0,-q4[k],q4[k])
    st=0
    if kind=='go':v=(X[j]-X[i])@R.T;st=v[2];x=x-x[0]-np.outer(np.arange(m)/m,[v[0],0,v[2]])
    elif kind=='loop':x=x-x.mean(0)*[1,0,1]
    else:x=x-x[0]*[1,0,1]
    if kind!='once':
        w=min(9,m//3) if kind=='loop' else 5;pr=np.arange(i-w,i);pr=pr[pr>=0];w=len(pr);gp=np.einsum('ab,fnbc->fnac',R,G[pr]);pq=toq(np.stack([gp[:,k] if PARENT[k]<0 else np.einsum('fba,fbc->fac',gp[:,PARENT[k]],gp[:,k]) for k in range(len(BONES))],1));xp=X[pr]@R.T;xp=xp-(X[i]@R.T)+x[0]+np.outer(np.arange(-w,0)/m,[0,0,0])-(np.outer(np.arange(-w,0)/m,[v[0],0,v[2]]) if kind=='go' else 0)
        for k in range(w):t=(k+1)/(w+1);t=t*t*(3-2*t);q4[m-w+k]=slerp(q4[m-w+k],pq[k],t);x[m-w+k]=x[m-w+k]*(1-t)+xp[k]*t
    for s_,sg in(('l',1),('r',-1)):
        k=lo('fing_'+s_);a_=KN[s_]*sg;h=(.42 if n in('jog','run','leap','up','upb') else .30)*(1 if n not in('police','wave') else .4);q4[:,k]=[*(a_*np.sin(h)),np.cos(h)]
    # height: the lowest point of the feet of the whole clip stands on the ground
    gg=[]
    M=tom(q4)
    for k in range(len(BONES)):gg.append(M[:,k] if PARENT[k]<0 else np.einsum('fab,fbc->fac',gg[PARENT[k]],M[:,k]))
    gg=np.stack(gg,1);PP=pose(gg,x*[1,1,1],J,leg);low=[]
    for s_ in 'lr':
        for bn,tl in(('foot_',0),('ball_',0),('ball_',1)):k=lo(bn+s_);low.append(PP[:,k,1]+(np.einsum('fab,b->fa',gg[:,k],J[k,1]-J[k,0])[:,1] if tl else 0)-(J[k,tl,1]))
    low=np.array(low).T
    if n in('up','upb'):
        allp=np.stack([PP[:,k,1] for k in range(len(BONES))],1).min(1);base=low.min(1)[-1];
    else:base=np.percentile(low.min(1),4)
    if kind=='go' or n in('idle','look','arms','talk','listen','phone','wave','sweep','police'):
        lift=low.min(1)-base;x[:,1]-=(base+np.minimum(lift,0)*1.0)/leg
    else:x[:,1]-=base/leg
    # fewer frames per second
    if fps<30:
        n2=max(2,round(m*fps/30));t=np.arange(n2)*(m/n2) if kind!='once' else np.linspace(0,m-1,n2);i0=np.floor(t).astype(int);u=(t-i0)[:,None];i1=(i0+1)%m if kind!='once' else np.minimum(i0+1,m-1);q4=slerp(q4[i0],q4[i1],u[...,None]);x=x[i0]*(1-u)+x[i1]*u
    dur=m/30 if kind!='once' else (m-1)/30;print(n,'frames',len(q4),'sec %.2f'%dur,'stride %.2f'%st,'speed %.2f'%(st*leg/dur) if st else '')
    return dict(n=n,q=q4,x=x,dur=dur,stride=float(st),loop=kind!='once')
def build(out,names=None):
    C=[clip(n) for n in(names or CLIPS)];b=bytearray();H=[]
    for c in C:
        o=len(b);b+=np.round(np.clip(c['x'],-3.9,3.9)*8000).astype('<i2').tobytes();b+=np.round(c['q']*32767).astype('<i2').tobytes();H.append(dict(n=c['n'],f=len(c['q']),o=o,d=round(c['dur'],4),s=round(c['stride'],4),l=int(c['loop'])))
    h=json.dumps(dict(bones=BONES,parent=PARENT,clips=H),separators=(',',':')).encode();h+=b' '*(-len(h)%4)
    open(out,'wb').write(len(h).to_bytes(4,'little')+h+b);print('written',out,len(b)//1024,'KB')
def drawclips(out,names):
    from PIL import Image,ImageDraw
    J=rest();leg=J[BONES.index('thigh_l'),0,1]-J[BONES.index('foot_l'),0,1];n=12;W=120;Hh=160;im=Image.new('RGB',(W*n,Hh*len(names)),'#20242a');d=ImageDraw.Draw(im)
    for r,c in enumerate(names):
        c=clip(c);M=tom(c['q']);g=[]
        for k in range(24):g.append(M[:,k] if PARENT[k]<0 else np.einsum('fab,fbc->fac',g[PARENT[k]],M[:,k]))
        g=np.stack(g,1);P=pose(g,c['x'],J,leg);F=np.linspace(0,len(P)-1,n).astype(int)
        for k,f in enumerate(F):
            p=P[f];x0=k*W+W/2;y0=r*Hh+Hh-10;S=78;yaw=.9;A=lambda v:(x0+(v[0]*np.cos(yaw)+v[2]*np.sin(yaw))*S,y0-v[1]*S);d.line([(k*W+8,y0),(k*W+W-8,y0)],fill='#556')
            for i in range(1,24):
                e=p[i]+g[f,i]@(J[i,1]-J[i,0]);d.line([A(p[PARENT[i]]),A(p[i])],fill='#8fa' if BONES[i][-1]=='l' else '#fa8',width=2)
                if BONES[i][:4] in('head','ball','fing'):d.line([A(p[i]),A(e)],fill='#fff',width=2)
        d.text((3,r*Hh+2),c['n'],fill='#ff0')
    im.save(out)
if __name__=='__main__':
    k=sys.argv[1]
    if k=='sheet':sheet(sys.argv[3:],sys.argv[2])
    elif k=='draw':drawclips(sys.argv[2],sys.argv[3:])
    elif k=='build':build(sys.argv[2])
